package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.MonthlyMoneySummaryComparisonUnavailableReason
import com.gebetabirr.ethiopia.domain.model.TransactionCategoryIds
import com.gebetabirr.ethiopia.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MonthlyMoneySummaryCalculatorTest {

    @Test
    fun `empty month returns no amount cards and explains no activity`() = withTimeZone {
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = emptyList(),
            now = localTime(2026, Calendar.MARCH, 12, 10)
        )

        assertFalse(result.hasAnyActivity)
        assertNull(result.totalSpentEtb)
        assertNull(result.totalReceivedEtb)
        assertTrue(result.topCategories.isEmpty())
        assertNull(result.largestExpense)
        assertNull(result.spendingChange)
        assertEquals(
            MonthlyMoneySummaryComparisonUnavailableReason.NO_ACTIVITY_IN_SELECTED_PERIOD,
            result.comparisonUnavailableReason
        )
    }

    @Test
    fun `first recorded month hides comparison instead of implying a baseline`() = withTimeZone {
        val now = localTime(2026, Calendar.MARCH, 12, 10)
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = listOf(
                transaction(1, TransactionType.DEBIT, 240.0, localTime(2026, Calendar.MARCH, 2, 9)),
                transaction(2, TransactionType.CREDIT, 1_500.0, localTime(2026, Calendar.MARCH, 5, 9))
            ),
            now = now
        )

        assertEquals(240.0, result.totalSpentEtb!!, 0.001)
        assertEquals(1_500.0, result.totalReceivedEtb!!, 0.001)
        assertEquals(1, result.topCategories.size)
        assertEquals(240.0, result.largestExpense!!.amountEtb, 0.001)
        assertNull(result.spendingChange)
        assertEquals(
            MonthlyMoneySummaryComparisonUnavailableReason.FIRST_RECORDED_MONTH,
            result.comparisonUnavailableReason
        )
    }

    @Test
    fun `income-only selected month omits an unsupported spending comparison`() = withTimeZone {
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = listOf(
                transaction(1, TransactionType.DEBIT, 90.0, localTime(2026, Calendar.FEBRUARY, 5, 9)),
                transaction(2, TransactionType.CREDIT, 400.0, localTime(2026, Calendar.MARCH, 5, 9))
            ),
            now = localTime(2026, Calendar.MARCH, 12, 10)
        )

        assertNull(result.totalSpentEtb)
        assertEquals(400.0, result.totalReceivedEtb!!, 0.001)
        assertNull(result.spendingChange)
        assertNull(result.largestExpense)
        assertTrue(result.topCategories.isEmpty())
    }

    @Test
    fun `zero previous spending has no percentage and keeps finite absolute change`() = withTimeZone {
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = listOf(
                transaction(1, TransactionType.CREDIT, 2_000.0, localTime(2026, Calendar.FEBRUARY, 3, 9)),
                transaction(2, TransactionType.DEBIT, 150.0, localTime(2026, Calendar.MARCH, 4, 9))
            ),
            now = localTime(2026, Calendar.MARCH, 12, 10)
        )
        val change = result.spendingChange!!

        assertEquals(0.0, change.previousSpentEtb, 0.001)
        assertEquals(150.0, change.currentSpentEtb, 0.001)
        assertEquals(150.0, change.differenceEtb, 0.001)
        assertNull(change.percentageChange)
        assertTrue(change.previousPeriodHadActivity)
        assertTrue(change.differenceEtb.isFinite())
    }

    @Test
    fun `custom category names are carried into summary results`() = withTimeZone {
        val tag = CustomTransactionTag(id = "custom:coffee", name = "Coffee")
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = listOf(
                transaction(
                    id = 1,
                    type = TransactionType.DEBIT,
                    amount = 24.0,
                    timestamp = localTime(2026, Calendar.MARCH, 6, 9),
                    categoryId = tag.id
                )
            ),
            customTags = listOf(tag),
            now = localTime(2026, Calendar.MARCH, 12, 10)
        )

        assertEquals("Coffee", result.topCategories.single().customName)
        assertEquals("Coffee", result.largestExpense!!.customCategoryName)
    }

    @Test
    fun `internal transfers are excluded from debit and credit totals`() = withTimeZone {
        val now = localTime(2026, Calendar.MARCH, 12, 10)
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = listOf(
                transaction(
                    id = 1,
                    type = TransactionType.DEBIT,
                    amount = 500.0,
                    timestamp = localTime(2026, Calendar.MARCH, 2, 9),
                    bankCode = "CBE",
                    accountMask = "****1111",
                    counterpartyMask = "****2222",
                    linkedGroupId = "linked-pair"
                ),
                transaction(
                    id = 2,
                    type = TransactionType.CREDIT,
                    amount = 500.0,
                    timestamp = localTime(2026, Calendar.MARCH, 2, 9, 1),
                    bankCode = "BOA",
                    accountMask = "****2222",
                    counterpartyMask = "****1111",
                    linkedGroupId = "linked-pair"
                ),
                transaction(
                    id = 3,
                    type = TransactionType.DEBIT,
                    amount = 120.0,
                    timestamp = localTime(2026, Calendar.MARCH, 3, 9),
                    accountMask = "****3333",
                    counterpartyMask = "****4444"
                ),
                transaction(
                    id = 4,
                    type = TransactionType.CREDIT,
                    amount = 120.0,
                    timestamp = localTime(2026, Calendar.MARCH, 3, 9, 1),
                    bankCode = "TELEBIRR",
                    accountMask = "****4444",
                    counterpartyMask = "****3333"
                ),
                transaction(5, TransactionType.DEBIT, 35.0, localTime(2026, Calendar.MARCH, 6, 9)),
                transaction(6, TransactionType.CREDIT, 80.0, localTime(2026, Calendar.MARCH, 7, 9))
            ),
            now = now
        )

        assertEquals(35.0, result.totalSpentEtb!!, 0.001)
        assertEquals(80.0, result.totalReceivedEtb!!, 0.001)
        assertEquals(1, result.expenseTransactionCount)
        assertEquals(1, result.incomeTransactionCount)
        assertEquals(35.0, result.topCategories.single().totalEtb, 0.001)
    }

    @Test
    fun `current month compares through the same local day and time last month`() = withTimeZone {
        val now = localTime(2026, Calendar.MARCH, 12, 13, 45, 0, 0)
        val matchingLastMonthCutoff = localTime(2026, Calendar.FEBRUARY, 12, 13, 45, 0, 1)
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = listOf(
                transaction(1, TransactionType.DEBIT, 30.0, now),
                transaction(
                    2,
                    TransactionType.DEBIT,
                    20.0,
                    localTime(2026, Calendar.FEBRUARY, 12, 13, 45, 0, 0)
                ),
                transaction(
                    3,
                    TransactionType.DEBIT,
                    900.0,
                    localTime(2026, Calendar.MARCH, 12, 13, 45, 0, 1)
                ),
                transaction(
                    4,
                    TransactionType.DEBIT,
                    800.0,
                    matchingLastMonthCutoff
                )
            ),
            now = now
        )

        assertEquals(now + 1L, result.rangeEndExclusiveEpochMillis)
        assertEquals(matchingLastMonthCutoff, result.comparisonRangeEndExclusiveEpochMillis)
        assertEquals(30.0, result.totalSpentEtb!!, 0.001)
        assertEquals(20.0, result.spendingChange!!.previousSpentEtb, 0.001)
        assertEquals(50.0, result.spendingChange!!.percentageChange!!, 0.001)
    }

    @Test
    fun `partial month cutoff clamps to a shorter previous month`() = withTimeZone {
        val now = localTime(2025, Calendar.MARCH, 31, 10, 15, 0, 0)
        val expectedEnd = localTime(2025, Calendar.FEBRUARY, 28, 10, 15, 0, 1)
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = listOf(
                transaction(1, TransactionType.DEBIT, 10.0, now),
                transaction(2, TransactionType.DEBIT, 100.0, now + 1L),
                transaction(3, TransactionType.DEBIT, 5.0, expectedEnd - 1L),
                transaction(4, TransactionType.DEBIT, 50.0, expectedEnd)
            ),
            now = now
        )

        assertEquals(expectedEnd, result.comparisonRangeEndExclusiveEpochMillis)
        assertEquals(10.0, result.totalSpentEtb!!, 0.001)
        assertEquals(5.0, result.spendingChange!!.previousSpentEtb, 0.001)
    }

    @Test
    fun `earlier month selection uses complete display month boundaries`() = withTimeZone {
        val now = localTime(2026, Calendar.MARCH, 12, 10)
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = listOf(
                transaction(1, TransactionType.DEBIT, 75.0, localTime(2026, Calendar.FEBRUARY, 10, 10)),
                transaction(2, TransactionType.DEBIT, 500.0, localTime(2026, Calendar.MARCH, 10, 10))
            ),
            now = now,
            monthOffset = 1
        )

        assertFalse(result.isCurrentMonth)
        assertEquals(1, result.selectedMonthOffset)
        assertEquals(localTime(2026, Calendar.FEBRUARY, 1, 0), result.monthStartEpochMillis)
        assertEquals(localTime(2026, Calendar.MARCH, 1, 0), result.monthEndEpochMillis)
        assertEquals(75.0, result.totalSpentEtb!!, 0.001)
    }

    @Test
    fun `Ethiopian month selection keeps Pagume separate from Nehase`() = withTimeZone {
        val now = localTime(2023, Calendar.SEPTEMBER, 11, 12)
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = listOf(
                transaction(1, TransactionType.DEBIT, 400.0, localTime(2023, Calendar.AUGUST, 9, 12)),
                transaction(
                    2,
                    TransactionType.DEBIT,
                    60.0,
                    localTime(2023, Calendar.SEPTEMBER, 11, 12),
                    categoryId = TransactionCategoryIds.TRANSPORT
                )
            ),
            now = now,
            calendarSystem = CalendarSystem.ETHIOPIAN
        )

        val expectedPeriod = CalendarPeriodUtils.displayMonthPeriod(now, CalendarSystem.ETHIOPIAN)
        assertEquals(expectedPeriod.startEpochMillis, result.monthStartEpochMillis)
        assertEquals(60.0, result.totalSpentEtb!!, 0.001)
        assertEquals(TransactionCategoryIds.TRANSPORT, result.topCategories.single().categoryId)
    }

    @Test
    fun `Ethiopian current month comparison uses the matching Ethiopian day and time`() = withTimeZone {
        val now = localTime(2023, Calendar.SEPTEMBER, 11, 12, 45)
        val matchingPreviousMonthCutoff = localTime(2023, Calendar.AUGUST, 12, 12, 45, 0, 1)
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = listOf(
                transaction(1, TransactionType.DEBIT, 30.0, now),
                transaction(
                    2,
                    TransactionType.DEBIT,
                    20.0,
                    localTime(2023, Calendar.AUGUST, 12, 12, 45)
                ),
                transaction(3, TransactionType.DEBIT, 800.0, matchingPreviousMonthCutoff)
            ),
            now = now,
            calendarSystem = CalendarSystem.ETHIOPIAN
        )

        assertEquals(matchingPreviousMonthCutoff, result.comparisonRangeEndExclusiveEpochMillis)
        assertEquals(20.0, result.spendingChange!!.previousSpentEtb, 0.001)
        assertEquals(50.0, result.spendingChange!!.percentageChange!!, 0.001)
    }

    @Test
    fun `amount overflow omits change instead of producing an infinite percentage`() = withTimeZone {
        val result = MonthlyMoneySummaryCalculator.calculate(
            transactions = listOf(
                transaction(1, TransactionType.CREDIT, 1.0, localTime(2026, Calendar.FEBRUARY, 2, 9)),
                transaction(2, TransactionType.DEBIT, Double.MAX_VALUE, localTime(2026, Calendar.MARCH, 2, 9)),
                transaction(3, TransactionType.DEBIT, Double.MAX_VALUE, localTime(2026, Calendar.MARCH, 3, 9))
            ),
            now = localTime(2026, Calendar.MARCH, 12, 10)
        )

        assertNull(result.totalSpentEtb)
        assertNull(result.spendingChange)
        assertEquals(
            MonthlyMoneySummaryComparisonUnavailableReason.AMOUNT_OUT_OF_RANGE,
            result.comparisonUnavailableReason
        )
    }

    private fun transaction(
        id: Long,
        type: TransactionType,
        amount: Double,
        timestamp: Long,
        bankCode: String = if (type == TransactionType.DEBIT) "CBE" else "BOA",
        accountMask: String = "****1111",
        counterpartyMask: String? = null,
        linkedGroupId: String? = null,
        categoryId: String? = TransactionCategoryIds.FOOD
    ): BankTransaction = BankTransaction(
        id = id,
        bankCode = bankCode,
        accountMask = accountMask,
        type = type,
        amount = amount,
        description = "Locally recorded entry",
        timestamp = timestamp,
        smsBody = "Local test row",
        counterpartyMask = counterpartyMask,
        linkedTransferGroupId = linkedGroupId,
        categoryId = categoryId
    )

    private fun localTime(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int = 0,
        second: Int = 0,
        millisecond: Int = 0
    ): Long = Calendar.getInstance().apply {
        clear()
        set(year, month, day, hour, minute, second)
        set(Calendar.MILLISECOND, millisecond)
    }.timeInMillis

    private fun <T> withTimeZone(block: () -> T): T {
        val original = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("GMT+03:00"))
        return try {
            block()
        } finally {
            TimeZone.setDefault(original)
        }
    }
}
