package com.gebetabirr.ethiopia.presentation.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.budget.MonthlyBudgetNotifier
import com.gebetabirr.ethiopia.data.crypto.CryptoBalanceRepository
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.data.sms.DemoSmsSeeder
import com.gebetabirr.ethiopia.data.sms.SmsInboxScanner
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.BudgetUiState
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.MonthlyMoneySummary
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.domain.repository.MonthlyBudgetRepository
import com.gebetabirr.ethiopia.domain.util.MonthlyMoneySummaryCalculator
import com.gebetabirr.ethiopia.domain.util.calendarMonthBoundaryTicks
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class HomeSummaryInputs(
    val transactions: List<BankTransaction>,
    val customTags: List<CustomTransactionTag>,
    val calendarSystem: CalendarSystem,
    val monthOffset: Int
)

private data class HomeSummarySnapshot(
    val summary: MonthlyMoneySummary,
    val customTags: List<CustomTransactionTag>
)

data class HomeUiState(
    val accounts: List<BankAccount> = emptyList(),
    val cryptoBalances: List<CryptoBalance> = emptyList(),
    val budget: BudgetUiState = BudgetUiState(),
    val customTags: List<CustomTransactionTag> = emptyList(),
    val monthlyMoneySummary: MonthlyMoneySummary? = null,
    val summaryMonthOffset: Int = 0,
    val hidden: Boolean = false,
    val balancesPrivacyLoaded: Boolean = false,
    val isScanning: Boolean = false,
    val scanFailed: Boolean = false,
    val playfulRefreshEnabled: Boolean = true,
    val smsScanProgress: Float? = null,
    val smsScanMatchedCount: Int = 0,
    val pendingSmsReviews: List<SmsReviewItem> = emptyList()
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val cryptoBalanceRepository: CryptoBalanceRepository,
    private val scanner: SmsInboxScanner,
    private val prefs: UserPreferences,
    private val budgetRepository: MonthlyBudgetRepository,
    private val budgetNotifier: MonthlyBudgetNotifier
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    private val summaryMonthOffset = MutableStateFlow(0)
    private val summaryRefreshTick = MutableStateFlow(0L)

    init {
        // Clean up duplicate/placeholder accounts left behind by earlier imports.
        viewModelScope.launch { repository.repairAccounts() }

        // Older builds seeded sample accounts without recording it; flag them so a real SMS scan
        // replaces the samples instead of mixing them with the user's bank data.
        viewModelScope.launch {
            if (!prefs.isDemoDataLoaded() &&
                DemoSmsSeeder.isDemoOnly(repository.getAccountSnapshot())
            ) {
                prefs.setDemoDataLoaded(true)
            }
        }

        viewModelScope.launch {
            combine(
                repository.getAllAccounts(),
                prefs.areBalancesHidden,
                cryptoBalanceRepository.balances,
                prefs.isPlayfulRefreshEnabled
            ) { accounts, hidden, cryptoBalances, playfulRefreshEnabled ->
                HomeUiState(
                    accounts = accounts.sortedByDescending { it.balance },
                    cryptoBalances = cryptoBalances,
                    hidden = hidden,
                    balancesPrivacyLoaded = true,
                    playfulRefreshEnabled = playfulRefreshEnabled
                )
            }.collect { state ->
                _uiState.update { current ->
                    state.copy(
                        budget = current.budget,
                        customTags = current.customTags,
                        monthlyMoneySummary = current.monthlyMoneySummary,
                        summaryMonthOffset = current.summaryMonthOffset,
                        isScanning = current.isScanning,
                        scanFailed = current.scanFailed,
                        smsScanProgress = current.smsScanProgress,
                        smsScanMatchedCount = current.smsScanMatchedCount,
                        pendingSmsReviews = current.pendingSmsReviews
                    )
                }
            }
        }

        val summaryInputs = combine(
            repository.getAllTransactions(),
            repository.observeCustomTransactionTags(),
            prefs.calendarSystem,
            summaryMonthOffset,
            calendarMonthBoundaryTicks(prefs.calendarSystem, budgetPeriods = false)
        ) { transactions, customTags, calendarSystem, monthOffset, _ ->
            HomeSummaryInputs(
                transactions = transactions,
                customTags = customTags,
                calendarSystem = calendarSystem,
                monthOffset = monthOffset
            )
        }
        viewModelScope.launch {
            combine(summaryInputs, summaryRefreshTick) { inputs, _ ->
                HomeSummarySnapshot(
                    summary = MonthlyMoneySummaryCalculator.calculate(
                        transactions = inputs.transactions,
                        customTags = inputs.customTags,
                        now = System.currentTimeMillis(),
                        calendarSystem = inputs.calendarSystem,
                        monthOffset = inputs.monthOffset
                    ),
                    customTags = inputs.customTags
                )
            }.collect { snapshot ->
                _uiState.update { current ->
                    current.copy(
                        customTags = snapshot.customTags,
                        monthlyMoneySummary = snapshot.summary,
                        summaryMonthOffset = snapshot.summary.selectedMonthOffset
                    )
                }
            }
        }

        viewModelScope.launch {
            budgetRepository.observeBudget().collect { budget ->
                _uiState.update { it.copy(budget = budget) }
                budgetNotifier.notifyThresholds(budget)
            }
        }

        viewModelScope.launch {
            repository.getSmsReviewQueue().collect { items ->
                _uiState.update { it.copy(pendingSmsReviews = items) }
            }
        }
    }

    fun refreshMonthlySummary() {
        summaryRefreshTick.update { it + 1L }
    }

    fun shiftSummaryMonth(monthDelta: Int) {
        if (monthDelta == 0) return
        summaryMonthOffset.update { current ->
            (current.toLong() + monthDelta)
                .coerceIn(0L, MonthlyMoneySummaryCalculator.MAX_MONTH_OFFSET.toLong())
                .toInt()
        }
    }

    fun setMonthlyBudgetLimit(providerCode: String?, amountEtb: Double?) {
        viewModelScope.launch {
            budgetRepository.setMonthlyLimit(providerCode, amountEtb)
        }
    }

    fun notifyBudgetThresholds() {
        viewModelScope.launch {
            budgetNotifier.notifyThresholds(_uiState.value.budget)
        }
    }

    fun setBalancesHidden(hidden: Boolean) {
        viewModelScope.launch {
            prefs.setBalancesHidden(hidden)
        }
    }

    fun toggleHidden() {
        setBalancesHidden(!_uiState.value.hidden)
    }

    fun scanInbox() {
        if (_uiState.value.isScanning) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanFailed = false,
                    smsScanProgress = null,
                    smsScanMatchedCount = 0
                )
            }
            var failed = false
            try {
                scanner.scanInbox { progress ->
                    _uiState.update {
                        it.copy(
                            smsScanProgress = progress.progress,
                            smsScanMatchedCount = progress.matchedMessages
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                _uiState.update { it.copy(isScanning = false, scanFailed = failed) }
            }
        }
    }

    fun addManualTransaction(
        bankCode: String,
        type: TransactionType,
        amount: Double,
        description: String,
        timestamp: Long,
        counterpartyName: String?
    ) {
        if (!amount.isFinite() || amount <= 0.0) return
        viewModelScope.launch {
            val account = repository.getAccountSnapshot()
                .firstOrNull { it.bankCode.equals(bankCode, ignoreCase = true) }
            val accountMask = account?.accountMask ?: "****0000"
            val currentBalance = account?.balance ?: 0.0
            val nextBalance = if (type == TransactionType.CREDIT) {
                currentBalance + amount
            } else {
                currentBalance - amount
            }
            val cleanDescription = description.trim().ifBlank { "Manual entry" }
            repository.insertTransaction(
                BankTransaction(
                    bankCode = bankCode,
                    accountMask = accountMask,
                    type = type,
                    amount = amount,
                    description = cleanDescription,
                    timestamp = timestamp,
                    smsBody = "[manual]|$timestamp|$bankCode|${type.name}|$amount|$cleanDescription",
                    runningBalance = nextBalance,
                    counterpartyName = counterpartyName?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
            if (account == null) {
                repository.upsertAccount(
                    BankAccount(
                        bankCode = bankCode,
                        accountMask = accountMask,
                        balance = nextBalance,
                        lastUpdated = timestamp
                    )
                )
            } else if (timestamp >= account.lastUpdated) {
                repository.upsertAccount(account.copy(balance = nextBalance, lastUpdated = timestamp))
            }
        }
    }

    fun dismissSmsReview(reviewId: Long) {
        viewModelScope.launch { repository.dismissReviewedSms(reviewId) }
    }

    fun approveSuggestedSms(item: SmsReviewItem): Boolean {
        val bankCode = item.suggestedBankCode
            ?.takeIf { BankRegistry.findByCode(it) != null }
            ?: BankRegistry.findBySender(item.sender)?.code
        val type = item.suggestedType
        val amount = item.suggestedAmount
        if (bankCode == null || type == null || amount == null || amount <= 0.0 ||
            item.reason.contains("direction", ignoreCase = true)
        ) return false

        viewModelScope.launch {
            repository.importReviewedSms(
                reviewId = item.id,
                bankCode = bankCode,
                type = type,
                amount = amount,
                counterpartyName = null,
                counterpartyMask = null
            )
        }
        return true
    }
}
