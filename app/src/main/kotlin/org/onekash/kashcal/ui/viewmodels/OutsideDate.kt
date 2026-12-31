package org.onekash.kashcal.ui.viewmodels

import org.onekash.kashcal.ui.components.weekview.WeekViewUtils
import java.time.LocalDate

/**
 * Shows [date] after a tap outside the app: a day in a widget, or a date link from another app.
 *
 * The month views select it, and the time grids and the Planner turn to it. The Agenda, the Year
 * view and Insights have no place for any one day, so the month takes over from them, without
 * becoming the view the app starts in. A search, the month picker, the day's sheet and the sheets
 * opened from the account hub close, because they would cover it.
 *
 * The startup and the first return on a new day ask the calendar to turn to today. That request is
 * dropped first, and [pagesSeeIt] waits until the pages on screen know it: one still on its way
 * would run against this one, and when it is done it wipes out whatever is asked by then.
 */
suspend fun HomeViewModel.showOutsideDate(date: LocalDate, pagesSeeIt: suspend () -> Unit) {
    startup.join()
    val before = uiState.value
    if (before.isSearchActive) deactivateSearch()
    if (before.showYearOverlay) toggleYearOverlay()
    dismissDayDetail()
    closeAboutSheet()
    closeMoreAppsSheet()
    dismissShareAvailabilitySheet()
    dismissInvitationInbox()
    closeRecentChanges()
    if (before.viewMode in setOf(ViewMode.AGENDA, ViewMode.YEAR, ViewMode.INSIGHTS)) {
        setViewMode(ViewMode.MONTH, persist = false)
    }

    clearNavigateToToday()
    clearNavigateToTodayInstant()
    clearPendingWeekViewPagerPosition()
    clearPendingPlannerPagerPosition()
    pagesSeeIt()

    navigateToDate(date)
    val mode = uiState.value.viewMode
    if (mode.isTimeGrid || mode == ViewMode.PLANNER) onWeekViewDateSelected(WeekViewUtils.dateToEpochMs(date))
}
