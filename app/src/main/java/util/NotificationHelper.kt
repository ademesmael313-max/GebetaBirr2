package com.gebetabirr.ethiopia.util

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.gebetabirr.ethiopia.GebetaBirrApp
import com.gebetabirr.ethiopia.MainActivity
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.TransactionType

object NotificationHelper {

    private var notificationId = 1000

    fun showBalanceUpdate(
        context: Context,
        bankCode: String,
        balance: Double?,
        txType: TransactionType?,
        txAmount: Double?
    ) {
        val bankInfo = BankRegistry.findByCode(bankCode) ?: return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val title = "${bankInfo.name} Update"
        val body = buildString {
            if (txType != null && txAmount != null) {
                val sign = if (txType == TransactionType.CREDIT) "+" else "-"
                append("$sign ETB ${CurrencyUtils.formatAmount(txAmount)}")
                if (balance != null) append(" • Bal: ETB ${CurrencyUtils.formatAmount(balance)}")
            } else if (balance != null) {
                append("Balance: ETB ${CurrencyUtils.formatAmount(balance)}")
            }
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, GebetaBirrApp.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(notificationId++, notification)
    }
}