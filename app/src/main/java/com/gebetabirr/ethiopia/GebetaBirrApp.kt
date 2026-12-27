package com.gebetabirr.ethiopia

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.gebetabirr.ethiopia.presentation.widget.DailySpendingMidnightScheduler
import com.gebetabirr.ethiopia.presentation.widget.DailySpendingWidgetDependencies
import com.gebetabirr.ethiopia.presentation.widget.DailySpendingWidgetUpdater
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

@HiltAndroidApp
class GebetaBirrApp : Application() {
    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        val widgetDependencies = EntryPointAccessors.fromApplication(
            this,
            DailySpendingWidgetDependencies::class.java
        )
        DailySpendingMidnightScheduler(this).scheduleNextMidnight()
        widgetScope.launch {
            widgetDependencies.transactionDao()
                .observeTransactionChangeCount()
                .conflate()
                .collect {
                    DailySpendingWidgetUpdater.refreshAll(this@GebetaBirrApp)
                }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Balance Updates",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notifications for new bank balance updates"
            }
            val budgetChannel = NotificationChannel(
                BUDGET_ALERT_CHANNEL_ID,
                getString(R.string.budget_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.budget_notification_channel_description)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
            manager.createNotificationChannel(budgetChannel)
        }
    }

    companion object {
        const val CHANNEL_ID = "gebeta_birr_balance_updates"
        const val BUDGET_ALERT_CHANNEL_ID = "gebeta_birr_monthly_budget_alerts"
    }
}