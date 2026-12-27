package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow

/** Half-open local-time interval containing a timestamp. */
data class CalendarPeriod(
    val startEpochMillis: Long,
    val endEpochMillis: Long
)

/** Local-calendar boundary and bucketing helpers shared by finance calculations and refreshers. */
object CalendarPeriodUtils {

    /** Month shown to the user; Pagume is kept as a distinct month. */
    fun displayMonthPeriod(timestamp: Long, calendarSystem: CalendarSystem): CalendarPeriod =
        monthPeriod(timestamp, calendarSystem, mapPagumeToNehase = false)

    /** Budget/category month; Pagume spend is included in the preceding Nehase period. */
    fun budgetMonthPeriod(timestamp: Long, calendarSystem: CalendarSystem): CalendarPeriod =
        monthPeriod(timestamp, calendarSystem, mapPagumeToNehase = true)

    /** The start of the next local calendar month containing [timestamp]. */
    fun nextDisplayMonthStart(timestamp: Long, calendarSystem: CalendarSystem): Long =
        displayMonthPeriod(timestamp, calendarSystem).endEpochMillis

    /** Next boundary that should refresh the month-based budget/category summaries. */
    fun nextBudgetMonthStart(timestamp: Long, calendarSystem: CalendarSystem): Long =
        budgetMonthPeriod(timestamp, calendarSystem).endEpochMillis

    /**
     * Period-start keys that may represent the current active month in either calendar. Include
     * every month from one calendar that overlaps the active period in the other. This also finds
     * legacy Gregorian claims after a month boundary when the Ethiopian budget month is still open.
     */
    fun budgetMonthStartAliases(timestamp: Long): Set<Long> {
        val gregorianPeriod = budgetMonthPeriod(timestamp, CalendarSystem.GREGORIAN)
        val ethiopianPeriod = budgetMonthPeriod(timestamp, CalendarSystem.ETHIOPIAN)
        return buildSet {
            add(gregorianPeriod.startEpochMillis)
            add(ethiopianPeriod.startEpochMillis)
            addAll(startsOverlapping(ethiopianPeriod) {
                budgetMonthPeriod(it, CalendarSystem.GREGORIAN)
            })
            addAll(startsOverlapping(gregorianPeriod) {
                budgetMonthPeriod(it, CalendarSystem.ETHIOPIAN)
            })
        }
    }

    /** Local civil date for a timestamp, without converting or mutating the stored instant. */
    fun localGregorianDate(timestamp: Long): GregorianDate {
        val calendar = Calendar.getInstance().apply { timeInMillis = timestamp }
        return GregorianDate(
            year = calendar.get(Calendar.YEAR),
            month = calendar.get(Calendar.MONTH) + 1,
            day = calendar.get(Calendar.DAY_OF_MONTH)
        )
    }

    /** Stable day grouping key in the selected calendar. */
    fun localDateKey(timestamp: Long, calendarSystem: CalendarSystem): String {
        val date = localGregorianDate(timestamp)
        val year: Int
        val month: Int
        val day: Int
        if (calendarSystem == CalendarSystem.ETHIOPIAN) {
            val ethiopian = EthiopianCalendarConverter.toEthiopian(date)
            year = ethiopian.year
            month = ethiopian.month
            day = ethiopian.day
        } else {
            year = date.year
            month = date.month
            day = date.day
        }
        return "%04d-%02d-%02d".format(Locale.ROOT, year, month, day)
    }

    /** First local midnight for an absolute civil date in the device's current time zone. */
    fun localMidnightEpochMillis(date: GregorianDate): Long = Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, date.year)
        set(Calendar.MONTH, date.month - 1)
        set(Calendar.DAY_OF_MONTH, date.day)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun startsOverlapping(
        target: CalendarPeriod,
        periodFor: (Long) -> CalendarPeriod
    ): Set<Long> {
        val result = linkedSetOf<Long>()
        var current = periodFor(target.startEpochMillis)
        while (current.startEpochMillis < target.endEpochMillis &&
            current.endEpochMillis > target.startEpochMillis
        ) {
            result += current.startEpochMillis
            if (current.endEpochMillis <= target.startEpochMillis) break
            current = periodFor(current.endEpochMillis)
        }
        return result
    }

    private fun monthPeriod(
        timestamp: Long,
        calendarSystem: CalendarSystem,
        mapPagumeToNehase: Boolean
    ): CalendarPeriod {
        if (calendarSystem == CalendarSystem.GREGORIAN) {
            val start = Calendar.getInstance().apply {
                timeInMillis = timestamp
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startEpochMillis = start.timeInMillis
            start.add(Calendar.MONTH, 1)
            return CalendarPeriod(startEpochMillis, start.timeInMillis)
        }

        val ethiopian = EthiopianCalendarConverter.toEthiopian(localGregorianDate(timestamp))
        val month = if (mapPagumeToNehase && ethiopian.month == 13) 12 else ethiopian.month
        val firstDay = gregorianDateFor(EthiopianDate(ethiopian.year, month, 1))
        val nextMonth = when {
            month < 12 -> EthiopianDate(ethiopian.year, month + 1, 1)
            else -> EthiopianDate(ethiopian.year + 1, 1, 1)
        }
        return CalendarPeriod(
            startEpochMillis = localMidnightEpochMillis(firstDay),
            endEpochMillis = localMidnightEpochMillis(gregorianDateFor(nextMonth))
        )
    }

    private fun gregorianDateFor(date: EthiopianDate): GregorianDate =
        EthiopianCalendarConverter.toGregorian(date)
}

/** Emits at startup and then at each boundary, restarting its timer when the preference changes. */
@OptIn(ExperimentalCoroutinesApi::class)
fun calendarMonthBoundaryTicks(
    calendarSystems: Flow<CalendarSystem>,
    budgetPeriods: Boolean
): Flow<Unit> = calendarSystems.flatMapLatest { calendarSystem ->
    flow {
        while (true) {
            emit(Unit)
            val now = System.currentTimeMillis()
            val next = if (budgetPeriods) {
                CalendarPeriodUtils.nextBudgetMonthStart(now, calendarSystem)
            } else {
                CalendarPeriodUtils.nextDisplayMonthStart(now, calendarSystem)
            }
            delay((next - System.currentTimeMillis()).coerceAtLeast(1L))
        }
    }
}
