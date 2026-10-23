package com.gebetabirr.ethiopia.domain.model

data class BankTransaction(
    val id: Long = 0L,
    val bankCode: String,
    val accountMask: String,
    val type: TransactionType,
    val amount: Double,
    val description: String,
    val timestamp: Long,
    val smsBody: String,
    val runningBalance: Double? = null
)