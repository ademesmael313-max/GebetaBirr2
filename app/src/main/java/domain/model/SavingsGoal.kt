package com.gebetabirr.ethiopia.domain.model

data class SavingsGoal(
    val title: String = "Emergency fund",
    val savedAmount: Double = 0.0,
    val targetAmount: Double = 50_000.0
) {
    val progress: Float
        get() = if (targetAmount <= 0.0) 0f else (savedAmount / targetAmount).toFloat().coerceIn(0f, 1f)
}
