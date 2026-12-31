package org.onekash.kashcal

import android.content.Intent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.db.entity.Event
import org.onekash.kashcal.ui.util.DayPagerUtils
import org.onekash.kashcal.ui.viewmodels.HomeViewModel
import org.onekash.kashcal.ui.viewmodels.PendingAction
import org.onekash.kashcal.ui.viewmodels.ViewMode
import org.onekash.kashcal.widget.ACTION_GO_TO_DATE
import org.onekash.kashcal.widget.EXTRA_ACTION
import org.onekash.kashcal.widget.EXTRA_DAY_CODE
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Calendar
import java.util.Locale

/**
 * Runs the real [MainActivity] with a day tapped in a widget. KashCal's releases change that file
 * all the time, and its few lines for such a day are easily lost in a merge.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rUS-w384dp-h780dp-mdpi")
class MainActivityOutsideDateTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val app: KashCalApplication = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now()
    private val date = today.plusMonths(2).withDayOfMonth(18)

    private lateinit var screen: ActivityController<MainActivity>
    private val viewModel get() = ViewModelProvider(screen.get())[HomeViewModel::class.java]

    private fun widgetTap(day: LocalDate) = Intent(app, MainActivity::class.java)
        .putExtra(EXTRA_ACTION, ACTION_GO_TO_DATE).putExtra(EXTRA_DAY_CODE, DayPagerUtils.localDateToDayCode(day))

    /** Waits for [condition]; the main thread has to run in between, or it never gets what was read. */
    private fun waitUntil(condition: () -> Boolean) = rule.waitUntil(20_000) {
        rule.waitForIdle()
        condition()
    }

    private fun open(view: ViewMode = ViewMode.WEEK, intent: Intent = Intent(app, MainActivity::class.java)) {
        runBlocking {
            app.dataStore.setOnboardingCompleted(true)
            app.dataStore.setNotificationAskDone()
            app.dataStore.setFirstDayOfWeek(Calendar.MONDAY)
            app.dataStore.setDefaultCalendarView(view.key)
        }
        screen = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
        waitUntil { viewModel.startup.isCompleted }
    }

    private fun openHub() {
        rule.onNodeWithContentDescription("Open drawer").performClick()
        rule.onNodeWithContentDescription("More menu").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Make it yours").assertIsDisplayed()
    }

    /** What the open view has on its page for [day]. The view model names the page before it turns, so the screen is asked. */
    private fun page(day: LocalDate): SemanticsNodeInteraction {
        fun LocalDate.said(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, Locale.US))
        val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val said = when (viewModel.uiState.value.viewMode) {
            ViewMode.WEEK -> hasContentDescription(monday.said("EEEE, MMMM d"), substring = true)
            ViewMode.PLANNER -> hasText(monday.said("EEE, MMM d"), substring = true)
            else -> hasText(day.said(if (day.year == today.year) "MMMM" else "MMMM yyyy"))
        }
        rule.waitForIdle()
        return rule.onAllNodes(said).onFirst()
    }

    private fun assertShows(day: LocalDate) {
        page(day).assertIsDisplayed()
        rule.onAllNodes(isDialog()).assertCountEquals(0)
        rule.onNodeWithText("Make it yours").assertDoesNotExist()
    }

    @After
    fun close() {
        if (::screen.isInitialized) screen.pause().stop().destroy()
    }

    @Test
    fun `the app opens on the day`() {
        open(intent = widgetTap(date))
        assertShows(date)
    }

    @Test
    fun `the first return of a new day goes to the day and not to today, from any page`() {
        for (view in listOf(ViewMode.WEEK, ViewMode.PLANNER, ViewMode.MONTH)) {
            open(view)
            for (day in listOf(date, date.plusWeeks(6))) {
                ReflectionHelpers.setField(viewModel, "lastResumeDayCode", DayPagerUtils.localDateToDayCode(today.minusDays(1)))
                rule.runOnUiThread {
                    screen.pause().stop().restart().start()
                    screen.newIntent(widgetTap(day))
                    screen.resume()
                }
                assertShows(day)
            }
            rule.runOnUiThread { viewModel.goToToday() }
            assertShows(today)
            screen.pause().stop().destroy()
        }
        open()
    }

    @Test
    fun `after a tap on today the Today button still brings a swiped week back`() {
        open(intent = widgetTap(today))
        assertShows(today)

        rule.onRoot().performTouchInput { swipe(Offset(330f, 500f), Offset(50f, 500f), durationMillis = 300) }
        page(today).assertIsNotDisplayed()
        rule.runOnUiThread { viewModel.goToToday() }
        assertShows(today)
    }

    @Test
    fun `the day comes out from under the account hub`() {
        open()
        openHub()

        rule.runOnUiThread { screen.newIntent(widgetTap(date)) }
        assertShows(date)
    }

    @Test
    fun `the day comes out from under the print sheet`() {
        open()
        openHub()
        rule.onNodeWithText("Print your week").performScrollTo().performClick()
        waitUntil { rule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }

        rule.runOnUiThread { screen.newIntent(widgetTap(date)) }
        assertShows(date)
    }

    @Test
    fun `the day comes out from under an event's card`() {
        open()
        val start = today.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val lunch = runBlocking {
            val events = screen.get().eventCoordinator
            events.ensureLocalCalendarExists()
            events.createEvent(Event(uid = "lunch", calendarId = 0, title = "Lunch", startTs = start, endTs = start + 3_600_000, dtstamp = start))
        }
        val card = PendingAction.ShowEventQuickView(lunch.id, start, PendingAction.ShowEventQuickView.Source.WIDGET)
        rule.runOnUiThread { viewModel.setPendingAction(card) }
        waitUntil { rule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }

        rule.runOnUiThread { screen.newIntent(widgetTap(date)) }
        assertShows(date)
    }

    @Test
    fun `it comes out from under the hub when Android has to build the screen again, too`() {
        open()
        openHub()

        // Another language or font size: the day waits before the new screen is there to listen.
        rule.runOnUiThread {
            viewModel.setPendingAction(PendingAction.GoToDate(DayPagerUtils.localDateToDayCode(date)))
            screen.recreate()
        }
        assertShows(date)
    }

    @Test
    fun `a screen built again stays where the user went after the day`() {
        open(intent = widgetTap(date))
        rule.runOnUiThread { viewModel.goToToday() }
        assertShows(today)

        rule.runOnUiThread { screen.recreate() }
        assertShows(today)
    }

    @Test
    fun `the lines no test can reach are there`() {
        val source = File("src/main/kotlin/org/onekash/kashcal/MainActivity.kt").readText()
        fun after(start: String) = source.substringAfter(start).substringBefore("\n    }\n")

        // An event of the phone's calendar that can't be found: its day is shown instead.
        assertTrue("showOutsideDate(dayCode)" in after("private suspend fun navigateToDeviceEventOrNotFound("))
        // The card of such an event, the share picture and the year recap close too.
        val closed = source.substringAfter("outsideDates.collect {").substringBefore("}")
        assertEquals(3, Regex("show\\w+Sheet = false").findAll(closed).count())
        assertTrue("yearRecapViewModel.dismiss()" in after("private suspend fun showOutsideDate("))
    }
}
