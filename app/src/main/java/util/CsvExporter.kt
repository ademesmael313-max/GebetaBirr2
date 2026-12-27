package com.gebetabirr.ethiopia.util

import android.content.Context
import android.net.Uri
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import java.io.IOException
import java.io.OutputStreamWriter
import java.util.Locale

object CsvExporter {

    fun exportToUri(
        context: Context,
        uri: Uri,
        transactions: List<BankTransaction>,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ) {
        val outputStream = context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Could not open the selected CSV destination")
        outputStream.use { stream ->
            val writer = OutputStreamWriter(stream)
            writer.write("Date,Bank,Account,Type,Amount,Description,Balance\n")
            for (tx in transactions) {
                val bankName = BankRegistry.findByCode(tx.bankCode)?.name ?: tx.bankCode
                val date = DateUtils.formatDateTime(tx.timestamp, calendarSystem, locale)
                val type = tx.type.name
                val amount = CurrencyUtils.formatAmount(tx.amount)
                val desc = tx.description.replace(",", ";").replace("\n", " ")
                val balance = tx.runningBalance?.let { CurrencyUtils.formatAmount(it) } ?: ""
                writer.write("$date,$bankName,${tx.accountMask},$type,$amount,$desc,$balance\n")
            }
            writer.flush()
        }
    }
}