package com.gebetabirr.ethiopia.presentation.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.TimeZone

private const val TAG = "DailySpendingWidget"
private const val MIDNIGHT_ALARM_REQUEST_CODE = 7804

class DailySpendingWidgetSystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val plan = widgetSystemEventPlan(intent.action) ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                if (plan.rescheduleMidnight) {
                    DailySpendingMidnightScheduler(appContext).scheduleNextMidnight()
                }
                if (plan.refreshWidgets) {
                    DailySpendingWidgetUpdater.refreshAll(appContext)
                }
            } catch (error: Exception) {
                Log.w(TAG, "Could not process widget system event ${intent.action}", error)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

internal class DailySpendingMidnightScheduler(private val context: Context) {
    fun scheduleNextMidnight(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            TodaySpendingCalculator.nextMidnightMillis(nowMillis, timeZone),
            midnightPendingIntent()
        )
    }

    private fun midnightPendingIntent(): PendingIntent {
        val intent = Intent(context, DailySpendingWidgetSystemReceiver::class.java)
            .setAction(DailySpendingWidgetSystemActions.MIDNIGHT)
        return PendingIntent.getBroadcast(
            context,
            MIDNIGHT_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
