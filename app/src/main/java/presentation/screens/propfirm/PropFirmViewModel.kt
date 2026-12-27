package com.gebetabirr.ethiopia.presentation.screens.propfirm

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.presentation.components.TakeoutImportPhase
import com.gebetabirr.ethiopia.presentation.components.TakeoutImportUiState
import com.gebetabirr.ethiopia.data.propfirm.GmailTakeoutReader
import com.gebetabirr.ethiopia.data.propfirm.PropFirmImportResult
import com.gebetabirr.ethiopia.data.propfirm.PropFirmImporter
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.PropFirmAccount
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountStatus
import com.gebetabirr.ethiopia.domain.model.PropFirmCertificate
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
    val certificates: List<PropFirmCertificate> = emptyList(),
    val summary: PropFirmSummary = PropFirmSummary(),
    val insights: PropFirmInsights = PropFirmInsights(),
    val equityCurve: List<PropFirmEquityPoint> = emptyList(),
    val payoutWindows: List<PropFirmPayoutWindow> = emptyList(),
    val spending: PropFirmSpending = PropFirmSpending(),
    val calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
    val importPhase: PropFirmImportPhase = PropFirmImportPhase.IDLE,
    /** Null until a cleanup action has completed; then contains the number of email keys removed. */
    val lastCleanupCount: Int? = null,
    val takeoutPhase: TakeoutImportPhase = TakeoutImportPhase.READING_ARCHIVE,
    val temporaryFilesCleaned: Boolean = true,
    val progress: GmailTakeoutReader.Progress = GmailTakeoutReader.Progress(),
    val lastResult: PropFirmImportResult? = null
) {
    val hasData: Boolean get() = accounts.isNotEmpty() || payments.isNotEmpty()

    val takeoutImportUiState: TakeoutImportUiState
        get() = when {
            !consentGranted -> TakeoutImportUiState.ConsentRequired
            importPhase == PropFirmImportPhase.IMPORTING -> TakeoutImportUiState.Importing(
                phase = takeoutPhase,
                progress = when (takeoutPhase) {
                    TakeoutImportPhase.READING_ARCHIVE -> 0.16f
                    TakeoutImportPhase.EXTRACTING_RECEIPTS -> 0.48f
                    TakeoutImportPhase.DEDUPLICATING -> 0.84f
                    TakeoutImportPhase.DONE -> 1f
                },
                matchedCount = progress.firmMessagesFound,
                receiptCount = progress.receiptsExtracted,
                scannedCount = progress.messagesScanned
            )
            importPhase == PropFirmImportPhase.COMPLETED -> TakeoutImportUiState.Completed(
                accountsImported = lastResult?.accountsRebuilt ?: accounts.size,
                eventsImported = lastResult?.eventsImported ?: 0,
                paymentsImported = lastResult?.paymentsImported ?: 0,
                matchedCount = lastResult?.firmMessagesFound ?: progress.firmMessagesFound,
                receiptCount = progress.receiptsExtracted,
                scannedCount = lastResult?.messagesScanned ?: progress.messagesScanned,
                temporaryFilesCleaned = temporaryFilesCleaned
            )
            importPhase == PropFirmImportPhase.CANCELLED -> TakeoutImportUiState.Cancelled(
                matchedCount = progress.firmMessagesFound,
                receiptCount = progress.receiptsExtracted,
                scannedCount = progress.messagesScanned,
                temporaryFilesCleaned = temporaryFilesCleaned
            )
            importPhase == PropFirmImportPhase.FAILED -> TakeoutImportUiState.Error(
                matchedCount = progress.firmMessagesFound,
                receiptCount = progress.receiptsExtracted,
                scannedCount = progress.messagesScanned,
                temporaryFilesCleaned = temporaryFilesCleaned
            )
            else -> TakeoutImportUiState.Ready
        }

    val purchases: List<PropFirmPayment>
        get() = payments.filter {
            (it.kind == PropFirmPaymentKind.PURCHASE || it.kind == PropFirmPaymentKind.RESET) &&
                it.countsTowardFinancialTotals
        }

    /** Only evidence-qualified, completed payouts can appear in financial results. */
    val payouts: List<PropFirmPayment>
        get() = payments.filter {
            it.kind == PropFirmPaymentKind.PAYOUT && !it.amountUnconfirmed &&
                it.countsTowardFinancialTotals
        }

    /** Personal pending requests stay visible for review but never enter financial totals. */
    val unconfirmedPayouts: List<PropFirmPayment>
        get() = payments.filter { it.isPendingPayoutReview }

    /** Legacy rows that can be removed safely without touching lifecycle history or pending mail. */
    val hasUnverifiedFinancialRecords: Boolean
        get() = events.any { it.kind in setOf(PropFirmEventKind.PURCHASE, PropFirmEventKind.PAYOUT) &&
            !it.isVerifiedFinancialEvent
        } || payments.any { payment ->
            payment.kind in setOf(
                PropFirmPaymentKind.PURCHASE,
                PropFirmPaymentKind.RESET,
                PropFirmPaymentKind.PAYOUT
            ) && !payment.isEvidenceVerifiedFinancialRecord && !payment.isPendingPayoutReview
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
                prefs.areBalancesHidden,
                repository.observeCertificates(),
                prefs.calendarSystem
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
                val certificates = values[8] as List<PropFirmCertificate>
                val calendarSystem = values[9] as CalendarSystem
                _uiState.value.copy(
                    consentGranted = consent,
                    lastImportAt = lastImport,
                    balancesHidden = balancesHidden,
                    accounts = accounts,
                    payments = payments,
                    events = events,
                    certificates = certificates,
                    summary = summary,
                    insights = insights,
                    equityCurve = PropFirmAnalytics.equityCurve(payments),
                    payoutWindows = PropFirmAnalytics.payoutWindows(accounts, payments),
                    spending = PropFirmAnalytics.spending(payments, calendarSystem),
                    calendarSystem = calendarSystem
                )
            }.collect { _uiState.value = it }
        }
    }

    fun setConsent(granted: Boolean) {
        viewModelScope.launch {
            if (!granted) {
                // Stop accepting any more archive work before removing the records it created.
                _cancellationRequested = true
            }
            prefs.setPropFirmImportConsentGranted(granted)
            if (!granted) {
                importJob?.takeIf { it.isActive }?.join()
                // Withdrawing consent also withdraws imported accounts, events, and payments.
                repository.clearAll()
                _uiState.value = _uiState.value.copy(
                    importPhase = PropFirmImportPhase.IDLE,
                    progress = GmailTakeoutReader.Progress(),
                    lastResult = null
                )
                _cancellationRequested = false
            }
        }
    }

    fun startImport(uri: Uri) {
        if (!_uiState.value.consentGranted) return
        if (importJob?.isActive == true) return

        _uiState.value = _uiState.value.copy(
            importPhase = PropFirmImportPhase.IMPORTING,
            takeoutPhase = TakeoutImportPhase.READING_ARCHIVE,
            temporaryFilesCleaned = false,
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
                    isCancelled = { importJob?.isActive == false || _cancellationRequested },
                    onStage = { stage ->
                        val phase = when (stage) {
                            GmailTakeoutReader.ImportStage.READING_ARCHIVE ->
                                TakeoutImportPhase.READING_ARCHIVE
                            GmailTakeoutReader.ImportStage.EXTRACTING_RECEIPTS ->
                                TakeoutImportPhase.EXTRACTING_RECEIPTS
                            GmailTakeoutReader.ImportStage.DEDUPLICATING ->
                                TakeoutImportPhase.DEDUPLICATING
                        }
                        _uiState.value = _uiState.value.copy(takeoutPhase = phase)
                    },
                    onTemporaryFilesCleaned = { cleaned ->
                        _uiState.value = _uiState.value.copy(
                            temporaryFilesCleaned = cleaned
                        )
                    }
                )
                val cancelledByUser = _cancellationRequested
                if (!cancelledByUser) {
                    prefs.setPropFirmLastImportAt(System.currentTimeMillis())
                }
                _uiState.value = _uiState.value.copy(
                    importPhase = if (cancelledByUser) PropFirmImportPhase.CANCELLED
                    else PropFirmImportPhase.COMPLETED,
                    takeoutPhase = if (cancelledByUser) _uiState.value.takeoutPhase
                    else TakeoutImportPhase.DONE,
                    lastResult = result
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("PropFirmViewModel", "Takeout import failed", error)
                _uiState.value = _uiState.value.copy(
                    importPhase = PropFirmImportPhase.FAILED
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
            importPhase = PropFirmImportPhase.IDLE
        )
    }

    /** Lets the user supply a purchase price the firm only sent inside a PDF receipt. */
    fun setPurchaseAmount(paymentId: Long, amountUsd: Double?) {
        viewModelScope.launch {
            repository.setPurchaseAmount(paymentId, amountUsd)
        }
    }

    fun addCertificate(firmCode: String, uri: String, displayName: String, mimeType: String) {
        viewModelScope.launch {
            repository.addCertificate(
                PropFirmCertificate(
                    firmCode = firmCode,
                    uri = uri,
                    displayName = displayName,
                    mimeType = mimeType,
                    importedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun removeCertificate(id: Long) {
        viewModelScope.launch { repository.removeCertificate(id) }
    }

    fun cleanupUnverifiedFinancialRecords() {
        viewModelScope.launch {
            val removed = repository.cleanupUnverifiedFinancialRecords()
            importer.rebuildAccounts()
            _uiState.value = _uiState.value.copy(lastCleanupCount = removed)
        }
    }

    fun clearImportedData() {
        viewModelScope.launch {
            repository.clearAll()
            repository.clearCertificates()
        }
    }
}
