package com.gebetabirr.ethiopia.presentation.calendar

import androidx.compose.runtime.staticCompositionLocalOf
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import java.util.Locale

/** Selected user calendar and language made available to date-rendering composables. */
val LocalCalendarSystem = staticCompositionLocalOf { CalendarSystem.GREGORIAN }
val LocalCalendarLocale = staticCompositionLocalOf { Locale.ENGLISH }

/** Maps the app's persisted English/Amharic preference to the locale used by date formatters. */
fun calendarLocaleForLanguage(languageTag: String): Locale {
    val language = languageTag.trim().lowercase(Locale.ROOT).substringBefore('-')
    return Locale.forLanguageTag(if (language == "am") "am" else "en")
}
