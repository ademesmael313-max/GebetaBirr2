package com.gebetabirr.ethiopia.presentation.screens.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.InternalTransferSuggestion
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.domain.util.FinancialInsights
import com.gebetabirr.ethiopia.domain.util.InternalTransferMatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TransactionsUiState(
    val allTransactions: List<BankTransaction> = emptyList(),
    val filteredTransactions: List<BankTransaction> = emptyList(),
    val searchQuery: String = "",
    val typeFilter: TransactionType? = null,
    val bankFilter: String? = null,
    val sortByAmountDescending: Boolean = false,
    val internalTransferIds: Set<Long> = emptySet(),
    val transferSuggestions: List<InternalTransferSuggestion> = emptyList(),
    val linkedPeerProviderCodes: Map<Long, String> = emptyMap(),
    val recentlyLinkedSuggestion: InternalTransferSuggestion? = null,
    val isBalanceHidden: Boolean = false,
    val pendingReviewCount: Int = 0
)

@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val preferences: UserPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionsUiState())
    val uiState: StateFlow<TransactionsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.getAllTransactions(),
                preferences.areBalancesHidden
            ) { transactions, hidden -> transactions to hidden }
                .collect { (transactions, hidden) ->
                    _uiState.value = _uiState.value.copy(
                        allTransactions = transactions,
                        internalTransferIds = FinancialInsights.internalTransferIds(transactions),
                        transferSuggestions = InternalTransferMatcher.suggestPairs(transactions),
                        linkedPeerProviderCodes =
                            InternalTransferMatcher.linkedPeerProviderCodes(transactions),
                        isBalanceHidden = hidden
                    )
                    applyFilters()
                }
        }
        viewModelScope.launch {
            repository.getSmsReviewQueue().collect { items ->
                _uiState.value = _uiState.value.copy(pendingReviewCount = items.size)
            }
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
        applyFilters()
    }

    fun setTypeFilter(type: TransactionType?) {
        _uiState.value = _uiState.value.copy(typeFilter = type)
        applyFilters()
    }

    fun setBankFilter(bankCode: String?) {
        _uiState.value = _uiState.value.copy(bankFilter = bankCode)
        applyFilters()
    }

    fun toggleAmountSort() {
        _uiState.value = _uiState.value.copy(
            sortByAmountDescending = !_uiState.value.sortByAmountDescending
        )
        applyFilters()
    }

    /** Clears search, direction, and provider filters while preserving the chosen sort order. */
    fun resetFilters() {
        _uiState.value = _uiState.value.copy(
            searchQuery = "",
            typeFilter = null,
            bankFilter = null
        )
        applyFilters()
    }

    fun updateTransaction(transaction: BankTransaction) {
        viewModelScope.launch { repository.updateTransaction(transaction) }
    }

    fun linkInternalTransferPair(suggestion: InternalTransferSuggestion) {
        _uiState.value = _uiState.value.copy(recentlyLinkedSuggestion = suggestion)
        viewModelScope.launch {
            val linked = repository.linkInternalTransferPair(
                debitTransactionId = suggestion.debit.id,
                creditTransactionId = suggestion.credit.id
            )
            if (!linked) {
                if (_uiState.value.recentlyLinkedSuggestion?.pairKey == suggestion.pairKey) {
                    _uiState.value = _uiState.value.copy(recentlyLinkedSuggestion = null)
                }
                return@launch
            }

            delay(LINK_CONFIRMATION_DURATION_MS)
            if (_uiState.value.recentlyLinkedSuggestion?.pairKey == suggestion.pairKey) {
                _uiState.value = _uiState.value.copy(recentlyLinkedSuggestion = null)
            }
        }
    }

    fun dismissInternalTransferSuggestion(suggestion: InternalTransferSuggestion) {
        viewModelScope.launch {
            repository.dismissInternalTransferSuggestion(
                debitTransactionId = suggestion.debit.id,
                creditTransactionId = suggestion.credit.id
            )
        }
    }

    fun unlinkInternalTransferPair(transactionId: Long) {
        viewModelScope.launch { repository.unlinkInternalTransferPair(transactionId) }
    }

    private fun applyFilters() {
        val state = _uiState.value
        var filtered = state.allTransactions

        if (state.typeFilter != null) {
            filtered = filtered.filter { it.type == state.typeFilter }
        }
        if (state.bankFilter != null) {
            filtered = filtered.filter { it.bankCode == state.bankFilter }
        }
        if (state.searchQuery.isNotBlank()) {
            val q = state.searchQuery.lowercase()
            filtered = filtered.filter {
                it.description.lowercase().contains(q) ||
                    it.bankCode.lowercase().contains(q) ||
                    it.smsBody.lowercase().contains(q) ||
                    it.counterpartyName?.lowercase()?.contains(q) == true ||
                    it.counterpartyMask?.lowercase()?.contains(q) == true ||
                    it.accountHolderName?.lowercase()?.contains(q) == true
            }
        }

        filtered = if (state.sortByAmountDescending) {
            filtered.sortedWith(compareByDescending<BankTransaction> { it.amount }.thenByDescending { it.timestamp })
        } else {
            filtered.sortedByDescending { it.timestamp }
        }

        _uiState.value = state.copy(filteredTransactions = filtered)
    }

    private companion object {
        const val LINK_CONFIRMATION_DURATION_MS = 850L
    }
}
