package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.TradeJournalEntry
import com.gebetabirr.ethiopia.domain.model.TradeOutcome
import java.util.Calendar
import java.util.TimeZone

data class TradeDateWindow(val startInclusive: Long, val endExclusive: Long) {
    fun contains(timestamp: Long): Boolean = timestamp >= startInclusive && timestamp < endExclusive
}

data class TradeStreak(val outcome: TradeOutcome, val count: Int)

data class TradeJournalStats(
    val pnl: Double,
    val closedTrades: Int,
    val wins: Int,
    val losses: Int,
    val breakeven: Int,
    val winRatePercent: Double?,
    val averageWin: Double?,
    val averageLoss: Double?,
    val profitFactor: Double?,
    val currentStreak: TradeStreak?
)

/** Pure date/summary calculations shared by the journal UI and unit tests. */
object TradeJournalAnalytics {
    fun weekWindow(referenceTimeMs: Long, timeZone: TimeZone = TimeZone.getDefault()): TradeDateWindow {
        val start = Calendar.getInstance(timeZone).apply {
            timeInMillis = referenceTimeMs
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val end = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 7) }
        return TradeDateWindow(start.timeInMillis, end.timeInMillis)
    }

    fun monthWindow(referenceTimeMs: Long, timeZone: TimeZone = TimeZone.getDefault()): TradeDateWindow {
        val start = Calendar.getInstance(timeZone).apply {
            timeInMillis = referenceTimeMs
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        return TradeDateWindow(start.timeInMillis, end.timeInMillis)
    }

    fun allTimeWindow(): TradeDateWindow = TradeDateWindow(Long.MIN_VALUE, Long.MAX_VALUE)

    fun calculate(
        entries: List<TradeJournalEntry>,
        window: TradeDateWindow = allTimeWindow()
    ): TradeJournalStats {
        val periodEntries = entries.filter { window.contains(it.tradeTimeEpochMs) }
        val closed = periodEntries.filter { it.outcome != TradeOutcome.OPEN }
        val wins = closed.filter { it.outcome == TradeOutcome.WIN }
        val losses = closed.filter { it.outcome == TradeOutcome.LOSS }
        val breakeven = closed.count { it.outcome == TradeOutcome.BREAKEVEN }
        val decisiveTrades = wins.size + losses.size
        val winAmounts = wins.mapNotNull { it.pnl?.takeIf { amount -> amount > 0.0 } }
        val lossAmounts = losses.mapNotNull { it.pnl?.takeIf { amount -> amount < 0.0 } }
        val grossWins = winAmounts.sum()
        val grossLosses = lossAmounts.sumOf { kotlin.math.abs(it) }
        val streakTrades = closed.sortedBy { it.tradeTimeEpochMs }
            .filter { it.outcome == TradeOutcome.WIN || it.outcome == TradeOutcome.LOSS }
        val streak = streakTrades.lastOrNull()?.let { latest ->
            val count = streakTrades.asReversed().takeWhile { it.outcome == latest.outcome }.size
            TradeStreak(latest.outcome, count)
        }

        return TradeJournalStats(
            pnl = closed.sumOf { it.pnl ?: 0.0 },
            closedTrades = closed.size,
            wins = wins.size,
            losses = losses.size,
            breakeven = breakeven,
            winRatePercent = if (decisiveTrades == 0) null else wins.size * 100.0 / decisiveTrades,
            averageWin = winAmounts.takeIf { it.isNotEmpty() }?.average(),
            averageLoss = lossAmounts.takeIf { it.isNotEmpty() }?.map { kotlin.math.abs(it) }?.average(),
            profitFactor = when {
                grossLosses > 0.0 -> grossWins / grossLosses
                grossWins > 0.0 -> Double.POSITIVE_INFINITY
                else -> null
            },
            currentStreak = streak
        )
    }
}
