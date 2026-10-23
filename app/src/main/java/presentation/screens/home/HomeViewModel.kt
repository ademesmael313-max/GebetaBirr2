package com.gebetabirr.ethiopia.presentation.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.sms.DemoSmsSeeder
import com.gebetabirr.ethiopia.data.sms.SmsInboxScanner
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val accounts: List<BankAccount> = emptyList(),
    val recentTransactions: List<BankTransaction> = emptyList(),
    val totalBalance: Double = 0.0,
    val bankTotal: Double = 0.0,
    val walletTotal: Double = 0.0,
    val hidden: Boolean = false,
    val isScanning: Boolean = false,
    val selectedTab: Int = 0,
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

    val hiddenFlow = prefs.areBalancesHidden
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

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
                val walletCodes = com.gebetabirr.ethiopia.data.registry.BankRegistry.walletCodes
                val bankTotal = accounts.filter { !walletCodes.contains(it.bankCode) }.sumOf { it.balance }
                val walletTotal = accounts.filter { walletCodes.contains(it.bankCode) }.sumOf { it.balance }
                HomeUiState(
                    accounts = accounts,
                    recentTransactions = transactions.take(5),
                    totalBalance = accounts.sumOf { it.balance },
                    bankTotal = bankTotal,
                    walletTotal = walletTotal,
                    hidden = hidden,
                    isEmpty = accounts.isEmpty(),
                    isDemoData = demoLoaded
                )
            }.collect { _uiState.value = it }
        }
    }

    fun setTab(index: Int) {
        _uiState.value = _uiState.value.copy(selectedTab = index)
    }

    fun toggleHidden() {
        viewModelScope.launch {
            prefs.setBalancesHidden(!_uiState.value.hidden)
        }
    }

    fun scanInbox() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScanning = true)
            scanner.scanInbox()
            _uiState.value = _uiState.value.copy(isScanning = false)
        }
    }

    fun loadDemoData() {
        viewModelScope.launch {
            seeder.seedDemoData()
        }
    }

    fun clearData() {
        viewModelScope.launch {
            repository.deleteAllData()
        }
    }

    fun getFilteredAccounts(): List<BankAccount> {
        val state = _uiState.value
        val walletCodes = com.gebetabirr.ethiopia.data.registry.BankRegistry.walletCodes
        return when (state.selectedTab) {
            1 -> state.accounts.filter { !walletCodes.contains(it.bankCode) }
            2 -> state.accounts.filter { walletCodes.contains(it.bankCode) }
            else -> state.accounts
        }
    }

    fun getLastTransactionForAccount(bankCode: String, accountMask: String): BankTransaction? {
        return _uiState.value.recentTransactions.firstOrNull {
            it.bankCode == bankCode && it.accountMask == accountMask
        }
    }
}