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
    val runningBalance: Double? = null,
    /** Name of the transfer counterparty (sender on credits, receiver on debits), if known. */
    val counterpartyName: String? = null,
    /** Masked account number of the transfer counterparty, if known. */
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
