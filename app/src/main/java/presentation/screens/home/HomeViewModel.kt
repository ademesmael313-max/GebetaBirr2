package com.gebetabirr.ethiopia.presentation.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.crypto.CryptoBalanceRepository
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.propfirm.PropFirmRepository
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.data.sms.DemoSmsSeeder
import com.gebetabirr.ethiopia.data.sms.MobileBalanceParser
import com.gebetabirr.ethiopia.data.sms.MobileBalanceUssdClient
import com.gebetabirr.ethiopia.data.sms.SmsInboxScanner
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CryptoTransaction
import com.gebetabirr.ethiopia.domain.model.MobileBalanceFeedback
import com.gebetabirr.ethiopia.domain.model.MobileBalanceSnapshot
import com.gebetabirr.ethiopia.domain.model.MobileNetwork
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountSummary
import com.gebetabirr.ethiopia.domain.model.SavingsGoal
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.domain.util.FinancialInsights
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

data class HomeUiState(
    val accounts: List<BankAccount> = emptyList(),
    val cryptoBalances: List<CryptoBalance> = emptyList(),
    val cryptoTransactions: List<CryptoTransaction> = emptyList(),
    val mobileBalanceSnapshots: List<MobileBalanceSnapshot> = emptyList(),
    val checkingMobileBalance: MobileNetwork? = null,
    val mobileBalanceFeedback: MobileBalanceFeedback? = null,
    val propFirmAccounts: List<PropFirmAccountSummary> = emptyList(),
    val recentTransactions: List<BankTransaction> = emptyList(),
    val internalTransferIds: Set<Long> = emptySet(),
    val totalBalance: Double = 0.0,
    val bankTotal: Double = 0.0,
    val walletTotal: Double = 0.0,
    val todayIn: Double = 0.0,
    val todayOut: Double = 0.0,
    val netFlow: Double = 0.0,
    val hidden: Boolean = false,
    val isScanning: Boolean = false,
    val isEmpty: Boolean = true,
    val isDemoData: Boolean = false,
    val pendingSmsReviews: List<SmsReviewItem> = emptyList(),
    val savingsGoal: SavingsGoal = SavingsGoal()
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val cryptoBalanceRepository: CryptoBalanceRepository,
    private val propFirmRepository: PropFirmRepository,
    private val scanner: SmsInboxScanner,
    private val seeder: DemoSmsSeeder,
    private val mobileBalanceParser: MobileBalanceParser,
    private val mobileBalanceUssdClient: MobileBalanceUssdClient,
    private val prefs: UserPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        // Cleans up duplicate/placeholder accounts left behind by earlier imports.
        viewModelScope.launch { repository.repairAccounts() }

        // Older builds seeded the samples without recording it; flag such a database as demo.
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
                repository.getAllTransactions(),
                prefs.areBalancesHidden,
                prefs.demoDataLoaded,
                cryptoBalanceRepository.balances
            ) { accounts, transactions, hidden, demoLoaded, cryptoBalances ->
                val walletCodes = BankRegistry.walletCodes
                val startOfToday = startOfToday()
                val internalTransferIds = FinancialInsights.internalTransferIds(transactions)

                val todayTransactions = transactions.filter {
                    it.timestamp >= startOfToday && it.id !in internalTransferIds
                }
                val todayIn = todayTransactions
                    .filter { it.type == TransactionType.CREDIT }
                    .sumOf { it.amount }
                val todayOut = todayTransactions
                    .filter { it.type == TransactionType.DEBIT }
                    .sumOf { it.amount }

                // Keep the dashboard carousel and expanded list sorted by the largest balance first.
                val accountsByBalance = accounts.sortedByDescending { it.balance }

                HomeUiState(
                    accounts = accountsByBalance,
                    cryptoBalances = cryptoBalances,
                    // Keep a wider recent pool so the Home filter can find the latest
                    // incoming or outgoing rows without rendering every transaction.
                    recentTransactions = transactions.take(30),
                    internalTransferIds = internalTransferIds,
                    totalBalance = accounts.sumOf { it.balance },
                    bankTotal = accounts.filter { !walletCodes.contains(it.bankCode) }.sumOf { it.balance },
                    walletTotal = accounts.filter { walletCodes.contains(it.bankCode) }.sumOf { it.balance },
                    todayIn = todayIn,
                    todayOut = todayOut,
                    netFlow = todayIn - todayOut,
                    hidden = hidden,
                    isEmpty = accounts.isEmpty(),
                    isDemoData = demoLoaded
                )
            }.collect { state ->
                _uiState.update { current ->
                    state.copy(
                        isScanning = current.isScanning,
                        pendingSmsReviews = current.pendingSmsReviews,
                        savingsGoal = current.savingsGoal,
                        cryptoTransactions = current.cryptoTransactions,
                        mobileBalanceSnapshots = current.mobileBalanceSnapshots,
                        checkingMobileBalance = current.checkingMobileBalance,
                        mobileBalanceFeedback = current.mobileBalanceFeedback,
                        propFirmAccounts = current.propFirmAccounts
                    )
                }
            }
        }
        viewModelScope.launch {
            propFirmRepository.accounts.collect { accounts ->
                _uiState.update { it.copy(propFirmAccounts = accounts) }
            }
        }
        viewModelScope.launch {
            cryptoBalanceRepository.transactions.collect { transactions ->
                _uiState.update { it.copy(cryptoTransactions = transactions) }
            }
        }
        viewModelScope.launch {
            repository.getSmsReviewQueue().collect { items ->
                _uiState.value = _uiState.value.copy(pendingSmsReviews = items)
            }
        }
        viewModelScope.launch {
            prefs.savingsGoal.collect { goal ->
                _uiState.update { it.copy(savingsGoal = goal) }
            }
        }
        viewModelScope.launch {
            prefs.mobileBalanceSnapshots.collect { snapshots ->
                _uiState.update { current ->
                    current.copy(
                        mobileBalanceSnapshots = snapshots,
                        mobileBalanceFeedback = if (
                            snapshots.isNotEmpty() && snapshots != current.mobileBalanceSnapshots
                        ) null else current.mobileBalanceFeedback
                    )
                }
            }
        }
    }

    private fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun toggleHidden() {
        viewModelScope.launch {
            prefs.setBalancesHidden(!_uiState.value.hidden)
        }
    }

    fun scanInbox() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScanning = true)
            try {
                scanner.scanInbox()
            } finally {
                _uiState.value = _uiState.value.copy(isScanning = false)
            }
        }
    }

    fun checkMobileBalance(network: MobileNetwork) {
        if (_uiState.value.checkingMobileBalance != null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(checkingMobileBalance = network, mobileBalanceFeedback = null)
            }
            try {
                val response = mobileBalanceUssdClient.request(network)
                val snapshot = mobileBalanceParser.parseUssd(
                    network = network,
                    response = response,
                    timestamp = System.currentTimeMillis()
                )
                if (snapshot == null) {
                    _uiState.update {
                        it.copy(
                            checkingMobileBalance = null,
                            mobileBalanceFeedback = MobileBalanceFeedback.UNRECOGNIZED_RESPONSE
                        )
                    }
                } else {
                    prefs.saveMobileBalanceSnapshot(snapshot)
                    _uiState.update {
                        it.copy(checkingMobileBalance = null, mobileBalanceFeedback = null)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: MobileBalanceUssdClient.MobileBalanceUssdException) {
                val feedback = when (error.failure) {
                    MobileBalanceUssdClient.Failure.PERMISSION_REQUIRED ->
                        MobileBalanceFeedback.PERMISSION_REQUIRED
                    MobileBalanceUssdClient.Failure.UNSUPPORTED -> MobileBalanceFeedback.UNSUPPORTED
                    MobileBalanceUssdClient.Failure.UNAVAILABLE -> MobileBalanceFeedback.UNAVAILABLE
                    MobileBalanceUssdClient.Failure.REQUEST_FAILED -> MobileBalanceFeedback.REQUEST_FAILED
                }
                _uiState.update {
                    it.copy(checkingMobileBalance = null, mobileBalanceFeedback = feedback)
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        checkingMobileBalance = null,
                        mobileBalanceFeedback = MobileBalanceFeedback.REQUEST_FAILED
                    )
                }
            }
        }
    }

    fun reportMobileBalanceFeedback(feedback: MobileBalanceFeedback) {
        _uiState.update {
            it.copy(checkingMobileBalance = null, mobileBalanceFeedback = feedback)
        }
    }

    fun loadDemoData() {
        viewModelScope.launch { seeder.seedDemoData() }
    }

    fun clearData() {
        viewModelScope.launch { repository.deleteAllData() }
    }

    fun updateTransaction(transaction: BankTransaction) {
        viewModelScope.launch { repository.updateTransaction(transaction) }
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

    fun updateSavingsGoal(goal: SavingsGoal) {
        viewModelScope.launch { prefs.setSavingsGoal(goal) }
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
