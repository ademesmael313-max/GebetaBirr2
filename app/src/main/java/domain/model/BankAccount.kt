package com.gebetabirr.ethiopia.domain.model

data class BankAccount(
    val id: Long = 0L,
    val bankCode: String,
    val accountMask: String,
    val balance: Double,
    val lastUpdated: Long = System.currentTimeMillis()
)