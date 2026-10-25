package com.gebetabirr.ethiopia.presentation.screens.analytics

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CategoryLimit
import com.gebetabirr.ethiopia.domain.model.RecurringPayment
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.domain.util.FinancialInsights
import com.gebetabirr.ethiopia.presentation.components.DonutSlice
import com.gebetabirr.ethiopia.presentation.components.MonthlyData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

data class AnalyticsUiState(
    val donutSlices: List<DonutSlice> = emptyList(),
    val totalBalance: Double = 0.0,
    val monthlyData: List<MonthlyData> = emptyList(),
    val recurringPayments: List<RecurringPayment> = emptyList(),
    val internalTransferCount: Int = 0,
    val transactions: List<BankTransaction> = emptyList(),
    val allTransactions: List<BankTransaction> = emptyList(),
    val categoryLimit: CategoryLimit = CategoryLimit()
)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val prefs: UserPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalyticsUiState())
    val uiState: StateFlow<AnalyticsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.getAllAccounts(),
                repository.getAllTransactions(),
                prefs.categoryLimit
            ) { accounts, transactions, categoryLimit ->
                val grouped = accounts.groupBy { it.bankCode }
                val slices = grouped.map { (code, accs) ->
                    val info = BankRegistry.findByCode(code)
                    val color = try {
                        Color(android.graphics.Color.parseColor(info?.brandColorHex ?: "#888888"))
                    } catch (e: Exception) {
                        Color.Gray
                    }
                    DonutSlice(
                        bankCode = code,
                        amount = accs.sumOf { it.balance },
                        color = color
                    )
                }.sortedByDescending { it.amount }

                val internalTransferIds = FinancialInsights.internalTransferIds(transactions)
                val externalTransactions = transactions.filter { it.id !in internalTransferIds }
                val recurringPayments = FinancialInsights.recurringPayments(transactions)

                val cal = Calendar.getInstance()
                val monthlyList = (0..5).map { monthsAgo ->
                    cal.timeInMillis = System.currentTimeMillis()
                    cal.add(Calendar.MONTH, -monthsAgo)
                    val monthStart = cal.apply {
                        set(Calendar.DAY_OF_MONTH, 1)
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                    }.timeInMillis
                    cal.add(Calendar.MONTH, 1)
                    val monthEnd = cal.timeInMillis

                    val monthTxs = externalTransactions.filter { it.timestamp in monthStart until monthEnd }
                    val income = monthTxs.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount }
                    val expense = monthTxs.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount }

                    val sdf = java.text.SimpleDateFormat("MMM", java.util.Locale.getDefault())
                    MonthlyData(
                        label = sdf.format(java.util.Date(monthStart)),
                        income = income,
                        expense = expense
                    )
                }.reversed()

                AnalyticsUiState(
                    donutSlices = slices,
                    totalBalance = accounts.sumOf { it.balance },
                    monthlyData = monthlyList,
                    recurringPayments = recurringPayments,
                    internalTransferCount = internalTransferIds.size / 2,
                    transactions = externalTransactions,
                    allTransactions = transactions,
                    categoryLimit = categoryLimit
                )
            }.collect { _uiState.value = it }
        }
    }

    fun updateCategoryLimit(category: String, amount: Double) {
        viewModelScope.launch {
            prefs.setCategoryLimit(CategoryLimit(category = category, monthlyAmount = amount))
        }
    }
}
