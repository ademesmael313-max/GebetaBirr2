package com.gebetabirr.ethiopia.presentation.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.data.sms.DemoSmsSeeder
import com.gebetabirr.ethiopia.data.sms.SmsInboxScanner
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.domain.util.FinancialInsights
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

data class HomeUiState(
    val accounts: List<BankAccount> = emptyList(),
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
    val isDemoData: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val scanner: SmsInboxScanner,
    private val seeder: DemoSmsSeeder,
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
                prefs.demoDataLoaded
            ) { accounts, transactions, hidden, demoLoaded ->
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
                _uiState.value = state.copy(isScanning = _uiState.value.isScanning)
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

    fun loadDemoData() {
        viewModelScope.launch { seeder.seedDemoData() }
    }

    fun clearData() {
        viewModelScope.launch { repository.deleteAllData() }
    }

    fun updateTransaction(transaction: BankTransaction) {
        viewModelScope.launch { repository.updateTransaction(transaction) }
    }
}
