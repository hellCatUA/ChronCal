package org.onekash.kashcal.ui.viewmodels

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.calendar_provider.FakeCalendarProviderRepository
import org.onekash.kashcal.data.calendar_provider.deviceEventReader
import org.onekash.kashcal.data.calendar_provider.deviceEventWriter
import org.onekash.kashcal.ui.components.weekview.WeekViewUtils
import org.onekash.kashcal.ui.util.DayPagerUtils
import org.onekash.kashcal.ui.util.plannerWeekStart
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Calendar

/**
 * Tests [showOutsideDate] on the real [HomeViewModel]: a day tapped in a widget or a link is shown
 * from every view, when the app is only just starting, on a new day, and from under what the view
 * model keeps over the calendar.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class OutsideDateTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var factory: DeviceHomeViewModelTestFactory
    private val today = LocalDate.now()

    /** In another month than today, and in another week than that month's first day. */
    private val date = today.plusMonths(2).withDayOfMonth(18)

    /** Every (start, end) day-code range the month grid and the Planner asked for, in order. */
    private val requested = mutableListOf<Pair<Int, Int>>()

    /** Every (start, end) day-code range asked for a month's dots. */
    private val dotRanges = mutableListOf<Pair<Int, Int>>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        factory = DeviceHomeViewModelTestFactory()
        coEvery { factory.accountRepository.getAllAccounts() } returns emptyList()
        every { factory.dataStore.firstDayOfWeek } returns MutableStateFlow(Calendar.MONDAY)
        every { factory.dataStore.showMultiDayTimedInAllDayStrip } returns MutableStateFlow(false)
        every { factory.displayEventRepository.getDisplayEventsForDateRange(any(), any()) } answers {
            requested += firstArg<Int>() to secondArg<Int>()
            MutableStateFlow(persistentMapOf())
        }
        coEvery { factory.displayEventRepository.getDisplayEventsGroupedByDayOnce(any(), any()) } answers {
            dotRanges += firstArg<Int>() to secondArg<Int>()
            emptyMap()
        }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun newViewModel(): HomeViewModel {
        val device = FakeCalendarProviderRepository()
        return factory.create(device.deviceEventReader(), device.deviceEventWriter(factory.dataStore), dispatcher)
    }

    /** The day [state] shows or holds, as the view that is open tells it. */
    private fun assertShows(date: LocalDate, state: HomeUiState) {
        val dayCode = DayPagerUtils.localDateToDayCode(date)
        assertEquals("selected", dayCode, DayPagerUtils.msToDayCode(state.selectedDate))
        assertEquals("month", date.year to date.monthValue - 1, state.viewingYear to state.viewingMonth)
        when (state.viewMode) {
            ViewMode.DAY, ViewMode.THREE_DAYS -> assertEquals(date, WeekViewUtils.pageToDate(state.pendingWeekViewPagerPosition!!))
            ViewMode.WEEK -> assertEquals(
                WeekViewUtils.getWeekStart(date, Calendar.MONDAY),
                WeekViewUtils.weekPageToStartDate(state.pendingWeekViewPagerPosition!!, Calendar.MONDAY)
            )
            ViewMode.PLANNER -> assertEquals(
                WeekViewUtils.getWeekStart(date, Calendar.MONDAY),
                plannerWeekStart(state.plannerAnchorDayCode!!, state.pendingPlannerPagerPosition!!, Calendar.MONDAY)
            )
            ViewMode.MONTH, ViewMode.MONTH_FULL ->
                assertEquals(date.year to date.monthValue - 1, state.pendingNavigateToMonth)
            else -> error("${state.viewMode} can't show a day")
        }
    }

    @Test
    fun `every view shows the day, and those without a place for it give way to the month`() = runTest {
        for (mode in ViewMode.entries) {
            val vm = newViewModel()
            advanceUntilIdle()
            vm.setViewMode(mode, persist = false)
            advanceUntilIdle()

            vm.showOutsideDate(date) {}
            advanceUntilIdle()

            val without = mode == ViewMode.AGENDA || mode == ViewMode.YEAR || mode == ViewMode.INSIGHTS
            assertEquals(if (without) ViewMode.MONTH else mode, vm.uiState.value.viewMode)
            assertShows(date, vm.uiState.value)
        }
        // Not the user's choice, so not what the app opens in next time.
        coVerify(exactly = 0) { factory.dataStore.setDefaultCalendarView(any()) }
    }

    @Test
    fun `a day tapped while the app starts is not lost to the startup's today`() = runTest {
        for (startupView in listOf(ViewMode.MONTH, ViewMode.WEEK, ViewMode.AGENDA)) {
            coEvery { factory.dataStore.getDefaultCalendarView() } returns startupView.key
            val vm = newViewModel()
            // Before the startup has read anything.
            launch { vm.showOutsideDate(date) {} }
            advanceUntilIdle()

            assertEquals(if (startupView == ViewMode.AGENDA) ViewMode.MONTH else startupView, vm.uiState.value.viewMode)
            assertShows(date, vm.uiState.value)
            assertFalse("no scroll to today is left", vm.uiState.value.run { pendingNavigateToToday || pendingNavigateToTodayInstant })
        }
    }

    @Test
    fun `an older turn to today is dropped, and the pages see that before the day is asked for`() = runTest {
        for (mode in listOf(ViewMode.WEEK, ViewMode.PLANNER, ViewMode.MONTH, ViewMode.YEAR)) {
            val vm = newViewModel()
            advanceUntilIdle()
            vm.setViewMode(mode, persist = false)
            // What the first resume of a new day does.
            vm.goToToday()

            var seen: List<Any?>? = null
            vm.showOutsideDate(date) {
                seen = vm.uiState.value.run {
                    listOf(pendingNavigateToToday, pendingNavigateToTodayInstant, pendingWeekViewPagerPosition, pendingPlannerPagerPosition)
                }
            }

            assertEquals("$mode", listOf(false, false, null, null), seen)
            assertShows(date, vm.uiState.value)
        }
    }

    @Test
    fun `the month it lands on is loaded`() = runTest {
        val far = today.plusMonths(20).withDayOfMonth(18)
        val dayCode = DayPagerUtils.localDateToDayCode(far)

        val month = newViewModel()
        advanceUntilIdle()
        dotRanges.clear()
        month.showOutsideDate(far) {}
        advanceUntilIdle()
        assertTrue("dots of $dotRanges", dotRanges.any { (first, last) -> dayCode in first..last })

        val full = newViewModel()
        advanceUntilIdle()
        full.setViewMode(ViewMode.MONTH_FULL, persist = false)
        val reading = launch { full.monthEvents.collect {} }
        advanceUntilIdle()
        requested.clear()
        full.showOutsideDate(far) {}
        advanceUntilIdle()
        assertTrue("events of $requested", requested.any { (first, last) -> dayCode in first..last })

        // So it is for a month picked in the month picker.
        requested.clear()
        full.navigateToMonth(today.year, today.monthValue - 1)
        advanceUntilIdle()
        reading.cancel()
        val todayCode = DayPagerUtils.localDateToDayCode(today)
        assertTrue("events of $requested", requested.any { (first, last) -> todayCode in first..last })
    }

    @Test
    fun `a far month keeps its dots when a reload of the months around the old one ends later`() = runTest {
        coEvery { factory.eventCoordinator.toggleDeviceCalendarVisibility(any()) } returns Unit
        val vm = newViewModel()
        advanceUntilIdle()
        val far = today.plusMonths(20).withDayOfMonth(18)
        coEvery { factory.displayEventRepository.getDisplayEventsGroupedByDayOnce(any(), any()) } coAnswers {
            val range = firstArg<Int>() to secondArg<Int>()
            // The reload reads thirteen months, the far month one.
            delay(if (range.second - range.first > 100) 500 else 50)
            dotRanges += range
            emptyMap()
        }

        vm.toggleDeviceCalendarVisibility(1)
        runCurrent()
        vm.showOutsideDate(far) {}
        advanceUntilIdle()

        val (first, last) = dotRanges.last()
        assertTrue("last read: $first to $last", DayPagerUtils.localDateToDayCode(far) in first..last)
    }

    @Test
    fun `a reload while the day's events are being read keeps that day`() = runTest {
        coEvery { factory.eventCoordinator.toggleDeviceCalendarVisibility(any()) } returns Unit
        every { factory.displayEventRepository.getDisplayEventsForDayRange(any()) } returns flow {
            delay(50)
            emit(persistentMapOf())
            awaitCancellation()
        }
        val vm = newViewModel()
        advanceUntilIdle()
        vm.loadEventsForDayPagerRange(WeekViewUtils.dateToEpochMs(today))
        advanceUntilIdle()

        vm.selectDate(WeekViewUtils.dateToEpochMs(date))
        vm.loadEventsForDayPagerRange(WeekViewUtils.dateToEpochMs(date))
        // The startup and a finished sync reload the view like this too.
        vm.toggleDeviceCalendarVisibility(1)
        advanceUntilIdle()

        // Without it the list under the month would keep its spinner.
        assertTrue(DayPagerUtils.localDateToDayCode(date) in vm.uiState.value.loadedDayCodes)
    }

    @Test
    fun `a search, the month picker and the sheets that would cover the day close`() = runTest {
        every { factory.eventReader.observeRecentChanges(any()) } returns MutableStateFlow(emptyList())
        val vm = newViewModel()
        advanceUntilIdle()
        vm.activateSearch()
        vm.toggleYearOverlay()
        vm.showDayDetail(vm.uiState.value.selectedDate)
        vm.openAboutSheet()
        vm.openMoreAppsSheet()
        vm.openShareAvailabilitySheet()
        vm.openInvitationInbox()
        vm.openRecentChanges()

        vm.showOutsideDate(date) {}

        vm.uiState.value.run {
            assertEquals(
                List(8) { false },
                listOf(
                    isSearchActive, showYearOverlay, showDayDetailSheet, showAboutSheet, showMoreAppsSheet,
                    showShareAvailabilitySheet, isInvitationInboxOpen, isRecentChangesOpen,
                )
            )
        }
        // Closed for good, not switched over by the next one.
        vm.showOutsideDate(today) {}
        assertFalse(vm.uiState.value.showYearOverlay)
        assertShows(today, vm.uiState.value)
    }
}
