package com.gebetabirr.ethiopia.presentation.screens.propfirm

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.propfirm.GmailTakeoutReader
import com.gebetabirr.ethiopia.data.propfirm.PropFirmImportResult
import com.gebetabirr.ethiopia.data.propfirm.PropFirmImporter
import com.gebetabirr.ethiopia.domain.model.PropFirmAccount
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountStatus
import com.gebetabirr.ethiopia.domain.model.PropFirmEvent
import com.gebetabirr.ethiopia.domain.model.PropFirmEventKind
import com.gebetabirr.ethiopia.domain.util.PayoutStanding
import com.gebetabirr.ethiopia.domain.model.PropFirmPayment
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import com.gebetabirr.ethiopia.domain.model.PropFirmSummary
import com.gebetabirr.ethiopia.domain.repository.PropFirmRepository
import com.gebetabirr.ethiopia.domain.util.PropFirmAnalytics
import com.gebetabirr.ethiopia.domain.util.PropFirmEquityPoint
import com.gebetabirr.ethiopia.domain.util.PropFirmInsights
import com.gebetabirr.ethiopia.domain.util.PropFirmPayoutWindow
import com.gebetabirr.ethiopia.domain.util.PropFirmSpending
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class PropFirmImportPhase { IDLE, IMPORTING, COMPLETED, FAILED, CANCELLED }

/** What the top card of the dashboard leads with. */
enum class PropFirmHeadline {
    NEEDS_IMPORT,
    PAYOUT_READY,
    MONEY_GOING_OUT,
    AHEAD,
    BEHIND
}

data class PropFirmUiState(
    val consentGranted: Boolean = false,
    val lastImportAt: Long = 0L,
    val balancesHidden: Boolean = false,
    val accounts: List<PropFirmAccount> = emptyList(),
    val payments: List<PropFirmPayment> = emptyList(),
    val events: List<PropFirmEvent> = emptyList(),
    val summary: PropFirmSummary = PropFirmSummary(),
    val insights: PropFirmInsights = PropFirmInsights(),
    val equityCurve: List<PropFirmEquityPoint> = emptyList(),
    val payoutWindows: List<PropFirmPayoutWindow> = emptyList(),
    val spending: PropFirmSpending = PropFirmSpending(),
    val importPhase: PropFirmImportPhase = PropFirmImportPhase.IDLE,
    val progress: GmailTakeoutReader.Progress = GmailTakeoutReader.Progress(),
    val lastResult: PropFirmImportResult? = null,
    val errorMessage: String? = null
) {
    val hasData: Boolean get() = accounts.isNotEmpty() || payments.isNotEmpty()

    val purchases: List<PropFirmPayment>
        get() = payments.filter {
            it.kind == PropFirmPaymentKind.PURCHASE || it.kind == PropFirmPaymentKind.RESET
        }

    /** Payouts the firm confirmed; these count towards income. */
    val payouts: List<PropFirmPayment>
        get() = payments.filter {
            it.kind == PropFirmPaymentKind.PAYOUT && !it.amountUnconfirmed
        }

    /** Payouts the firm only announced. Visible, but excluded from the income total. */
    val unconfirmedPayouts: List<PropFirmPayment>
        get() = payments.filter {
            it.kind == PropFirmPaymentKind.PAYOUT && it.amountUnconfirmed
        }

    /** Accounts whose firm reported a breach. The hero card calls this out first. */
    val breachedCount: Int get() = breached.size

    /**
     * The one sentence the top of the screen leads with, as an enum so the screen can localise it.
     * Ordered by urgency: money waiting, then a firm that owes nothing but took money, then the
     * plain breakeven verdict.
     */
    val headline: PropFirmHeadline
        get() = when {
            !hasData -> PropFirmHeadline.NEEDS_IMPORT
            eligiblePayouts.isNotEmpty() -> PropFirmHeadline.PAYOUT_READY
            insights.lossFirms.isNotEmpty() && !insights.isProfit ->
                PropFirmHeadline.MONEY_GOING_OUT
            insights.isProfit -> PropFirmHeadline.AHEAD
            else -> PropFirmHeadline.BEHIND
        }

    /** Funded accounts the trader can request a payout on right now. */
    val eligiblePayouts: List<PropFirmPayoutWindow>
        get() = payoutWindows.filter { it.standing == PayoutStanding.ELIGIBLE }

    /** Marketing mail from registered firms, kept so nothing is silently discarded. */
    val ads: List<PropFirmEvent>
        get() = events.filter { it.kind == PropFirmEventKind.AD }

    /** Firms that only ever sent marketing. They have no account, which is the honest state. */
    val marketingOnlyFirms: List<String> get() = summary.marketingOnlyFirms

    val breached: List<PropFirmAccount>
        get() = accounts.filter { it.status == PropFirmAccountStatus.BREACHED }

    val active: List<PropFirmAccount>
        get() = accounts.filter { it.status == PropFirmAccountStatus.IN_PROGRESS }

    val passed: List<PropFirmAccount>
        get() = accounts.filter { it.status == PropFirmAccountStatus.PASSED }
}

