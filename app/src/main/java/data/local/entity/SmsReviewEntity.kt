package com.gebetabirr.ethiopia.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sms_review",
    indices = [Index(value = ["fingerprint"], unique = true)]
)
data class SmsReviewEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sender: String,
    val body: String,
    val timestamp: Long,
    val suggestedBankCode: String? = null,
    val suggestedType: String? = null,
    val suggestedAmount: Double? = null,
    val reason: String,
    val fingerprint: String
)
