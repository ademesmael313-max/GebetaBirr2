package com.gebetabirr.ethiopia.domain.model

/** Saved monthly targets, persisted locally in Preferences DataStore. */
data class MonthlyBudgetTargets(
    val overallLimitEtb: Double? = null,
    /** Provider codes are the same stable codes used by [BankTransaction.bankCode]. */
    val providerLimitsEtb: Map<String, Double> = emptyMap()
)

enum class BudgetThreshold {
    NORMAL,
    WARNING,
    EXCEEDED
}

data class BudgetProgress(
    /** Null identifies the overall target; otherwise this is a registered bank or wallet code. */
    val providerCode: String?,
    val spentEtb: Double,
    val limitEtb: Double?,
    /** Positive means remaining, negative means over the limit. Null when no target is set. */
    val remainingEtb: Double?,
    /** Clamped to [0, 1] for drawing the progress bar. */
    val progressFraction: Float,
    /** Whole-number display percentage, floored to avoid showing a warning before 80%. */
    val percentage: Int,
    val threshold: BudgetThreshold,
    val debitCount: Int
)

data class BudgetUiState(
    val overall: BudgetProgress = BudgetProgress(
        providerCode = null,
        spentEtb = 0.0,
        limitEtb = null,
        remainingEtb = null,
        progressFraction = 0f,
        percentage = 0,
        threshold = BudgetThreshold.NORMAL,
        debitCount = 0
    ),
    /** Only providers with a saved target are listed. */
    val providerBudgets: List<BudgetProgress> = emptyList(),
    val targets: MonthlyBudgetTargets = MonthlyBudgetTargets(),
    val monthStartEpochMillis: Long = 0L,
    val calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN
) {
    val hasConfiguredBudgets: Boolean
        get() = overall.limitEtb != null || providerBudgets.isNotEmpty()

    val progressItems: List<BudgetProgress>
        get() = listOf(overall) + providerBudgets
}
