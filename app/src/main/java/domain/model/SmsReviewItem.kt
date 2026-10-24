package com.gebetabirr.ethiopia.domain.model

data class SmsReviewItem(
    val id: Long,
    val sender: String,
    val body: String,
    val timestamp: Long,
    val suggestedBankCode: String?,
    val suggestedType: TransactionType?,
    val suggestedAmount: Double?,
    val reason: String
)
