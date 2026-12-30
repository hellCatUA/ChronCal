package org.onekash.kashcal.ui.components

import org.onekash.kashcal.util.DateTimeUtils
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Returns the name of [date]'s month as a title: the full name on its own, with a capital
 * ("December", Ukrainian "Грудень" rather than "грудня"), and the year only when it isn't
 * [today]'s ("December 2027").
 *
 * The month alone takes the fixed "LLLL", not a localized pattern: for Greek that one is "MMMM",
 * the form used inside a date.
 */
fun monthTitle(date: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String {
    val formatter = if (date.year == today.year) {
        DateTimeFormatter.ofPattern("LLLL", locale)
    } else {
        DateTimeUtils.localizedFormatter("yMMMM", locale)
    }
    return formatter.format(date).replaceFirstChar { it.titlecase(locale) }
}
