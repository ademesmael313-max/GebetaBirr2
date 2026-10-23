package com.gebetabirr.ethiopia.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object CurrencyUtils {

    private fun formatter(): DecimalFormat = DecimalFormat(
        "#,##0.00",
        DecimalFormatSymbols(Locale.US)
    )

    private const val MASK = "••••••"

    fun formatAmount(amount: Double): String = formatter().format(amount)

    /** Amount without currency prefix, masked when balances are hidden. */
    fun formatAmountHidden(amount: Double, hidden: Boolean): String =
        if (hidden) MASK else formatAmount(amount)

    fun formatBalance(amount: Double, hidden: Boolean): String {
        return if (hidden) MASK else "ETB ${formatAmount(amount)}"
    }

    fun formatSignedAmount(amount: Double, type: com.gebetabirr.ethiopia.domain.model.TransactionType): String {
        val sign = if (type == com.gebetabirr.ethiopia.domain.model.TransactionType.CREDIT) "+" else "-"
        return "${sign}ETB ${formatAmount(amount)}"
    }

    /** "+1,200.00" / "-1,200.00" without the currency prefix, masked when hidden. */
    fun formatSignedAmount(amount: Double, isCredit: Boolean, hidden: Boolean): String {
        if (hidden) return MASK
        val sign = if (isCredit) "+" else "-"
        return "$sign${formatAmount(amount)}"
    }
}
