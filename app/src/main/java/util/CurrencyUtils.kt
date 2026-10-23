package com.gebetabirr.ethiopia.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object CurrencyUtils {

    private val formatter = DecimalFormat(
        "#,##0.00",
        DecimalFormatSymbols(Locale.US)
    )

    fun formatAmount(amount: Double): String = formatter.format(amount)

    fun formatBalance(amount: Double, hidden: Boolean): String {
        return if (hidden) "••••••" else "ETB ${formatAmount(amount)}"
    }

    fun formatSignedAmount(amount: Double, type: com.gebetabirr.ethiopia.domain.model.TransactionType): String {
        val sign = if (type == com.gebetabirr.ethiopia.domain.model.TransactionType.CREDIT) "+" else "-"
        return "${sign}ETB ${formatAmount(amount)}"
    }
}