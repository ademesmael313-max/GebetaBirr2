package com.gebetabirr.ethiopia.domain.model

/** A transaction row that was inserted now, rather than enriched or deduplicated. */
data class TransactionArrival(
    val transactionId: Long,
    /** Resolved account row, or null when this message could not identify one. */
    val accountId: Long?,
    val bankCode: String,
    val type: TransactionType,
    val timestamp: Long,
    /** Present only when this new alert also moved the account to a newer, different balance. */
    val previousBalance: Double? = null,
    val newBalance: Double? = null
)

/** One in-app delivery of one or more new transaction arrivals. */
data class TransactionArrivalUpdate(
    val id: Long,
    val arrivals: List<TransactionArrival>,
    /** Background and bulk updates are grouped and avoid per-row spotlight expansion. */
    val isQuiet: Boolean
)
