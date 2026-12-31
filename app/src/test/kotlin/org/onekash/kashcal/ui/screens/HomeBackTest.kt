package org.onekash.kashcal.ui.screens

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.domain.search.SearchOutcome
import org.onekash.kashcal.ui.components.AgendaWeekBarLogic
import org.onekash.kashcal.ui.components.weekview.WeekViewUtils
import org.onekash.kashcal.ui.theme.KashCalTheme
import org.onekash.kashcal.ui.viewmodels.HomeUiState
import org.onekash.kashcal.ui.viewmodels.SearchResultsState
import org.onekash.kashcal.ui.viewmodels.ViewMode
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

/**
 * Drives the real home screen to check that back, and what the drawer opens, deal with whatever
 * lies over the calendar first: a search, the drawer, the account hub. Only then does the shown
 * view go back, also after the activity was rebuilt, which turns the handlers' order around.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(manifest = Config.NONE, sdk = [34], qualifiers = "en-rUS-w384dp-h780dp-mdpi")
class HomeBackTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.now()
    private var state by mutableStateOf(HomeUiState())
    private lateinit var drawer: DrawerState
    private val selectedViews = mutableListOf<ViewMode>()
    private val outsideDates = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private fun stateOf(mode: ViewMode) = HomeUiState(
        viewMode = mode,
        viewingYear = today.year,
        viewingMonth = today.monthValue - 1,
        selectedDate = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        weekViewPagerPosition = when (mode) {
            ViewMode.DAY -> WeekViewUtils.CENTER_DAY_PAGE
            ViewMode.WEEK -> WeekViewUtils.CENTER_WEEK_PAGE
            else -> 0
        },
    )

    private fun fill(activity: ComponentActivity) = activity.setContent {
        KashCalTheme {
            drawer = rememberDrawerState(DrawerValue.Closed)
            HomeScreen(
                uiState = state,
                drawerState = drawer,
                onDateSelected = {},
                onGoToToday = {},
                onSetViewingMonth = { _, _ -> },
                onClearNavigateToToday = {},
                onClearNavigateToMonth = {},
                onViewSelect = { selectedViews += it; state = state.copy(viewMode = it) },
                onSearchClick = { state = state.copy(isSearchActive = true, searchState = SearchResultsState.Idle) },
                onSearchClose = { state = state.copy(isSearchActive = false, searchQuery = "") },
                onWeekDayHeaderClick = { state = stateOf(ViewMode.DAY) },
                hubMakeItYours = {},
                outsideDates = outsideDates,
            )
        }
    }

    private fun show(mode: ViewMode) {
        state = stateOf(mode)
        rule.activityRule.scenario.onActivity(::fill)
        rule.waitForIdle()
    }

    private fun search(query: String) {
        rule.onNodeWithContentDescription("Search").performClick()
        state = state.copy(searchQuery = query, searchState = if (query.isEmpty()) SearchResultsState.Idle else SearchResultsState.Loaded(SearchOutcome()))
        rule.waitForIdle()
        assertTrue(state.isSearchActive)
    }

    private fun back() {
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    /** Opens the drawer over a search's results, where the bar has no menu button. */
    private fun openDrawerBySwipe() {
        rule.onRoot().performTouchInput { swipeRight(startX = 20f, endX = 340f) }
        rule.waitForIdle()
        assertEquals(DrawerValue.Open, drawer.currentValue)
    }

    @Test
    fun `after a rebuild with the drawer open, back closes the drawer before the Year view`() {
        show(ViewMode.YEAR)
        rule.onNodeWithContentDescription("Open drawer").performClick()
        rule.waitForIdle()
        lateinit var before: ComponentActivity
        rule.activityRule.scenario.onActivity { before = it }

        rule.activityRule.scenario.recreate()
        rule.activityRule.scenario.onActivity { assertNotSame(before, it); fill(it) }
        rule.waitForIdle()
        assertEquals(DrawerValue.Open, drawer.currentValue)

        back()
        assertEquals(DrawerValue.Closed to ViewMode.YEAR, drawer.currentValue to state.viewMode)
        back()
        assertEquals(ViewMode.MONTH, state.viewMode)
    }

    @Test
    fun `after a rebuild with the account hub open, back closes the hub before the Year view`() {
        show(ViewMode.YEAR)
        rule.onNodeWithContentDescription("Open drawer").performClick()
        rule.onNodeWithContentDescription("More menu").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Go to date").assertExists()

        rule.activityRule.scenario.recreate()
        rule.activityRule.scenario.onActivity(::fill)
        rule.waitForIdle()
        rule.onNodeWithText("Go to date").assertExists()

        back()
        rule.onNodeWithText("Go to date").assertDoesNotExist()
        assertEquals(ViewMode.YEAR, state.viewMode)
    }

    @Test
    fun `back closes a search opened in the Year view and leaves the view`() {
        show(ViewMode.YEAR)
        search("")

        back()
        assertEquals(false to ViewMode.YEAR, state.isSearchActive to state.viewMode)
        back()
        assertEquals(ViewMode.MONTH, state.viewMode)
    }

    /** Shows the week and opens its first day from the header. */
    private fun openDayFromWeek() {
        show(ViewMode.WEEK)
        val day = WeekViewUtils.getWeekStart(today, java.util.Calendar.SUNDAY)
        // The header comes first; the day's column below it reads the same.
        rule.onAllNodesWithContentDescription(AgendaWeekBarLogic.cellContentDescription(day, day == today, false, "Today", "")).onFirst().performClick()
        rule.waitForIdle()
        assertEquals(ViewMode.DAY, state.viewMode)
    }

    @Test
    fun `back closes a search in a day opened from its week and leaves the day`() {
        openDayFromWeek()
        search("survey")

        back()
        assertEquals(false to ViewMode.DAY, state.isSearchActive to state.viewMode)
        back()
        assertEquals(ViewMode.WEEK, state.viewMode)
    }

    @Test
    fun `a view picked in the drawer is where back stays, not the week a day was opened from`() {
        openDayFromWeek()
        rule.onNodeWithContentDescription("Open drawer").performClick()
        rule.onNodeWithText("Agenda").performClick()
        rule.waitForIdle()
        assertEquals(ViewMode.AGENDA, state.viewMode)

        back()
        assertEquals(ViewMode.AGENDA, state.viewMode)
    }

    @Test
    fun `Go to date opens the day and leaves the view the app starts in alone`() {
        // No date of the Agenda's own on screen, so the picker's is the only "15".
        show(ViewMode.AGENDA)
        state = state.copy(agendaWeekBarExpanded = false)
        rule.onNodeWithContentDescription("Open drawer").performClick()
        rule.onNodeWithContentDescription("More menu").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Go to date").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("15").performClick()
        rule.waitForIdle()

        assertEquals(ViewMode.DAY, state.viewMode)
        // Every view given to onViewSelect becomes the one the app starts in.
        assertEquals(emptyList<ViewMode>(), selectedViews)
        rule.onNodeWithText("Go to date").assertDoesNotExist()
    }

    @Test
    fun `the avatar in a drawer opened over a search closes the search for the account hub`() {
        show(ViewMode.MONTH)
        search("survey")
        openDrawerBySwipe()

        rule.onNodeWithContentDescription("More menu").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("Go to date").assertExists()
        assertFalse(state.isSearchActive)
    }

    @Test
    fun `a view picked in a drawer opened over a search closes the search`() {
        show(ViewMode.MONTH)
        search("survey")
        openDrawerBySwipe()

        rule.onNodeWithText("Week").performClick()
        rule.waitForIdle()

        assertEquals(false to ViewMode.WEEK, state.isSearchActive to state.viewMode)
    }

    @Test
    fun `a date from outside closes the account hub and what was opened from it`() {
        show(ViewMode.WEEK)
        rule.onNodeWithContentDescription("Open drawer").performClick()
        rule.onNodeWithContentDescription("More menu").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("App permissions").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Contacts").assertExists()

        outsideDates.tryEmit(Unit)
        rule.waitForIdle()

        rule.onNodeWithText("Contacts").assertDoesNotExist()
        rule.onNodeWithText("App permissions").assertDoesNotExist()
        rule.onNodeWithContentDescription("Open drawer").assertIsDisplayed()
    }

    @Test
    fun `a date from outside closes the Go to date picker`() {
        show(ViewMode.AGENDA)
        state = state.copy(agendaWeekBarExpanded = false)
        rule.onNodeWithContentDescription("Open drawer").performClick()
        rule.onNodeWithContentDescription("More menu").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Go to date").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("15").assertExists()

        outsideDates.tryEmit(Unit)
        rule.waitForIdle()

        rule.onNodeWithText("15").assertDoesNotExist()
    }

    @Test
    fun `a date from outside closes an open drawer`() {
        show(ViewMode.MONTH)
        rule.onNodeWithContentDescription("Open drawer").performClick()
        rule.waitForIdle()

        outsideDates.tryEmit(Unit)
        rule.waitForIdle()

        assertEquals(DrawerValue.Closed, drawer.currentValue)
    }

    @Test
    fun `after a date from outside back doesn't return to the week a day was opened from`() {
        openDayFromWeek()

        outsideDates.tryEmit(Unit)
        rule.waitForIdle()
        back()

        assertEquals(ViewMode.DAY, state.viewMode)
        assertEquals(emptyList<ViewMode>(), selectedViews)
    }
}
