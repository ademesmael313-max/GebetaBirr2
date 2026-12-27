package com.gebetabirr.ethiopia.util

import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.presentation.calendar.calendarLocaleForLanguage
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class DateUtilsTest {

    @Test
    fun `Ethiopian month labels follow the persisted app language`() {
        withTimeZone("GMT+03:00") {
            val meskeremFirstDay = localTime(2026, Calendar.SEPTEMBER, 11)
            val english = calendarLocaleForLanguage("en")
            val amharic = calendarLocaleForLanguage("am-ET")

            assertEquals(Locale.ENGLISH, english)
            assertEquals(Locale.forLanguageTag("am"), amharic)
            assertEquals(
                "Meskerem 2019",
                DateUtils.getMonthYearLabel(meskeremFirstDay, CalendarSystem.ETHIOPIAN, english)
            )
            assertEquals(
                "መስከረም 2019",
                DateUtils.getMonthYearLabel(meskeremFirstDay, CalendarSystem.ETHIOPIAN, amharic)
            )
            assertEquals(
                "Meskerem",
                DateUtils.getMonthLabel(meskeremFirstDay, CalendarSystem.ETHIOPIAN, english)
            )
            assertEquals(
                "መስከረም",
                DateUtils.getMonthLabel(meskeremFirstDay, CalendarSystem.ETHIOPIAN, amharic)
            )
        }
    }

    @Test
    fun `Gregorian month formatting remains locale-aware`() {
        withTimeZone("GMT+03:00") {
            val date = localTime(2026, Calendar.SEPTEMBER, 11)

            assertEquals(
                "Sep 2026",
                DateUtils.getMonthYearLabel(date, CalendarSystem.GREGORIAN, Locale.ENGLISH)
            )
        }
    }

    private fun localTime(year: Int, month: Int, day: Int): Long = Calendar.getInstance().apply {
        clear()
        set(year, month, day, 0, 0, 0)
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
