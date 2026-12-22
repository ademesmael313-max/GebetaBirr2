package com.gebetabirr.ethiopia.presentation.screens.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import javax.inject.Inject

data class TransactionsUiState(
    val allTransactions: List<BankTransaction> = emptyList(),
    val filteredTransactions: List<BankTransaction> = emptyList(),
    val searchQuery: String = "",
    val typeFilter: TransactionType? = null,
    val bankFilter: String? = null,
    val sortByAmountDescending: Boolean = false,
    val internalTransferIds: Set<Long> = emptySet(),
    val pendingReviewCount: Int = 0
)

@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val repository: FinanceRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionsUiState())
    val uiState: StateFlow<TransactionsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.getAllTransactions().collect { txs ->
                _uiState.value = _uiState.value.copy(
                    allTransactions = txs,
                    internalTransferIds = FinancialInsights.internalTransferIds(txs)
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
}
