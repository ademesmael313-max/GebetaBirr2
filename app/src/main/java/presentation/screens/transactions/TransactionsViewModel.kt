package com.gebetabirr.ethiopia.presentation.screens.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.MonthlyCategoryBreakdownItem
import com.gebetabirr.ethiopia.domain.model.InternalTransferSuggestion
import com.gebetabirr.ethiopia.domain.model.TransactionCategoryIds
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.util.MonthlyCategoryBreakdownCalculator
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.domain.util.FinancialInsights
import com.gebetabirr.ethiopia.domain.util.InternalTransferMatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

data class TransactionsUiState(
    val allTransactions: List<BankTransaction> = emptyList(),
    val filteredTransactions: List<BankTransaction> = emptyList(),
    val customTags: List<CustomTransactionTag> = emptyList(),
    val monthlyCategoryBreakdown: List<MonthlyCategoryBreakdownItem> = emptyList(),
    val searchQuery: String = "",
    val typeFilter: TransactionType? = null,
    val categoryFilter: String? = null,
    val bankFilter: String? = null,
    val sortByAmountDescending: Boolean = false,
    val internalTransferIds: Set<Long> = emptySet(),
    val transferSuggestions: List<InternalTransferSuggestion> = emptyList(),
    val linkedPeerProviderCodes: Map<Long, String> = emptyMap(),
    val recentlyLinkedSuggestion: InternalTransferSuggestion? = null,
    val isBalanceHidden: Boolean = false,
    val pendingReviewCount: Int = 0
)

private data class TransactionsLedgerSnapshot(
    val transactions: List<BankTransaction>,
    val customTags: List<CustomTransactionTag>,
    val isBalanceHidden: Boolean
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
                repository.observeCustomTransactionTags(),
                preferences.areBalancesHidden,
                monthBoundaryTicks()
            ) { transactions, customTags, hidden, _ ->
                TransactionsLedgerSnapshot(transactions, customTags, hidden)
            }.collect { snapshot ->
                val currentFilter = _uiState.value.categoryFilter
                val validCustomTagIds = snapshot.customTags.mapTo(mutableSetOf()) { it.id }
                val normalizedCategoryFilter = when {
                    currentFilter == null -> null
                    currentFilter == TransactionCategoryIds.UNCATEGORIZED -> currentFilter
                    currentFilter in TransactionCategoryIds.defaultIds -> currentFilter
                    currentFilter in validCustomTagIds -> currentFilter
                    currentFilter.startsWith(TransactionCategoryIds.CUSTOM_PREFIX) ->
                        TransactionCategoryIds.UNCATEGORIZED
                    else -> null
                }
                _uiState.value = _uiState.value.copy(
                    allTransactions = snapshot.transactions,
                    customTags = snapshot.customTags,
                    monthlyCategoryBreakdown = MonthlyCategoryBreakdownCalculator.calculate(
                        transactions = snapshot.transactions,
                        customTags = snapshot.customTags
                    ),
                    internalTransferIds = FinancialInsights.internalTransferIds(snapshot.transactions),
                    transferSuggestions = InternalTransferMatcher.suggestPairs(snapshot.transactions),
                    linkedPeerProviderCodes =
                        InternalTransferMatcher.linkedPeerProviderCodes(snapshot.transactions),
                    categoryFilter = normalizedCategoryFilter,
                    isBalanceHidden = snapshot.isBalanceHidden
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

    fun setCategoryFilter(categoryId: String?) {
        _uiState.value = _uiState.value.copy(categoryFilter = categoryId)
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

    /** Clears search, direction, category, and provider filters while preserving the chosen sort order. */
    fun resetFilters() {
        _uiState.value = _uiState.value.copy(
            searchQuery = "",
            typeFilter = null,
            categoryFilter = null,
            bankFilter = null
        )
        applyFilters()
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
        if (state.categoryFilter != null) {
            val validCustomIds = state.customTags.mapTo(mutableSetOf()) { it.id }
            filtered = if (state.categoryFilter == TransactionCategoryIds.UNCATEGORIZED) {
                filtered.filter { transaction ->
                    val categoryId = transaction.categoryId
                    categoryId == null ||
                        (categoryId !in TransactionCategoryIds.defaultIds && categoryId !in validCustomIds)
                }
            } else {
                filtered.filter { it.categoryId == state.categoryFilter }
            }
        }
        if (state.bankFilter != null) {
            filtered = filtered.filter { it.bankCode == state.bankFilter }
        }
        if (state.searchQuery.isNotBlank()) {
            val q = state.searchQuery.lowercase()
            val customNames = state.customTags.associate { it.id to it.name.lowercase() }
            filtered = filtered.filter { transaction ->
                transaction.description.lowercase().contains(q) ||
                    transaction.bankCode.lowercase().contains(q) ||
                    transaction.smsBody.lowercase().contains(q) ||
                    transaction.counterpartyName?.lowercase()?.contains(q) == true ||
                    transaction.counterpartyMask?.lowercase()?.contains(q) == true ||
                    transaction.accountHolderName?.lowercase()?.contains(q) == true ||
                    transaction.note?.lowercase()?.contains(q) == true ||
                    transaction.categoryId?.let(customNames::get)?.contains(q) == true
            }
        }

        filtered = if (state.sortByAmountDescending) {
            filtered.sortedWith(compareByDescending<BankTransaction> { it.amount }.thenByDescending { it.timestamp })
        } else {
            filtered.sortedByDescending { it.timestamp }
        }

        _uiState.value = state.copy(filteredTransactions = filtered)
    }

    private fun monthBoundaryTicks(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            val nextMonthStart = Calendar.getInstance().apply {
                timeInMillis = System.currentTimeMillis()
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MONTH, 1)
            }.timeInMillis
            delay((nextMonthStart - System.currentTimeMillis()).coerceAtLeast(1L))
        }
    }

    private companion object {
        const val LINK_CONFIRMATION_DURATION_MS = 850L
    }
}
