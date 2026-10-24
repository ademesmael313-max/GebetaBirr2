package com.gebetabirr.ethiopia.domain.model

data class RecurringPayment(
    val bankCode: String,
    val label: String,
    val averageAmount: Double,
    val lastPaidAt: Long,
    val nextExpectedAt: Long,
    val intervalDays: Int
)
