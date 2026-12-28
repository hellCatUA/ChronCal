package org.onekash.kashcal.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.contacts.ContactEmail
import org.onekash.kashcal.data.db.entity.Calendar
import org.onekash.kashcal.data.db.entity.Event
import org.onekash.kashcal.data.preferences.DefaultCalendar
import org.onekash.kashcal.util.CalendarIntentData
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests that an all-day event handed over by another app opens with the all-day default reminder.
 * With the timed one, 15 minutes before midnight, it would ring at 23:45 the evening before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34], qualifiers = "w360dp-h9999dp-mdpi")
class EventFormAllDayPrefillTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun open(data: CalendarIntentData, allDayDefault: Int = 15 * 60) {
        composeTestRule.setContent {
            MaterialTheme {
                EventFormContent(
                    modifier = Modifier.fillMaxSize(),
                    onSavingChange = {},
                    calendarIntentData = data,
                    calendars = listOf(
                        Calendar(
                            id = 1L, accountId = 1L, caldavUrl = "https://caldav.example.test/cal1",
                            displayName = "Personal", color = 0xFF2196F3.toInt(),
                        )
                    ),
                    calendarGroups = emptyList(),
                    deviceCalendarGroups = emptyList(),
                    defaultCalendar = DefaultCalendar.Room(1L),
                    defaultReminderTimed = 15,
                    defaultReminderAllDay = allDayDefault,
                    onDismiss = {},
                    onSave = { Result.success(Event(uid = "u", calendarId = 1L, title = "t", startTs = 0L, endTs = 0L, dtstamp = 0L)) },
                    onQueryContacts = { emptyList<ContactEmail>() },
                    isSchedulable = true,
                    onSetTagsAboveNotes = {},
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun count(text: String): Int =
        composeTestRule.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().size

    private fun trip(isAllDay: Boolean) = CalendarIntentData(
        title = "Trip", startTimeMillis = 1_800_000_000_000L - 1_800_000_000_000L % 86_400_000L, isAllDay = isAllDay
    )

    @Test
    fun `an all-day event from another app gets the all-day default`() {
        open(trip(isAllDay = true))

        assertEquals("the day before, 9 AM", 1, count("1d"))
        assertEquals(0, count("15m"))
    }

    @Test
    fun `an all-day event from another app gets none when that default is off`() {
        open(trip(isAllDay = true), allDayDefault = -1)

        assertEquals(0, count("15m"))
        assertEquals(0, count("-1m"))
    }

    @Test
    fun `a timed event from another app gets the timed default`() {
        open(trip(isAllDay = false))

        assertEquals(1, count("15m"))
    }
}
