package com.gebetabirr.ethiopia.domain.model

/** A locally stored crypto holding parsed from a dated exchange email. */
data class CryptoBalance(
    val exchangeCode: String,
    val exchangeName: String,
    val asset: String,
    /** Kept as a decimal string so small token amounts are not rounded. */
    val amount: String,
    val asOfEpochMs: Long
)
