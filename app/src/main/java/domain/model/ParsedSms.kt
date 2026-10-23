package com.gebetabirr.ethiopia.domain.model

data class ParsedSms(
    val bankCode: String,
    val accountMask: String,
    val transactionType: TransactionType?,
    val transactionAmount: Double?,
    val balance: Double?,
    val description: String,
    val timestamp: Long
)