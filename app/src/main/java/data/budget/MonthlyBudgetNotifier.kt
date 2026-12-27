package com.gebetabirr.ethiopia.data.budget

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.gebetabirr.ethiopia.GebetaBirrApp
import com.gebetabirr.ethiopia.MainActivity
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.domain.model.BudgetProgress
import com.gebetabirr.ethiopia.domain.model.BudgetThreshold
import com.gebetabirr.ethiopia.domain.model.BudgetUiState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Posts local threshold notifications only; the budget card remains the in-app fallback. */
@Singleton
class MonthlyBudgetNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: UserPreferences
) {
    suspend fun notifyThresholds(state: BudgetUiState) {
        if (!notificationsAllowed()) return

        state.progressItems
            .filter { it.limitEtb != null && it.threshold != BudgetThreshold.NORMAL }
            .forEach { progress -> postOnce(state, progress) }
    }

    private suspend fun postOnce(state: BudgetUiState, progress: BudgetProgress) {
        val providerKey = progress.providerCode ?: OVERALL_ALERT_KEY
        if (!preferences.claimMonthlyBudgetAlert(
                providerCode = providerKey,
                monthStartEpochMillis = state.monthStartEpochMillis,
                threshold = progress.threshold,
                calendarSystem = state.calendarSystem
            )
        ) return

        val body = context.getString(
            if (progress.threshold == BudgetThreshold.EXCEEDED) {
                R.string.budget_notification_exceeded_body
            } else {
                R.string.budget_notification_warning_body
            }
        )
        val notificationId = NOTIFICATION_ID_BASE +
            (providerKey.hashCode() and 0x3fffffff) + progress.threshold.ordinal
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, GebetaBirrApp.BUDGET_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.budget_notification_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission can be revoked between the permission check and posting.
        }
    }

    private fun notificationsAllowed(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return false
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(GebetaBirrApp.BUDGET_ALERT_CHANNEL_ID)?.importance ==
                NotificationManager.IMPORTANCE_NONE
            ) return false
        }
        return true
    }

    private companion object {
        const val OVERALL_ALERT_KEY = "OVERALL"
        const val NOTIFICATION_ID_BASE = 20_000
    }
}
