package org.onekash.kashcal.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.ui.components.weekview.WeekViewUtils
import org.onekash.kashcal.ui.viewmodels.ViewMode
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class TopBarTitleFormatterTest {

    private val yearLabel = "Year"

    @Test
    fun `format MONTH returns the full month, with the year only outside today's`() {
        val result = TopBarTitleFormatter.format(
            viewMode = ViewMode.MONTH,
            viewingYear = 2026,
            viewingMonth = 4, // May (0-indexed)
            weekViewPagerPosition = 0,
            firstDayOfWeek = Calendar.SUNDAY,
            yearLabel = yearLabel,
            locale = Locale.US,
            today = LocalDate.of(2026, 12, 29),
        )
        assertEquals("May", result)
        val afterNewYear = TopBarTitleFormatter.format(
            ViewMode.MONTH, 2026, 4, 0, Calendar.SUNDAY, yearLabel, Locale.US, today = LocalDate.of(2027, 1, 1),
        )
        assertEquals("May 2026", afterNewYear)
    }

    @Test
    fun `format MONTH_FULL matches MONTH format`() {
        val month = TopBarTitleFormatter.format(
            ViewMode.MONTH, 2026, 8, 0, Calendar.SUNDAY, yearLabel, Locale.US,
        )
        val monthFull = TopBarTitleFormatter.format(
            ViewMode.MONTH_FULL, 2026, 8, 0, Calendar.SUNDAY, yearLabel, Locale.US,
        )
        assertEquals(month, monthFull)
    }

    @Test
    fun `format AGENDA returns the viewing month, not the view's name`() {
        val result = TopBarTitleFormatter.format(
            ViewMode.AGENDA, 2026, 6, 0, Calendar.SUNDAY, yearLabel, Locale.US, today = LocalDate.of(2026, 12, 29),
        )
        assertEquals("July", result)
    }

    @Test
    fun `format AGENDA matches MONTH format for the same year and month`() {
        val agenda = TopBarTitleFormatter.format(
            ViewMode.AGENDA, 2026, 6, 0, Calendar.SUNDAY, yearLabel, Locale.US,
        )
        val month = TopBarTitleFormatter.format(
            ViewMode.MONTH, 2026, 6, 0, Calendar.SUNDAY, yearLabel, Locale.US,
        )
        assertEquals(month, agenda)
    }

    @Test
    fun `format YEAR returns the static year label`() {
        val result = TopBarTitleFormatter.format(
            ViewMode.YEAR, 2026, 0, 0, Calendar.SUNDAY, yearLabel, Locale.US,
        )
        assertEquals(yearLabel, result)
    }

    @Test
    fun `format WEEK returns the month of the week's start with no week suffix`() {
        val centerPage = WeekViewUtils.CENTER_WEEK_PAGE
        val weekStart = WeekViewUtils.weekPageToStartDate(centerPage, Calendar.MONDAY)
        val result = TopBarTitleFormatter.format(
            viewMode = ViewMode.WEEK,
            viewingYear = 2026,
            viewingMonth = 0,
            weekViewPagerPosition = centerPage,
            firstDayOfWeek = Calendar.MONDAY,
            yearLabel = yearLabel,
            locale = Locale.US,
            today = weekStart,
        )
        // The month only; the week number is in the week grid's header.
        assertEquals(monthTitle(weekStart, weekStart, Locale.US), result)
        assertTrue("Should be one word, got: $result", result.matches(Regex("[A-Z][a-z]+")))
    }

    @Test
    fun `format WEEK names the year of a week that starts in another year`() {
        val centerPage = WeekViewUtils.CENTER_WEEK_PAGE
        val weekStart = WeekViewUtils.weekPageToStartDate(centerPage, Calendar.MONDAY)
        val week = TopBarTitleFormatter.format(
            ViewMode.WEEK, 2026, 0, centerPage, Calendar.MONDAY, yearLabel, Locale.US, today = weekStart.plusYears(1),
        )
        assertTrue("Should match 'Month yyyy', got: $week", week.matches(Regex("[A-Z][a-z]+ ${weekStart.year}")))
    }

    @Test
    fun `a page left over from the other pager, or none yet, stands for today`() {
        // The week and the day pager share one position, on scales billions of pages apart.
        val today = LocalDate.now()
        fun title(viewMode: ViewMode, position: Int) =
            TopBarTitleFormatter.format(viewMode, 2026, 0, position, Calendar.MONDAY, yearLabel, Locale.US, today = today)

        for (position in listOf(WeekViewUtils.CENTER_DAY_PAGE, 0)) {
            assertEquals("week at $position", title(ViewMode.WEEK, WeekViewUtils.CENTER_WEEK_PAGE), title(ViewMode.WEEK, position))
        }
        for (viewMode in listOf(ViewMode.DAY, ViewMode.THREE_DAYS)) for (position in listOf(WeekViewUtils.CENTER_WEEK_PAGE, 0)) {
            assertEquals("$viewMode at $position", title(viewMode, WeekViewUtils.CENTER_DAY_PAGE), title(viewMode, position))
        }
    }

    @Test
    fun `format DAY returns weekday with abbreviated month and day`() {
        val centerPage = WeekViewUtils.CENTER_DAY_PAGE
        val result = TopBarTitleFormatter.format(
            viewMode = ViewMode.DAY,
            viewingYear = 2026,
            viewingMonth = 0,
            weekViewPagerPosition = centerPage,
            firstDayOfWeek = Calendar.SUNDAY,
            yearLabel = yearLabel,
            locale = Locale.US,
        )
        // Weekday name should appear in some form (3-letter abbrev)
        assertFalse("Should not be empty", result.isEmpty())
        assertTrue(
            "Should contain a 3-letter weekday abbrev, got: $result",
            Regex("\\b(Sun|Mon|Tue|Wed|Thu|Fri|Sat)\\b").containsMatchIn(result),
        )
    }

    @Test
    fun `format DAY drops year when displayed date is current year`() {
        val centerPage = WeekViewUtils.CENTER_DAY_PAGE
        val displayed = WeekViewUtils.pageToDate(centerPage)
        val result = TopBarTitleFormatter.format(
            viewMode = ViewMode.DAY,
            viewingYear = displayed.year,
            viewingMonth = 0,
            weekViewPagerPosition = centerPage,
            firstDayOfWeek = Calendar.SUNDAY,
            yearLabel = yearLabel,
            locale = Locale.US,
            today = displayed,
        )
        assertFalse("Should NOT contain the year, got: $result", result.contains(displayed.year.toString()))
    }

    @Test
    fun `format DAY keeps year when displayed date is not current year`() {
        val centerPage = WeekViewUtils.CENTER_DAY_PAGE
        val displayed = WeekViewUtils.pageToDate(centerPage)
        val nextYear = displayed.plusYears(1)
        val result = TopBarTitleFormatter.format(
            viewMode = ViewMode.DAY,
            viewingYear = displayed.year,
            viewingMonth = 0,
            weekViewPagerPosition = centerPage,
            firstDayOfWeek = Calendar.SUNDAY,
            yearLabel = yearLabel,
            locale = Locale.US,
            today = nextYear,
        )
        assertTrue("Should contain the displayed year, got: $result", result.contains(displayed.year.toString()))
    }

    @Test
    fun `format THREE_DAYS returns the middle day's month`() {
        // The last day of this month and the first two of the next.
        val now = LocalDate.now()
        val lastDay = now.withDayOfMonth(now.lengthOfMonth())
        val middle = lastDay.plusDays(1)
        val result = TopBarTitleFormatter.format(
            viewMode = ViewMode.THREE_DAYS,
            viewingYear = 2026,
            viewingMonth = 0,
            weekViewPagerPosition = WeekViewUtils.CENTER_DAY_PAGE + (lastDay.dayOfMonth - now.dayOfMonth),
            firstDayOfWeek = Calendar.SUNDAY,
            yearLabel = yearLabel,
            locale = Locale.US,
            today = middle,
        )
        assertEquals(monthTitle(middle, middle, Locale.US), result)
    }

    @Test
    fun `format PLANNER returns the month of the planner week start`() {
        // A Monday-first week from 28 Sep to 4 Oct is labelled by its start, like WEEK.
        val result = TopBarTitleFormatter.format(
            viewMode = ViewMode.PLANNER,
            viewingYear = 2026,
            viewingMonth = 9,
            weekViewPagerPosition = 0,
            firstDayOfWeek = Calendar.MONDAY,
            yearLabel = yearLabel,
            locale = Locale.US,
            today = LocalDate.of(2026, 10, 15),
            plannerWeekStart = LocalDate.of(2026, 9, 28),
        )
        assertEquals("September", result)
    }

    @Test
    fun `the week that holds today is named after today's month, the others after their first day's`() {
        // The Monday-first week from 28 December 2026 to 3 January 2027.
        val start = LocalDate.of(2026, 12, 28)
        fun title(today: LocalDate, weekStart: LocalDate) = TopBarTitleFormatter.format(
            ViewMode.PLANNER, 2026, 0, 0, Calendar.MONDAY, yearLabel, Locale.US, today = today, plannerWeekStart = weekStart,
        )

        assertEquals("December", title(LocalDate.of(2026, 12, 31), start))
        assertEquals("January", title(LocalDate.of(2027, 1, 1), start))
        assertEquals("January", title(LocalDate.of(2027, 1, 3), start))
        assertEquals("December 2026", title(LocalDate.of(2027, 1, 4), start))
        assertEquals("December 2026", title(LocalDate.of(2027, 1, 1), start.minusWeeks(1)))
    }

    @Test
    fun `format PLANNER without a week start uses this week`() {
        // 15 Oct 2026 is a Thursday; the Sunday-first week starts on 11 Oct.
        val result = TopBarTitleFormatter.format(
            viewMode = ViewMode.PLANNER,
            viewingYear = 2026,
            viewingMonth = 0,
            weekViewPagerPosition = 0,
            firstDayOfWeek = Calendar.SUNDAY,
            yearLabel = yearLabel,
            locale = Locale.US,
            today = LocalDate.of(2026, 10, 15),
        )
        assertEquals("October", result)
    }

    @Test
    fun `format INSIGHTS returns empty string`() {
        val result = TopBarTitleFormatter.format(
            ViewMode.INSIGHTS, 2026, 4, 0, Calendar.SUNDAY, yearLabel, Locale.US,
        )
        assertEquals("", result)
    }
}
