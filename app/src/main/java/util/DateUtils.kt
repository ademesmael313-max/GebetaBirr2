package com.gebetabirr.ethiopia.util

import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.util.CalendarPeriodUtils
import com.gebetabirr.ethiopia.domain.util.EthiopianCalendarConverter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateUtils {

    fun relativeTime(
        timestamp: Long,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ): String {
        val now = System.currentTimeMillis()
        val diff = now - timestamp
        return when {
            diff < 60_000 -> "Just now"
            diff < 3_600_000 -> "${diff / 60_000}m ago"
            diff < 86_400_000 -> "${diff / 3_600_000}h ago"
            diff < 604_800_000 -> "${diff / 86_400_000}d ago"
            else -> formatDate(timestamp, calendarSystem, locale)
        }
    }

    /** User-facing date. Ethiopian dates use the localized Ethiopian month name and EC year. */
    fun formatDate(
        timestamp: Long,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ): String = when (calendarSystem) {
        CalendarSystem.GREGORIAN ->
            SimpleDateFormat("MMM dd, yyyy", locale).format(Date(timestamp))
        CalendarSystem.ETHIOPIAN -> {
            val date = EthiopianCalendarConverter.toEthiopian(
                CalendarPeriodUtils.localGregorianDate(timestamp)
            )
            "${date.monthName(locale.language)} ${date.day.toString().padStart(2, '0')}, ${date.year}"
        }
    }

    /** Compact date/time used in transaction lists, receipts and CSV rows. */
    fun formatDateTime(
        timestamp: Long,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ): String = when (calendarSystem) {
        CalendarSystem.GREGORIAN ->
            SimpleDateFormat("MMM dd, HH:mm", locale).format(Date(timestamp))
        CalendarSystem.ETHIOPIAN -> {
            val date = EthiopianCalendarConverter.toEthiopian(
                CalendarPeriodUtils.localGregorianDate(timestamp)
            )
            val time = SimpleDateFormat("HH:mm", locale).format(Date(timestamp))
            "${date.monthName(locale.language)} ${date.day.toString().padStart(2, '0')}, $time"
        }
    }

    fun formatLongDate(
        timestamp: Long,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ): String = when (calendarSystem) {
        CalendarSystem.GREGORIAN ->
            SimpleDateFormat("dd MMM yyyy", locale).format(Date(timestamp))
        CalendarSystem.ETHIOPIAN -> {
            val date = EthiopianCalendarConverter.toEthiopian(
                CalendarPeriodUtils.localGregorianDate(timestamp)
            )
            "${date.day.toString().padStart(2, '0')} ${date.monthName(locale.language)} ${date.year}"
        }
    }

    fun formatLongDateTime(
        timestamp: Long,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ): String = when (calendarSystem) {
        CalendarSystem.GREGORIAN ->
            SimpleDateFormat("dd MMM yyyy, HH:mm", locale).format(Date(timestamp))
        CalendarSystem.ETHIOPIAN -> {
            val date = EthiopianCalendarConverter.toEthiopian(
                CalendarPeriodUtils.localGregorianDate(timestamp)
            )
            val time = SimpleDateFormat("HH:mm", locale).format(Date(timestamp))
            "${date.day.toString().padStart(2, '0')} ${date.monthName(locale.language)} ${date.year}, $time"
        }
    }

    fun formatShortDate(
        timestamp: Long,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ): String = when (calendarSystem) {
        CalendarSystem.GREGORIAN ->
            SimpleDateFormat("dd MMM yy", locale).format(Date(timestamp))
        CalendarSystem.ETHIOPIAN -> {
            val date = EthiopianCalendarConverter.toEthiopian(
                CalendarPeriodUtils.localGregorianDate(timestamp)
            )
            "${date.day.toString().padStart(2, '0')} ${date.monthName(locale.language)} ${
                date.year.toString().takeLast(2).padStart(2, '0')
            }"
        }
    }

    /** Year-first timestamp text for spreadsheet cells; still a civil date, not a stored timestamp. */
    fun formatYearFirstDateTime(
        timestamp: Long,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ): String = when (calendarSystem) {
        CalendarSystem.GREGORIAN ->
            SimpleDateFormat("yyyy-MM-dd HH:mm", locale).format(Date(timestamp))
        CalendarSystem.ETHIOPIAN -> {
            val date = EthiopianCalendarConverter.toEthiopian(
                CalendarPeriodUtils.localGregorianDate(timestamp)
            )
            val time = SimpleDateFormat("HH:mm", locale).format(Date(timestamp))
            "${date.year}-${date.monthName(locale.language)}-${date.day.toString().padStart(2, '0')} $time"
        }
    }

    fun formatCompactDate(
        timestamp: Long,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN
    ): String = when (calendarSystem) {
        CalendarSystem.GREGORIAN -> SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(timestamp))
        CalendarSystem.ETHIOPIAN -> {
            val date = EthiopianCalendarConverter.toEthiopian(
                CalendarPeriodUtils.localGregorianDate(timestamp)
            )
            "%04d%02d%02d".format(Locale.US, date.year, date.month, date.day)
        }
    }

    fun getMonthLabel(
        timestamp: Long,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ): String = when (calendarSystem) {
        CalendarSystem.GREGORIAN -> SimpleDateFormat("MMM", locale).format(Date(timestamp))
        CalendarSystem.ETHIOPIAN -> EthiopianCalendarConverter.toEthiopian(
            CalendarPeriodUtils.localGregorianDate(timestamp)
        ).monthName(locale.language)
    }

    fun getMonthYearLabel(
        timestamp: Long,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        locale: Locale = Locale.getDefault()
    ): String = when (calendarSystem) {
        CalendarSystem.GREGORIAN -> SimpleDateFormat("MMM yyyy", locale).format(Date(timestamp))
        CalendarSystem.ETHIOPIAN -> {
            val date = EthiopianCalendarConverter.toEthiopian(
                CalendarPeriodUtils.localGregorianDate(timestamp)
            )
            "${date.monthName(locale.language)} ${date.year}"
        }
    }
}