@HiltViewModel
class PropFirmViewModel @Inject constructor(
    private val repository: PropFirmRepository,
    private val importer: PropFirmImporter,
    private val prefs: UserPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(PropFirmUiState())
    val uiState: StateFlow<PropFirmUiState> = _uiState.asStateFlow()

    private var importJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                prefs.isPropFirmImportConsentGranted,
                prefs.propFirmLastImportAt,
                repository.observeAccounts(),
                repository.observePayments(),
                repository.observeEvents(),
                repository.observeSummary(),
                repository.observeInsights(),
                prefs.areBalancesHidden
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val consent = values[0] as Boolean
                val lastImport = values[1] as Long
                val accounts = values[2] as List<PropFirmAccount>
                val payments = values[3] as List<PropFirmPayment>
                val events = values[4] as List<PropFirmEvent>
                val summary = values[5] as PropFirmSummary
                val insights = values[6] as PropFirmInsights
                val balancesHidden = values[7] as Boolean
                _uiState.value.copy(
                    consentGranted = consent,
                    lastImportAt = lastImport,
                    balancesHidden = balancesHidden,
                    accounts = accounts,
                    payments = payments,
                    events = events,
                    summary = summary,
                    insights = insights,
                    equityCurve = PropFirmAnalytics.equityCurve(payments),
                    payoutWindows = PropFirmAnalytics.payoutWindows(accounts, payments),
                    spending = PropFirmAnalytics.spending(payments)
                )
            }.collect { _uiState.value = it }
        }
    }

    fun setConsent(granted: Boolean) {
        viewModelScope.launch {
            prefs.setPropFirmImportConsentGranted(granted)
            if (!granted) {
                // Withdrawing consent also withdraws the data it produced.
                repository.clearAll()
            }
        }
    }

    fun startImport(uri: Uri) {
        if (!_uiState.value.consentGranted) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "Import consent has not been granted."
            )
            return
        }
        if (importJob?.isActive == true) return

        _uiState.value = _uiState.value.copy(
            importPhase = PropFirmImportPhase.IMPORTING,
            errorMessage = null,
            lastResult = null,
            progress = GmailTakeoutReader.Progress()
        )

        importJob = viewModelScope.launch {
            try {
                val result = importer.importTakeout(
                    uri = uri,
                    onProgress = { progress ->
                        _uiState.value = _uiState.value.copy(progress = progress)
                    },
                    isCancelled = { importJob?.isActive == false || _cancellationRequested }
                )
                prefs.setPropFirmLastImportAt(System.currentTimeMillis())
                _uiState.value = _uiState.value.copy(
                    importPhase = if (_cancellationRequested) PropFirmImportPhase.CANCELLED
                    else PropFirmImportPhase.COMPLETED,
                    lastResult = result
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(
                    importPhase = PropFirmImportPhase.FAILED,
                    errorMessage = error.message ?: "The import could not be completed."
                )
            } finally {
                _cancellationRequested = false
            }
        }
    }

    @Volatile
    private var _cancellationRequested = false

    fun cancelImport() {
        _cancellationRequested = true
    }

    fun dismissResult() {
        _uiState.value = _uiState.value.copy(
            importPhase = PropFirmImportPhase.IDLE,
            errorMessage = null
        )
    }

    /** Lets the user supply a purchase price the firm only sent inside a PDF receipt. */
    fun setPurchaseAmount(paymentId: Long, amountUsd: Double?) {
        viewModelScope.launch {
            repository.setPurchaseAmount(paymentId, amountUsd)
        }
    }

    fun clearImportedData() {
        viewModelScope.launch { repository.clearAll() }
    }
}
