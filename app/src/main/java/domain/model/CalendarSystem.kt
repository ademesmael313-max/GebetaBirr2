package com.gebetabirr.ethiopia.domain.model

/** Calendar used for user-facing dates and month-based finance periods. */
enum class CalendarSystem(val preferenceValue: String) {
    GREGORIAN("gregorian"),
    ETHIOPIAN("ethiopian");

    companion object {
        fun fromPreference(value: String?): CalendarSystem =
            entries.firstOrNull { it.preferenceValue == value } ?: GREGORIAN
    }
}
