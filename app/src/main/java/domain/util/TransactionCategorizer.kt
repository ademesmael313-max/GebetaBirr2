package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction

/** Small on-device keyword categorizer used for budget estimates; it does not alter transactions. */
object TransactionCategorizer {
    val categories = listOf("Food", "Transport", "Bills", "Shopping", "Other")

    fun categoryOf(transaction: BankTransaction): String {
        val text = listOfNotNull(
            transaction.description,
            transaction.counterpartyName,
            transaction.counterpartyMask
        ).joinToString(" ").lowercase()

        return when {
            listOf("cafe", "restaurant", "food", "lunch", "dinner", "coffee", "grocery", "market")
                .any { text.contains(it) } -> "Food"
            listOf("fuel", "taxi", "ride", "transport", "bus", "parking", "uber")
                .any { text.contains(it) } -> "Transport"
            listOf("electric", "water", "internet", "ethiotelecom", "telecom", "bill", "utility")
                .any { text.contains(it) } -> "Bills"
            listOf("shop", "store", "clothing", "purchase", "mall", "retail")
                .any { text.contains(it) } -> "Shopping"
            else -> "Other"
        }
    }
}
