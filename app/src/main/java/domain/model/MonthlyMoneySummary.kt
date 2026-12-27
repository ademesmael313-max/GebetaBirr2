package com.gebetabirr.ethiopia.domain.model

/** Pure ledger result for one display-calendar month. ETB totals are nullable when absent or out of range. */
data class MonthlyMoneySummary(
    val selectedMonthOffset: Int,
    val monthStartEpochMillis: Long,
    val monthEndEpochMillis: Long,
    val rangeEndExclusiveEpochMillis: Long,
    val comparisonMonthStartEpochMillis: Long,
    val comparisonMonthEndEpochMillis: Long,
    val comparisonRangeEndExclusiveEpochMillis: Long,
    val isCurrentMonth: Boolean,
    val hasAnyActivity: Boolean,
    val expenseTransactionCount: Int,
    val incomeTransactionCount: Int,
    val totalSpentEtb: Double?,
    val totalReceivedEtb: Double?,
    val topCategories: List<MonthlyCategoryBreakdownItem>,
    val largestExpense: MonthlyMoneySummaryExpense?,
    val spendingChange: MonthlyMoneySpendingChange?,
    val comparisonUnavailableReason: MonthlyMoneySummaryComparisonUnavailableReason?
)

data class MonthlyMoneySummaryExpense(
    val amountEtb: Double,
    val timestamp: Long,
    val categoryId: String?,
    val customCategoryName: String?
)

/** Difference is current-period spending minus comparable previous-period spending. */
data class MonthlyMoneySpendingChange(
    val currentSpentEtb: Double,
    val previousSpentEtb: Double,
    val differenceEtb: Double,
    /** Percentage points, e.g. 12.5 means a 12.5% increase; null when no safe base exists. */
    val percentageChange: Double?,
    val previousPeriodHadActivity: Boolean,
    val previousExpenseTransactionCount: Int
)

enum class MonthlyMoneySummaryComparisonUnavailableReason {
    NO_ACTIVITY_IN_SELECTED_PERIOD,
    FIRST_RECORDED_MONTH,
    AMOUNT_OUT_OF_RANGE
}
