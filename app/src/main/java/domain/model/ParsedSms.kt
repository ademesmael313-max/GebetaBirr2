package com.gebetabirr.ethiopia.domain.model

data class ParsedSms(
    val bankCode: String,
    val accountMask: String,
    val transactionType: TransactionType?,
    val transactionAmount: Double?,
    val balance: Double?,
    val description: String,
    val timestamp: Long,
    /** Name of the transfer counterparty (sender on credits, receiver on debits), if the SMS names them. */
    val counterpartyName: String? = null,
    /** Masked account number of the transfer counterparty. Never a user-owned account. */
    val counterpartyMask: String? = null,
    /** Unmodified SMS body, kept for search and debugging. */
    val rawBody: String = "",
    /** Optional parser warning for classifications that should be checked by the user. */
    val reviewReason: String? = null
)
