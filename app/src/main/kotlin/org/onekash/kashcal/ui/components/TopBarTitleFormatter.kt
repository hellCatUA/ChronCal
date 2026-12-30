package org.onekash.kashcal.ui.components

import org.onekash.kashcal.ui.components.weekview.WeekViewUtils
import org.onekash.kashcal.ui.viewmodels.ViewMode
import org.onekash.kashcal.util.DateTimeUtils
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object TopBarTitleFormatter {

    fun format(
        viewMode: ViewMode,
        viewingYear: Int,
        viewingMonth: Int,
        weekViewPagerPosition: Int,
        firstDayOfWeek: Int,
        yearLabel: String,
        locale: Locale = Locale.getDefault(),
        today: LocalDate = LocalDate.now(),
        plannerWeekStart: LocalDate? = null,
    ): String {
        return when (viewMode) {
            ViewMode.MONTH, ViewMode.MONTH_FULL, ViewMode.AGENDA -> {
                monthTitle(LocalDate.of(viewingYear, viewingMonth + 1, 1), today, locale)
            }
            ViewMode.YEAR -> yearLabel
            ViewMode.WEEK -> {
                // The month only; the week number is in the week grid's header corner so the top
                // bar isn't crowded.
                val centerDate = WeekViewUtils.weekPageToStartDate(
                    weekPage(weekViewPagerPosition),
                    firstDayOfWeek,
                )
                weekTitle(centerDate, today, locale)
            }
            ViewMode.PLANNER -> {
                // Labelled as WEEK is; a caller without a Planner week (tests) passes null and gets
                // this week.
                weekTitle(plannerWeekStart ?: WeekViewUtils.getWeekStart(today, firstDayOfWeek), today, locale)
            }
            ViewMode.THREE_DAYS -> {
                val centerDate = WeekViewUtils.pageToDate(dayPage(weekViewPagerPosition) + 1)
                monthTitle(centerDate, today, locale)
            }
            ViewMode.DAY -> {
                val date = WeekViewUtils.pageToDate(dayPage(weekViewPagerPosition))
                val skeleton = if (date.year == today.year) "EEEMMMd" else "yEEEMMMd"
                DateTimeFormatter.ofPattern(
                    DateTimeUtils.localizedPattern(skeleton),
                    locale,
                ).format(date)
            }
            ViewMode.INSIGHTS -> ""
        }
    }

    // A week is labelled by its first day, but the one that holds today by today: on 1 January the
    // current week isn't "December 2026".
    private fun weekTitle(start: LocalDate, today: LocalDate, locale: Locale): String =
        monthTitle(if (today in start..start.plusDays(6)) today else start, today, locale)

    // The week and the day pager share one position. Before the first page settles, and for a frame
    // after a switch between them, it isn't a page of the shown view; today's stands in then.
    private fun weekPage(position: Int): Int =
        if (position == 0 || WeekViewUtils.isSettledDayPage(position)) WeekViewUtils.CENTER_WEEK_PAGE else position

    private fun dayPage(position: Int): Int =
        if (WeekViewUtils.isSettledDayPage(position)) position else WeekViewUtils.CENTER_DAY_PAGE
}
