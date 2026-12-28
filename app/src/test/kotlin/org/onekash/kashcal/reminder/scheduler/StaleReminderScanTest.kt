package org.onekash.kashcal.reminder.scheduler

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.db.entity.Event
import org.onekash.kashcal.data.db.entity.ReminderStatus
import org.onekash.kashcal.reminder.ReminderAlarmFixture
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.DAY
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.HOUR
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.MINUTE
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests that the window scan drops an alarm its event no longer has. A sync that is cut off after it
 * stored a change made elsewhere (the network went, a newer request replaced it) never gets to the
 * reminders, and the next one sees nothing new: the old alarm would ring at the old time, beside the
 * new one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class StaleReminderScanTest {

    private lateinit var fixture: ReminderAlarmFixture
    private val now = System.currentTimeMillis()
    private val start = now + 3 * HOUR

    @Before
    fun setup() = runTest {
        fixture = ReminderAlarmFixture(ApplicationProvider.getApplicationContext<Context>())
        fixture.seedCalendar()
    }

    @After
    fun tearDown() = fixture.close()

    /** A meeting with its alarm set, before the change. */
    private suspend fun meeting(vararg reminders: String = arrayOf("-PT15M")): Event =
        fixture.insertEvent("Meeting", start, reminders.toList()).also { fixture.scheduler.scheduleUpcomingReminders() }

    /** Stores the occurrence of [series] at [start] as the changed event [change] makes of it. */
    private suspend fun changeOccurrence(series: Event, change: (Event) -> Event): Event {
        val changed = change(series.copy(id = 0, originalEventId = series.id, originalInstanceTime = start))
            .let { it.copy(id = fixture.database.eventsDao().insert(it)) }
        fixture.database.occurrencesDao().deleteForEvent(series.id)
        fixture.insertOccurrence(series, changed.startTs, exceptionEventId = changed.id)
        return changed
    }

    /** The title and time of every alarm set, after the scan of the next sync. */
    private suspend fun alarmsAfterScan(): List<Pair<String, Long>> {
        fixture.scheduler.scheduleUpcomingReminders()
        return fixture.reminderAlarms().sortedBy { it.second }.map { (id, at) -> fixture.reminderRow(id)!!.eventTitle to at }
    }

    @Test
    fun `a moved event rings at its new time only`() = runTest {
        val event = meeting()
        fixture.database.occurrencesDao().deleteForEvent(event.id)
        fixture.insertOccurrence(event, start + 2 * HOUR)

        assertEquals(listOf("Meeting" to start + 105 * MINUTE), alarmsAfterScan())
    }

    @Test
    fun `a changed reminder replaces the old one`() = runTest {
        val event = meeting()
        fixture.database.eventsDao().update(event.copy(reminders = listOf("-PT30M")))

        assertEquals(listOf("Meeting" to start - 30 * MINUTE), alarmsAfterScan())
    }

    @Test
    fun `a renamed event rings under its new title`() = runTest {
        val event = meeting()
        fixture.database.eventsDao().update(event.copy(title = "Meeting, room 4"))

        assertEquals(listOf("Meeting, room 4" to start - 15 * MINUTE), alarmsAfterScan())
        assertEquals(1, fixture.reminderRowCount())
    }

    @Test
    fun `an occurrence renamed on its own rings once`() = runTest {
        changeOccurrence(meeting()) { it.copy(title = "Meeting, room 4") }

        assertEquals(listOf("Meeting, room 4" to start - 15 * MINUTE), alarmsAfterScan())
    }

    @Test
    fun `a changed occurrence moved once more rings at its new time only`() = runTest {
        val series = meeting()
        val changed = changeOccurrence(series) { it.copy(title = "Meeting, room 4") }
        fixture.scheduler.scheduleUpcomingReminders()
        fixture.database.occurrencesDao().deleteForEvent(series.id)
        fixture.insertOccurrence(series, start + 2 * HOUR, exceptionEventId = changed.id)

        assertEquals(listOf("Meeting, room 4" to start + 105 * MINUTE), alarmsAfterScan())
    }

    @Test
    fun `a cancelled occurrence loses its alarm`() = runTest {
        changeOccurrence(meeting()) { it.copy(status = "CANCELLED") }

        assertEquals(emptyList<Any>(), alarmsAfterScan())
    }

    @Test
    fun `a snooze stays, and so does an alarm of an event that began long ago`() = runTest {
        val snoozed = fixture.insertEvent("Snoozed", now + MINUTE, listOf("-PT15M"))
        val snoozedRow = fixture.insertReminderRow(snoozed, now + MINUTE, "-PT15M", now + 9 * MINUTE, ReminderStatus.SNOOZED)
        fixture.scheduler.scheduleAlarm(snoozedRow, now + 9 * MINUTE)
        // A reminder on the third day of a trip: the scan reads no occurrence that far back.
        val trip = fixture.insertEvent("Trip", now - 2 * DAY, listOf("P2DT1H"))
        val tripRow = fixture.insertReminderRow(trip, now - 2 * DAY, "P2DT1H", now + HOUR)
        fixture.scheduler.scheduleAlarm(tripRow, now + HOUR)

        assertEquals(listOf("Snoozed" to now + 9 * MINUTE, "Trip" to now + HOUR), alarmsAfterScan())
    }

    @Test
    fun `the rows of a muted calendar are kept for the unmute`() = runTest {
        val event = meeting()
        fixture.setMuted(fixture.calendarId, true)

        assertEquals(emptyList<Any>(), alarmsAfterScan())

        assertEquals(ReminderStatus.PENDING, fixture.database.scheduledRemindersDao().getAllForEvent(event.id).single().status)
    }

    @Test
    fun `an alarm that matches its event is left as it is`() = runTest {
        meeting("-PT15M", "-PT1H")
        fixture.insertEvent("Call", now + 10 * MINUTE, listOf("-PT15M"))
        val before = alarmsAfterScan()
        val rows = fixture.armedReminders().keys

        assertEquals(before, alarmsAfterScan())
        assertEquals("the same rows", rows, fixture.armedReminders().keys)
        assertEquals(3, rows.size)
    }
}
