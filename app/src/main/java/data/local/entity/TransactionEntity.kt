package com.gebetabirr.ethiopia.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val bankCode: String,
    val accountMask: String,
    val type: String,
    val amount: Double,
    val description: String,
    val timestamp: Long,
    val smsBody: String,
    val runningBalance: Double?
)