package com.gebetabirr.ethiopia.domain.model

/** A locally stored read-only activity record fetched from a connected exchange. */
data class CryptoTransaction(
    /** Provider ID prefixed with the activity kind so IDs from different endpoints cannot clash. */
    val id: String,
    val exchangeCode: String,
    /** Stable key such as deposit, withdrawal, fiat_buy, or pay. */
    val kind: String,
    val asset: String,
    /** Decimal string kept exact; direction is carried separately. */
    val amount: String,
    val isIncoming: Boolean,
    val timestampEpochMs: Long,
    val status: String,
    val secondaryAmount: String? = null,
    val secondaryAsset: String? = null,
    val secondaryIsIncoming: Boolean? = null,
    val feeAmount: String? = null,
    val feeAsset: String? = null,
    /** Network, payment method, or Binance Pay order type; never a raw API response. */
    val details: String? = null,
    /** Minimal counterparty label; email addresses, phone numbers, and account IDs are not stored. */
    val counterparty: String? = null
)
