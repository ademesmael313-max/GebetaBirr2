package com.gebetabirr.ethiopia.presentation.screens.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.domain.util.CalendarPeriodUtils
import com.gebetabirr.ethiopia.domain.util.FinancialInsights
import com.gebetabirr.ethiopia.domain.util.InternalTransferMatcher
import com.gebetabirr.ethiopia.domain.util.calendarMonthBoundaryTicks
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DetailUiState(
    val accounts: List<BankAccount> = emptyList(),
    val selectedAccount: BankAccount? = null,
    val transactions: List<BankTransaction> = emptyList(),
    val customTags: List<CustomTransactionTag> = emptyList(),
    val internalTransferIds: Set<Long> = emptySet(),
    val linkedPeerProviderCodes: Map<Long, String> = emptyMap(),
    val monthCredit: Double = 0.0,
    val monthDebit: Double = 0.0,
    val hidden: Boolean = false,
    val calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN
)

@HiltViewModel
class BankDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: FinanceRepository,
    private val prefs: UserPreferences
) : ViewModel() {

    private val bankCode: String = savedStateHandle["bankCode"] ?: ""
    private val accountId: Long? = savedStateHandle.get<Long>("accountId")
        ?.takeIf { it >= 0L }
    private val balancesHiddenAtOpen: Boolean =
        savedStateHandle.get<Boolean>("balancesHidden") ?: false

    private val _uiState = MutableStateFlow(
        DetailUiState(hidden = balancesHiddenAtOpen)
    )
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.getAccountsByBank(bankCode),
                repository.getTransactionsByBank(bankCode),
                repository.getAllTransactions(),
                repository.observeCustomTransactionTags(),
                prefs.areBalancesHidden,
                prefs.calendarSystem,
                calendarMonthBoundaryTicks(prefs.calendarSystem, budgetPeriods = false)
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val accounts = values[0] as List<BankAccount>
                @Suppress("UNCHECKED_CAST")
                val transactions = values[1] as List<BankTransaction>
                @Suppress("UNCHECKED_CAST")
                val allTransactions = values[2] as List<BankTransaction>
                @Suppress("UNCHECKED_CAST")
                val customTags = values[3] as List<CustomTransactionTag>
                val hidden = values[4] as Boolean
                val calendarSystem = values[5] as CalendarSystem
                val internalTransferIds = FinancialInsights.internalTransferIds(allTransactions)
                val monthPeriod = CalendarPeriodUtils.displayMonthPeriod(
                    System.currentTimeMillis(),
                    calendarSystem
                )
                val monthTxs = transactions.filter {
                    it.timestamp >= monthPeriod.startEpochMillis &&
                        it.timestamp < monthPeriod.endEpochMillis &&
                        it.id !in internalTransferIds
                }
                val credit = monthTxs.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount }
                val debit = monthTxs.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount }

                DetailUiState(
                    accounts = accounts,
                    selectedAccount = accountId?.let { selectedId ->
                        accounts.firstOrNull { it.id == selectedId }
                    } ?: if (accountId == null) accounts.firstOrNull() else null,
                    transactions = transactions,
                    customTags = customTags,
                    internalTransferIds = internalTransferIds,
                    linkedPeerProviderCodes =
                        InternalTransferMatcher.linkedPeerProviderCodes(allTransactions),
                    monthCredit = credit,
                    monthDebit = debit,
                    hidden = hidden,
                    calendarSystem = calendarSystem
                )
            }.collect { _uiState.value = it }
        }
    }

    fun selectAccount(account: BankAccount) {
        _uiState.value = _uiState.value.copy(selectedAccount = account)
    }

    fun updateTransaction(transaction: BankTransaction) {
        viewModelScope.launch { repository.updateTransaction(transaction) }
    }

    fun createCustomTransactionTag(name: String) {
        viewModelScope.launch { repository.createCustomTransactionTag(name) }
    }

    fun renameCustomTransactionTag(id: String, name: String) {
        viewModelScope.launch { repository.renameCustomTransactionTag(id, name) }
    }

    fun deleteCustomTransactionTag(id: String) {
        viewModelScope.launch { repository.deleteCustomTransactionTag(id) }
    }

    fun unlinkInternalTransferPair(transactionId: Long) {
        viewModelScope.launch { repository.unlinkInternalTransferPair(transactionId) }
    }
}
