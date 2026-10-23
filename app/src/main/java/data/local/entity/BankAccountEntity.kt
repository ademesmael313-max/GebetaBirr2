package com.gebetabirr.ethiopia.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bank_accounts",
    indices = [Index(value = ["bankCode", "accountMask"], unique = true)]
)
data class BankAccountEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val bankCode: String,
    val accountMask: String,
    val balance: Double,
    val lastUpdated: Long
)