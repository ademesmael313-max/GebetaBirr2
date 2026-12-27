package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class EthiopianCalendarConverterTest {

    @Test
    fun `calendar preference defaults safely to Gregorian`() {
        assertEquals(CalendarSystem.GREGORIAN, CalendarSystem.fromPreference(null))
        assertEquals(CalendarSystem.GREGORIAN, CalendarSystem.fromPreference("unknown"))
        assertEquals(CalendarSystem.ETHIOPIAN, CalendarSystem.fromPreference("ethiopian"))
    }

    @Test
    fun `known Ethiopian New Year anchors convert both ways`() {
        assertEquals(
            EthiopianDate(year = 2019, month = 1, day = 1),
            EthiopianCalendarConverter.toEthiopian(GregorianDate(2026, 9, 11))
        )
        assertEquals(
            GregorianDate(2026, 9, 11),
            EthiopianCalendarConverter.toGregorian(EthiopianDate(2019, 1, 1))
        )

        assertEquals(
            EthiopianDate(year = 2016, month = 1, day = 1),
            EthiopianCalendarConverter.toEthiopian(GregorianDate(2023, 9, 12))
        )
        assertEquals(
            GregorianDate(2023, 9, 12),
            EthiopianCalendarConverter.toGregorian(EthiopianDate(2016, 1, 1))
        )

        assertEquals(
            EthiopianDate(year = 2015, month = 13, day = 6),
            EthiopianCalendarConverter.toEthiopian(GregorianDate(2023, 9, 11))
        )
        assertEquals(
            GregorianDate(2023, 9, 11),
            EthiopianCalendarConverter.toGregorian(EthiopianDate(2015, 13, 6))
        )
    }

    @Test
    fun `round trips Gregorian and Ethiopian dates across leap cycles`() {
        for (year in 1990..2040) {
            for (month in 1..12) {
                val lastDay = when (month) {
                    2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
                    4, 6, 9, 11 -> 30
                    else -> 31
                }
                for (day in 1..lastDay) {
                    val gregorian = GregorianDate(year, month, day)
                    assertEquals(
                        "Gregorian round trip for $gregorian",
                        gregorian,
                        EthiopianCalendarConverter.toGregorian(
                            EthiopianCalendarConverter.toEthiopian(gregorian)
                        )
                    )
                }
            }
        }

        for (year in 1990..2040) {
            for (month in 1..13) {
                for (day in 1..EthiopianCalendarConverter.daysInMonth(year, month)) {
                    val ethiopian = EthiopianDate(year, month, day)
                    assertEquals(
                        "Ethiopian round trip for $ethiopian",
                        ethiopian,
                        EthiopianCalendarConverter.toEthiopian(
                            EthiopianCalendarConverter.toGregorian(ethiopian)
                        )
                    )
                }
            }
        }
    }

    @Test
    fun `Pagume has five days except in years ending in three modulo four`() {
        assertEquals(5, EthiopianCalendarConverter.daysInMonth(2016, 13))
        assertEquals(6, EthiopianCalendarConverter.daysInMonth(2015, 13))
        assertTrue(EthiopianCalendarConverter.isLeapYear(2019))
        assertEquals("Pagume", EthiopianCalendarConverter.monthName(13, "en"))
        assertEquals("ጳጉሜ", EthiopianCalendarConverter.monthName(13, "am"))
        assertEquals("Meskerem", EthiopianCalendarConverter.monthName(1, "en-US"))
        assertEquals("መስከረም", EthiopianCalendarConverter.monthName(1, "am-ET"))
    }

    @Test
    fun `Ethiopian day and month boundaries respect local midnight`() {
        withTimeZone("GMT+03:00") {
            val justBefore = localTime(2026, 10, 10, 23, 59, 59)
            val atBoundary = localTime(2026, 10, 11, 0, 0, 0)

            assertEquals(EthiopianDate(2019, 1, 30), ethiopianAt(justBefore))
            assertEquals(EthiopianDate(2019, 2, 1), ethiopianAt(atBoundary))
            assertNotEquals(
                CalendarPeriodUtils.localDateKey(justBefore, CalendarSystem.ETHIOPIAN),
                CalendarPeriodUtils.localDateKey(atBoundary, CalendarSystem.ETHIOPIAN)
            )
            assertEquals(
                atBoundary,
                CalendarPeriodUtils.displayMonthPeriod(justBefore, CalendarSystem.ETHIOPIAN)
                    .endEpochMillis
            )
            assertEquals(
                CalendarPeriodUtils.displayMonthPeriod(atBoundary, CalendarSystem.ETHIOPIAN)
                    .startEpochMillis,
                atBoundary
            )
        }
    }

    @Test
    fun `Pagume displays separately but aliases Nehase for budget periods`() {
        withTimeZone("GMT+03:00") {
            val pagumeSixth = localDate(2023, 9, 11)
            val displayPeriod = CalendarPeriodUtils.displayMonthPeriod(
                pagumeSixth,
                CalendarSystem.ETHIOPIAN
            )
            val budgetPeriod = CalendarPeriodUtils.budgetMonthPeriod(
                pagumeSixth,
                CalendarSystem.ETHIOPIAN
            )

            assertEquals(localDate(2023, 9, 6), displayPeriod.startEpochMillis)
            assertEquals(localDate(2023, 9, 12), displayPeriod.endEpochMillis)
            assertEquals(localDate(2023, 8, 7), budgetPeriod.startEpochMillis)
            assertEquals(localDate(2023, 9, 12), budgetPeriod.endEpochMillis)
        }
    }

    @Test
    fun `calendar switching leaves instants unchanged and warnings share active period keys`() {
        withTimeZone("GMT+03:00") {
            val instant = localTime(2026, 10, 1, 0, 0, 1)
            val beforeSwitch = CalendarPeriodUtils.localDateKey(instant, CalendarSystem.GREGORIAN)
            val ethiopianKey = CalendarPeriodUtils.localDateKey(instant, CalendarSystem.ETHIOPIAN)
            val afterSwitchBack = CalendarPeriodUtils.localDateKey(instant, CalendarSystem.GREGORIAN)

            assertEquals("2026-10-01", beforeSwitch)
            assertEquals("2019-01-21", ethiopianKey)
            assertEquals(beforeSwitch, afterSwitchBack)
            assertEquals(localTime(2026, 10, 1, 0, 0, 1), instant)

            val lateSeptemberAliases = CalendarPeriodUtils.budgetMonthStartAliases(
                localDate(2026, 9, 30)
            )
            val earlyOctoberAliases = CalendarPeriodUtils.budgetMonthStartAliases(
                localDate(2026, 10, 1)
            )
            assertTrue(lateSeptemberAliases.intersect(earlyOctoberAliases).isNotEmpty())
            val previousGregorianMonthStart = CalendarPeriodUtils.budgetMonthPeriod(
                localDate(2026, 9, 30),
                CalendarSystem.GREGORIAN
            ).startEpochMillis
            assertTrue(earlyOctoberAliases.contains(previousGregorianMonthStart))
            assertTrue(
                CalendarPeriodUtils.budgetMonthStartAliases(instant).contains(
                    CalendarPeriodUtils.budgetMonthPeriod(instant, CalendarSystem.ETHIOPIAN)
                        .startEpochMillis
                )
            )
        }
    }

    private fun ethiopianAt(timestamp: Long) =
        EthiopianCalendarConverter.toEthiopian(CalendarPeriodUtils.localGregorianDate(timestamp))

    private fun localDate(year: Int, month: Int, day: Int): Long =
        CalendarPeriodUtils.localMidnightEpochMillis(GregorianDate(year, month, day))

    private fun localTime(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int
    ): Long = Calendar.getInstance().apply {
        clear()
        set(year, month - 1, day, hour, minute, second)
    }.timeInMillis

    private fun <T> withTimeZone(timeZoneId: String, block: () -> T): T {
        val original = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(timeZoneId))
        return try {
            block()
        } finally {
            TimeZone.setDefault(original)
        }
    }
}
