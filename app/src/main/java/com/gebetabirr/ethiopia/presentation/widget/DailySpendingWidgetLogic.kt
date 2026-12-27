package com.gebetabirr.ethiopia.presentation.widget

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.util.FinancialInsights
import com.gebetabirr.ethiopia.util.CurrencyUtils
import java.util.Calendar
import java.util.TimeZone

internal data class TodaySpendingSummary(
    val totalEtb: Double,
    val debitCount: Int
)

/** Local-civil-day debit totals; transfer classification is shared with the rest of the app. */
internal object TodaySpendingCalculator {
    fun calculate(
        transactions: List<BankTransaction>,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): TodaySpendingSummary {
        val start = startOfDayMillis(nowMillis, timeZone)
        val end = nextMidnightMillis(nowMillis, timeZone)
        val internalTransferIds = FinancialInsights.internalTransferIds(transactions)
        val todayDebits = transactions.filter { transaction ->
            transaction.type == TransactionType.DEBIT &&
                transaction.id !in internalTransferIds &&
                transaction.timestamp >= start && transaction.timestamp < end &&
                transaction.amount.isFinite() && transaction.amount > 0.0
        }
        return TodaySpendingSummary(
            totalEtb = todayDebits.sumOf { it.amount },
            debitCount = todayDebits.size
        )
    }

    fun nextMidnightMillis(
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, 1)
        }
        return calendar.timeInMillis
    }

    private fun startOfDayMillis(nowMillis: Long, timeZone: TimeZone): Long =
        Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}

internal object DailySpendingWidgetPrivacy {
    fun shouldShowAmount(amountOptIn: Boolean, appLockEnabled: Boolean): Boolean =
        amountOptIn && !appLockEnabled

    fun formatAmount(
        amountEtb: Double,
        amountOptIn: Boolean,
        appLockEnabled: Boolean
    ): String = CurrencyUtils.formatBalance(
        amount = amountEtb,
        hidden = !shouldShowAmount(amountOptIn, appLockEnabled)
    )
}

internal enum class DailySpendingWidgetLayoutMode {
    COMPACT,
    WIDE
}

internal fun dailySpendingWidgetLayoutMode(widthDp: Float): DailySpendingWidgetLayoutMode =
    if (widthDp >= WIDE_WIDGET_MIN_WIDTH_DP) {
        DailySpendingWidgetLayoutMode.WIDE
    } else {
        DailySpendingWidgetLayoutMode.COMPACT
    }

internal const val WIDE_WIDGET_MIN_WIDTH_DP = 200f

internal fun <T> widgetIdsToRefresh(ids: Iterable<T>): List<T> = ids.distinct()

internal fun shouldDeliverWidgetManualEntry(
    requestId: Long,
    lastHandledRequestId: Long,
    appLockEnabled: Boolean,
    isUnlocked: Boolean,
    onboardingComplete: Boolean
): Boolean = requestId > lastHandledRequestId &&
    onboardingComplete &&
    (!appLockEnabled || isUnlocked)

internal data class WidgetSystemEventPlan(
    val refreshWidgets: Boolean,
    val rescheduleMidnight: Boolean
)

internal object DailySpendingWidgetSystemActions {
    const val BOOT_COMPLETED = "android.intent.action.BOOT_COMPLETED"
    const val DATE_CHANGED = "android.intent.action.DATE_CHANGED"
    const val TIME_CHANGED = "android.intent.action.TIME_SET"
    const val TIMEZONE_CHANGED = "android.intent.action.TIMEZONE_CHANGED"
    const val PACKAGE_REPLACED = "android.intent.action.MY_PACKAGE_REPLACED"
    const val MIDNIGHT = "com.gebetabirr.ethiopia.action.DAILY_SPENDING_WIDGET_MIDNIGHT"
}

internal fun widgetSystemEventPlan(action: String?): WidgetSystemEventPlan? =
    when (action) {
        DailySpendingWidgetSystemActions.BOOT_COMPLETED,
        DailySpendingWidgetSystemActions.DATE_CHANGED,
        DailySpendingWidgetSystemActions.TIME_CHANGED,
        DailySpendingWidgetSystemActions.TIMEZONE_CHANGED,
        DailySpendingWidgetSystemActions.PACKAGE_REPLACED,
        DailySpendingWidgetSystemActions.MIDNIGHT -> WidgetSystemEventPlan(
            refreshWidgets = true,
            rescheduleMidnight = true
        )
        else -> null
    }
