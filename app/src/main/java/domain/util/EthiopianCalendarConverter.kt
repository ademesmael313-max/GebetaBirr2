package com.gebetabirr.ethiopia.domain.util

/** A Gregorian civil date, with a one-based month. */
data class GregorianDate(
    val year: Int,
    val month: Int,
    val day: Int
)

/** An Ethiopian civil date, with twelve 30-day months followed by Pagume. */
data class EthiopianDate(
    val year: Int,
    val month: Int,
    val day: Int
) {
    val monthNameEnglish: String get() = EthiopianCalendarConverter.monthName(month, "en")
    val monthNameAmharic: String get() = EthiopianCalendarConverter.monthName(month, "am")

    fun monthName(languageTag: String): String =
        EthiopianCalendarConverter.monthName(month, languageTag)
}

/**
 * Proleptic Gregorian/Ethiopian civil-date conversion using integer Julian-day arithmetic.
 * It deliberately has no Android or `java.time` dependency, so the same rules work on API 24.
 */
object EthiopianCalendarConverter {
    private const val ETHIOPIAN_EPOCH_JDN = 1_723_856L
    private const val FOUR_YEAR_CYCLE_DAYS = 1_461L

    private val englishMonthNames = arrayOf(
        "Meskerem", "Tikimt", "Hidar", "Tahsas", "Tir", "Yekatit", "Megabit",
        "Miazia", "Ginbot", "Sene", "Hamle", "Nehase", "Pagume"
    )
    private val amharicMonthNames = arrayOf(
        "መስከረም", "ጥቅምት", "ህዳር", "ታህሳስ", "ጥር", "የካቲት", "መጋቢት",
        "ሚያዝያ", "ግንቦት", "ሰኔ", "ሐምሌ", "ነሐሴ", "ጳጉሜ"
    )

    fun isLeapYear(year: Int): Boolean = year > 0 && year % 4 == 3

    fun daysInMonth(year: Int, month: Int): Int {
        require(year > 0) { "Ethiopian year must be positive" }
        require(month in 1..13) { "Ethiopian month must be between 1 and 13" }
        return when (month) {
            in 1..12 -> 30
            else -> if (isLeapYear(year)) 6 else 5
        }
    }

    fun monthName(month: Int, languageTag: String): String {
        require(month in 1..13) { "Ethiopian month must be between 1 and 13" }
        val names = if (languageTag.startsWith("am", ignoreCase = true)) {
            amharicMonthNames
        } else {
            englishMonthNames
        }
        return names[month - 1]
    }

    fun toEthiopian(gregorian: GregorianDate): EthiopianDate {
        requireValidGregorianDate(gregorian)
        return toEthiopianJulianDay(gregorianToJulianDay(gregorian))
    }

    fun toGregorian(ethiopian: EthiopianDate): GregorianDate {
        require(ethiopian.year > 0) { "Ethiopian year must be positive" }
        val monthDays = daysInMonth(ethiopian.year, ethiopian.month)
        require(ethiopian.day in 1..monthDays) { "Invalid day for Ethiopian month" }
        val julianDay = ethiopianYearStartJulianDay(ethiopian.year) +
            (ethiopian.month - 1) * 30L + ethiopian.day - 1L
        return julianDayToGregorian(julianDay)
    }

    /** First Julian day of Meskerem 1 in [year]. */
    fun ethiopianYearStartJulianDay(year: Int): Long {
        require(year > 0) { "Ethiopian year must be positive" }
        return ETHIOPIAN_EPOCH_JDN + 365L * year + year / 4
    }

    private fun toEthiopianJulianDay(julianDay: Long): EthiopianDate {
        val elapsedDays = julianDay - ETHIOPIAN_EPOCH_JDN
        val cycle = Math.floorDiv(elapsedDays, FOUR_YEAR_CYCLE_DAYS)
        val dayInCycle = Math.floorMod(elapsedDays, FOUR_YEAR_CYCLE_DAYS)
        val yearInCycle = (dayInCycle / 365L).coerceAtMost(3L)
        val year = (cycle * 4L + yearInCycle).toInt()
        require(year > 0) { "Date precedes the supported Ethiopian calendar epoch" }
        val dayOfYear = (dayInCycle - yearInCycle * 365L).toInt()
        return if (dayOfYear < 360) {
            EthiopianDate(
                year = year,
                month = dayOfYear / 30 + 1,
                day = dayOfYear % 30 + 1
            )
        } else {
            EthiopianDate(year = year, month = 13, day = dayOfYear - 359)
        }
    }

    private fun gregorianToJulianDay(date: GregorianDate): Long {
        val month = date.month.toLong()
        val day = date.day.toLong()
        val a = (14L - month) / 12L
        val year = date.year.toLong() + 4_800L - a
        val adjustedMonth = month + 12L * a - 3L
        return day + (153L * adjustedMonth + 2L) / 5L + 365L * year + year / 4L -
            year / 100L + year / 400L - 32_045L
    }

    private fun julianDayToGregorian(julianDay: Long): GregorianDate {
        val a = julianDay + 32_044L
        val b = (4L * a + 3L) / 146_097L
        val c = a - 146_097L * b / 4L
        val d = (4L * c + 3L) / 1_461L
        val e = c - 1_461L * d / 4L
        val m = (5L * e + 2L) / 153L
        val day = e - (153L * m + 2L) / 5L + 1L
        val month = m + 3L - 12L * (m / 10L)
        val year = 100L * b + d - 4_800L + m / 10L
        return GregorianDate(year.toInt(), month.toInt(), day.toInt())
    }

    private fun requireValidGregorianDate(date: GregorianDate) {
        require(date.year > 0) { "Gregorian year must be positive" }
        require(date.month in 1..12) { "Gregorian month must be between 1 and 12" }
        val daysInMonth = when (date.month) {
            2 -> if (isGregorianLeapYear(date.year)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
        require(date.day in 1..daysInMonth) { "Invalid day for Gregorian month" }
    }

    private fun isGregorianLeapYear(year: Int): Boolean =
        year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
}
