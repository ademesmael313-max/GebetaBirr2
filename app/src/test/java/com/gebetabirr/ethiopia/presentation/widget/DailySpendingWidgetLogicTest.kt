package com.gebetabirr.ethiopia.presentation.widget

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class DailySpendingWidgetLogicTest {
    private val utc = TimeZone.getTimeZone("UTC")

    @Test
    fun todayTotalCountsOnlyLocalDayDebitsAndExcludesInternalTransfers() {
        val start = utcMillis(2026, Calendar.JUNE, 14, 0, 0)
        val transactions = listOf(
            transaction(id = 1, type = TransactionType.DEBIT, amount = 12.50, timestamp = start),
            transaction(id = 2, type = TransactionType.CREDIT, amount = 90.0, timestamp = start + 1_000),
            transaction(
                id = 3,
                type = TransactionType.DEBIT,
                amount = 40.0,
                timestamp = start + 2_000,
                bankCode = "CBE",
                accountMask = "****1111",
                counterpartyMask = "****2222"
            ),
            transaction(
                id = 4,
                type = TransactionType.CREDIT,
                amount = 40.0,
                timestamp = start + 3_000,
                bankCode = "Awash",
                accountMask = "****2222",
                counterpartyMask = "****1111"
            ),
            transaction(id = 5, type = TransactionType.DEBIT, amount = 7.25, timestamp = start - 1),
            transaction(id = 6, type = TransactionType.DEBIT, amount = 3.0, timestamp = start + 86_400_000)
        )

        val summary = TodaySpendingCalculator.calculate(
            transactions = transactions,
            nowMillis = start + 12_000,
            timeZone = utc
        )

        assertEquals(12.50, summary.totalEtb, 0.0001)
        assertEquals(1, summary.debitCount)
    }

    @Test
    fun noTransactionsReturnsZeroAndNoDebitCount() {
        val summary = TodaySpendingCalculator.calculate(
            transactions = emptyList(),
            nowMillis = utcMillis(2026, Calendar.JUNE, 14, 12, 0),
            timeZone = utc
        )

        assertEquals(0.0, summary.totalEtb, 0.0)
        assertEquals(0, summary.debitCount)
    }

    @Test
    fun midnightIsExclusiveAtNextDayAndBoundaryUsesLocalTimeZone() {
        val now = utcMillis(2026, Calendar.JUNE, 14, 23, 59)
        val midnight = utcMillis(2026, Calendar.JUNE, 15, 0, 0)
        val summaryBeforeMidnight = TodaySpendingCalculator.calculate(
            transactions = listOf(
                transaction(id = 1, type = TransactionType.DEBIT, amount = 5.0, timestamp = midnight - 1),
                transaction(id = 2, type = TransactionType.DEBIT, amount = 9.0, timestamp = midnight)
            ),
            nowMillis = now,
            timeZone = utc
        )

        assertEquals(5.0, summaryBeforeMidnight.totalEtb, 0.0)
        assertEquals(midnight, TodaySpendingCalculator.nextMidnightMillis(now, utc))

        val addis = TimeZone.getTimeZone("Africa/Addis_Ababa")
        val addisNow = utcMillis(2026, Calendar.JUNE, 14, 21, 5)
        val addisMidnight = utcMillis(2026, Calendar.JUNE, 14, 21, 0)
        assertEquals(addisMidnight + 86_400_000, TodaySpendingCalculator.nextMidnightMillis(addisNow, addis))
    }

    @Test
    fun amountIsHiddenByDefaultAndWheneverAppLockIsEnabled() {
        assertFalse(DailySpendingWidgetPrivacy.shouldShowAmount(amountOptIn = false, appLockEnabled = false))
        assertFalse(DailySpendingWidgetPrivacy.shouldShowAmount(amountOptIn = true, appLockEnabled = true))
        assertTrue(DailySpendingWidgetPrivacy.shouldShowAmount(amountOptIn = true, appLockEnabled = false))
        assertEquals("••••••", DailySpendingWidgetPrivacy.formatAmount(1234.5, false, false))
        assertEquals("••••••", DailySpendingWidgetPrivacy.formatAmount(1234.5, true, true))
        assertEquals("ETB 1,234.50", DailySpendingWidgetPrivacy.formatAmount(1234.5, true, false))
    }

    @Test
    fun appLockMustBeSatisfiedBeforeWidgetRequestIsDelivered() {
        assertFalse(
            shouldDeliverWidgetManualEntry(
                requestId = 2,
                lastHandledRequestId = 1,
                appLockEnabled = true,
                isUnlocked = false,
                onboardingComplete = true
            )
        )
        assertTrue(
            shouldDeliverWidgetManualEntry(
                requestId = 2,
                lastHandledRequestId = 1,
                appLockEnabled = true,
                isUnlocked = true,
                onboardingComplete = true
            )
        )
        assertFalse(
            shouldDeliverWidgetManualEntry(
                requestId = 2,
                lastHandledRequestId = 1,
                appLockEnabled = false,
                isUnlocked = false,
                onboardingComplete = false
            )
        )
        assertFalse(
            shouldDeliverWidgetManualEntry(
                requestId = 1,
                lastHandledRequestId = 1,
                appLockEnabled = false,
                isUnlocked = true,
                onboardingComplete = true
            )
        )
    }

    @Test
    fun widgetLayoutModeChangesAtWideBreakpoint() {
        assertEquals(DailySpendingWidgetLayoutMode.COMPACT, dailySpendingWidgetLayoutMode(150f))
        assertEquals(DailySpendingWidgetLayoutMode.WIDE, dailySpendingWidgetLayoutMode(250f))
    }

    @Test
    fun refreshUpdatesEveryDistinctWidgetCopy() = runBlocking {
        val updated = mutableListOf<Int>()

        updateEveryWidgetCopy(listOf(7, 8, 7, 9)) { updated += it }

        assertEquals(listOf(7, 8, 9), updated)
    }

    @Test
    fun dateTimeTimeZoneRestartAndMidnightEventsRefreshAndRearmAlarm() {
        val relevantActions = listOf(
            DailySpendingWidgetSystemActions.BOOT_COMPLETED,
            DailySpendingWidgetSystemActions.DATE_CHANGED,
            DailySpendingWidgetSystemActions.TIME_CHANGED,
            DailySpendingWidgetSystemActions.TIMEZONE_CHANGED,
            DailySpendingWidgetSystemActions.PACKAGE_REPLACED,
            DailySpendingWidgetSystemActions.MIDNIGHT
        )

        relevantActions.forEach { action ->
            val plan = widgetSystemEventPlan(action)
            assertTrue("$action should refresh widget instances", plan?.refreshWidgets == true)
            assertTrue("$action should schedule the next local midnight", plan?.rescheduleMidnight == true)
        }
        assertEquals(null, widgetSystemEventPlan("com.example.UNRELATED"))
    }

    private fun transaction(
        id: Long,
        type: TransactionType,
        amount: Double,
        timestamp: Long,
        bankCode: String = "CBE",
        accountMask: String = "****1111",
        counterpartyMask: String? = null
    ) = BankTransaction(
        id = id,
        bankCode = bankCode,
        accountMask = accountMask,
        type = type,
        amount = amount,
        description = "test",
        timestamp = timestamp,
        smsBody = "local test data",
        counterpartyMask = counterpartyMask
    )

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(utc).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
