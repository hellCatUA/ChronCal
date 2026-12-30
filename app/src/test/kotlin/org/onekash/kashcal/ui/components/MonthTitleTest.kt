package org.onekash.kashcal.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.util.Locale

/** Tests the month's name in the top bar: in full, on its own, and with the year only when needed. */
@RunWith(RobolectricTestRunner::class)
class MonthTitleTest {

    private val today = LocalDate.of(2026, 12, 29)

    /** The title with plain spaces; some languages put a narrow or a no-break one before "р.". */
    private fun title(date: LocalDate, language: String) =
        monthTitle(date, today, Locale.forLanguageTag(language)).replace(Regex("[\\u00A0\\u202F]"), " ")

    @Test
    fun `this year's month is its full name alone`() {
        assertEquals("December", title(today, "en-US"))
        assertEquals("January", title(LocalDate.of(2026, 1, 1), "en-US"))
    }

    @Test
    fun `another year's month carries the year, on both sides of New Year`() {
        assertEquals("January 2027", title(LocalDate.of(2027, 1, 1), "en-US"))
        assertEquals("December 2025", title(LocalDate.of(2025, 12, 31), "en-US"))
        assertEquals("December 2026", monthTitle(today, LocalDate.of(2027, 1, 1), Locale.US))
    }

    @Test
    fun `the name is the one a month has on its own, not inside a date`() {
        assertEquals("Грудень", title(today, "uk"))
        assertEquals("Грудень 2027 р.", title(today.plusYears(1), "uk"))
        assertEquals("Prosinec", title(today, "cs"))
        assertEquals("Δεκέμβριος", title(today, "el"))
        assertEquals("Δεκέμβριος 2027", title(today.plusYears(1), "el"))
    }

    @Test
    fun `the name starts with a capital where the language has them`() {
        assertEquals("Décembre", title(today, "fr"))
        assertEquals("Diciembre de 2027", title(today.plusYears(1), "es"))
        assertEquals("12月", title(today, "ja"))
        assertEquals("2027年12月", title(today.plusYears(1), "ja"))
    }
}
