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
    val runningBalance: Double?,
    /** Sender/receiver account holder name — belongs to the transaction, never to the account list. */
    val counterpartyName: String? = null,
    /** Sender/receiver masked account number — belongs to the transaction, never to the account list. */
    val counterpartyMask: String? = null,
    /** Account-holder name read from the bank's greeting, when present in the SMS. */
    val accountHolderName: String? = null,
    /** Shared ID for an explicitly user-linked debit/credit pair. */
    val linkedTransferGroupId: String? = null,
    /** Null = use the conservative matcher; false = user declined/unlinked; true = internal. */
    val isInternalTransfer: Boolean? = null,
    /** Stable built-in ID or custom tag ID; null means Uncategorized. */
    val categoryId: String? = null,
    /** Optional user-authored local note. */
    val note: String? = null
)
