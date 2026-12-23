package com.gebetabirr.ethiopia.domain.model

/** A locally detected debit/credit candidate that still requires explicit user confirmation. */
data class InternalTransferSuggestion(
    val debit: BankTransaction,
    val credit: BankTransaction,
    val amountDifferenceEtb: Double,
    val timestampDeltaMillis: Long
) {
    /** Stable key used for Compose item identity; it does not encode account or transaction text. */
    val pairKey: String
        get() = "${minOf(debit.id, credit.id)}:${maxOf(debit.id, credit.id)}"
}
