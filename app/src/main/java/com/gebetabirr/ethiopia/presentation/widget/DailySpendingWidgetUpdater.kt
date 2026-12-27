package com.gebetabirr.ethiopia.presentation.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object DailySpendingWidgetUpdater {
    private const val TAG = "DailySpendingWidget"
    private val refreshMutex = Mutex()

    suspend fun refreshAll(context: Context) = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val appContext = context.applicationContext
                val ids = GlanceAppWidgetManager(appContext)
                    .getGlanceIds(DailySpendingWidget::class.java)
                if (ids.isEmpty()) return@withContext
                val state = loadDailySpendingWidgetContentState(appContext)
                val widget = DailySpendingWidget()
                updateEveryWidgetCopy(ids) { glanceId ->
                    updateAppWidgetState(appContext, glanceId) { preferences ->
                        preferences.writeWidgetContentState(state)
                    }
                    widget.update(appContext, glanceId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "Could not refresh the daily spending widget", error)
            }
        }
    }
}

internal suspend fun <T> updateEveryWidgetCopy(
    ids: Iterable<T>,
    update: suspend (T) -> Unit
) {
    widgetIdsToRefresh(ids).forEach { id -> update(id) }
}
