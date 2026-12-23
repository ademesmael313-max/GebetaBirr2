package com.gebetabirr.ethiopia.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "custom_transaction_tags")
data class CustomTransactionTagEntity(
    @PrimaryKey
    val id: String,
    val name: String
)
