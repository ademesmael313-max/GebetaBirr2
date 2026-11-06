package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.TradeJournalEntry
import com.gebetabirr.ethiopia.domain.model.TradeOutcome
import com.gebetabirr.ethiopia.domain.model.TradeSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class TradeJournalAnalyticsTest {
    @Test
    fun winRateExcludesBreakevenAndOpenTrades() {
        val entries = listOf(
            trade("w1", TradeOutcome.WIN, 12.0, at(2025, Calendar.MAY, 7)),
            trade("l1", TradeOutcome.LOSS, -4.0, at(2025, Calendar.MAY, 7)),
            trade("be", TradeOutcome.BREAKEVEN, 0.0, at(2025, Calendar.MAY, 7)),
            trade("open", TradeOutcome.OPEN, null, at(2025, Calendar.MAY, 7))
        )

        val stats = TradeJournalAnalytics.calculate(entries)

        assertEquals(8.0, stats.pnl, 0.0001)
        assertEquals(3, stats.closedTrades)
        assertEquals(50.0, stats.winRatePercent!!, 0.0001)
        assertEquals(1, stats.wins)
        assertEquals(1, stats.losses)
        assertEquals(1, stats.breakeven)
        assertEquals(3.0, stats.profitFactor!!, 0.0001)
    }

    @Test
    fun periodWindowUsesLocalMondayAndCalendarMonthBoundaries() {
        val utc = TimeZone.getTimeZone("UTC")
        val reference = at(2025, Calendar.MAY, 7)

        val week = TradeJournalAnalytics.weekWindow(reference, utc)
        val month = TradeJournalAnalytics.monthWindow(reference, utc)

        assertEquals(at(2025, Calendar.MAY, 5), week.startInclusive)
        assertEquals(at(2025, Calendar.MAY, 12), week.endExclusive)
        assertEquals(at(2025, Calendar.MAY, 1), month.startInclusive)
        assertEquals(at(2025, Calendar.JUNE, 1), month.endExclusive)
    }

    @Test
    fun noDecisiveTradesHasNoWinRateAndStreakSkipsBreakeven() {
        val entries = listOf(
            trade("w1", TradeOutcome.WIN, 2.0, at(2025, Calendar.MAY, 5)),
            trade("be", TradeOutcome.BREAKEVEN, 0.0, at(2025, Calendar.MAY, 6)),
            trade("w2", TradeOutcome.WIN, 3.0, at(2025, Calendar.MAY, 7))
        )

        val stats = TradeJournalAnalytics.calculate(entries)

        assertNull(TradeJournalAnalytics.calculate(listOf(trade("open", TradeOutcome.OPEN, null, 1L))).winRatePercent)
        assertEquals(2, stats.currentStreak?.count)
        assertEquals(TradeOutcome.WIN, stats.currentStreak?.outcome)
    }

    private fun trade(id: String, outcome: TradeOutcome, pnl: Double?, time: Long) = TradeJournalEntry(
        id = id,
        symbol = "EURUSD",
        side = TradeSide.LONG,
        tradeTimeEpochMs = time,
        pnl = pnl,
        outcome = outcome
    )

    private fun at(year: Int, month: Int, day: Int): Long = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(year, month, day, 12, 0, 0)
    }.timeInMillis
}
