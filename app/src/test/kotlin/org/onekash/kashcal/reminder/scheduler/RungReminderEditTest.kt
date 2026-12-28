package org.onekash.kashcal.reminder.scheduler

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.db.entity.Event
import org.onekash.kashcal.data.db.entity.ReminderStatus
import org.onekash.kashcal.domain.coordinator.EventCoordinator
import org.onekash.kashcal.domain.generator.OccurrenceGenerator
import org.onekash.kashcal.domain.initializer.LocalCalendarInitializer
import org.onekash.kashcal.domain.writer.EventWriter
import org.onekash.kashcal.reminder.ReminderAlarmFixture
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.DAY
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.HOUR
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.MINUTE
import org.onekash.kashcal.testutil.TestDataStoreFactory
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests that editing one date of a series, or it and the following ones, doesn't ring it again. Such
 * an edit puts another event in the occurrence's place; without the reminder rows of the old one it
 * would look like an event whose reminder time passed unrung, which rings at its start
 * ([PassedReminder]).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class RungReminderEditTest {

    private lateinit var fixture: ReminderAlarmFixture
    private lateinit var writer: EventWriter
    private lateinit var coordinator: EventCoordinator
    private val now = System.currentTimeMillis() / MINUTE * MINUTE

    /** A weekly meeting ten minutes from now: its 15-minute reminder was due five minutes ago. */
    private val start = now + 10 * MINUTE

    @Before
    fun setup() = runBlocking {
        fixture = ReminderAlarmFixture(ApplicationProvider.getApplicationContext<Context>())
        fixture.seedCalendar()
        val db = fixture.database
        val generator = OccurrenceGenerator(db, db.occurrencesDao(), db.eventsDao(), TestDataStoreFactory.createDefault())
        writer = EventWriter(db, generator)
        coordinator = EventCoordinator(
            eventWriter = writer,
            eventReader = fixture.eventReader,
            occurrenceGenerator = generator,
            localCalendarInitializer = LocalCalendarInitializer(db),
            icsSubscriptionRepository = mockk(),
            contactBirthdayRepository = mockk(),
            contactAnniversaryRepository = mockk(),
            accountRepository = mockk(relaxed = true),
            syncScheduler = mockk(relaxed = true),
            reminderScheduler = fixture.scheduler,
            widgetUpdateManager = mockk(relaxed = true),
            inviteNotifier = mockk(relaxed = true),
            icsRefreshScheduleReconciler = mockk(relaxed = true),
            dataStore = TestDataStoreFactory.createDefault()
        )
    }

    @After
    fun tearDown() = fixture.close()

    /** Stores the meeting, first held [weeksAgo] weeks before [start], with the reminder of [start] in [status]. */
    private suspend fun meeting(status: ReminderStatus, weeksAgo: Int = 1, due: Long = start - 15 * MINUTE): Event {
        val first = start - weeksAgo * 7 * DAY
        val event = writer.createEvent(
            Event(
                uid = "", calendarId = fixture.calendarId, title = "Meeting", startTs = first, endTs = first + HOUR,
                timezone = "UTC", rrule = "FREQ=WEEKLY", reminders = listOf("-PT15M"), dtstamp = 0L
            ),
            isLocal = true
        )
        val rowId = fixture.insertReminderRow(event, start, "-PT15M", due, status)
        if (status == ReminderStatus.SNOOZED) fixture.scheduler.scheduleAlarm(rowId, due)
        return event
    }

    /** The title, offset and time of every alarm set for [start], or for another time than the reminder's own. */
    private suspend fun alarmsForToday(): List<Triple<String, String, Long>> = fixture.reminderAlarms().mapNotNull { (id, at) ->
        val row = fixture.reminderRow(id)!!
        if (row.occurrenceTime < start + DAY) Triple(row.eventTitle, row.reminderOffset, at) else null
    }

    private suspend fun editThisDate(event: Event, changes: (Event) -> Event) =
        coordinator.editSingleOccurrence(event.id, start, changes = changes)

    private suspend fun editFromThisDate(event: Event, changes: (Event) -> Event) =
        coordinator.editThisAndFuture(event.id, start) { changes(it).copy(startTs = start, endTs = start + HOUR) }

    @Test
    fun `an edit of one date after its reminder rang or was dismissed is silent`() = runBlocking {
        for (status in listOf(ReminderStatus.FIRED, ReminderStatus.DISMISSED)) {
            editThisDate(meeting(status)) { it.copy(description = "Bring the report") }

            assertEquals(status.name, emptyList<Any>(), alarmsForToday())
        }
    }

    @Test
    fun `an edit of this and the following dates after the reminder rang or was dismissed is silent`() = runBlocking {
        for (status in listOf(ReminderStatus.FIRED, ReminderStatus.DISMISSED)) {
            val changed = editFromThisDate(meeting(status)) { it.copy(description = "Bring the report") }

            assertEquals(status.name, emptyList<Any>(), alarmsForToday())
            // The rest of the new series does ring.
            assertEquals(1, fixture.database.scheduledRemindersDao().getAllForEvent(changed.id).count { it.status == status })
        }
    }

    @Test
    fun `an edit of the whole series through its first date is silent`() = runBlocking {
        val event = meeting(ReminderStatus.DISMISSED, weeksAgo = 0)

        val changed = editFromThisDate(event) { it.copy(description = "Bring the report") }

        assertEquals("edited in place", event.id, changed.id)
        assertEquals(emptyList<Any>(), alarmsForToday())
    }

    @Test
    fun `a snoozed reminder of an edited date still rings, with the new title`() = runBlocking {
        val until = now + 7 * MINUTE
        editThisDate(meeting(ReminderStatus.SNOOZED, due = until)) { it.copy(title = "Meeting, room 4") }

        assertEquals(listOf(Triple("Meeting, room 4", "-PT15M", until)), alarmsForToday())
    }

    @Test
    fun `a snoozed reminder survives an edit of this and the following dates`() = runBlocking {
        val until = now + 7 * MINUTE
        editFromThisDate(meeting(ReminderStatus.SNOOZED, due = until)) { it.copy(title = "Meeting, room 4") }

        assertEquals(listOf(Triple("Meeting, room 4", "-PT15M", until)), alarmsForToday())
    }

    @Test
    fun `an edited date rings for its new time`() = runBlocking {
        // It rang for 14:00 and is now at 16:00.
        val later = start + 2 * HOUR
        editThisDate(meeting(ReminderStatus.FIRED)) { it.copy(startTs = later, endTs = later + HOUR) }

        assertEquals(listOf(Triple("Meeting", "-PT15M", later - 15 * MINUTE)), alarmsForToday())
    }

    // ==================== One date's own reminder ====================

    private val later = start + 3 * HOUR

    /** Stores a weekly meeting held three hours after [start] today, with its alarms set. */
    private suspend fun laterMeeting(): Event {
        val event = writer.createEvent(
            Event(
                uid = "", calendarId = fixture.calendarId, title = "Meeting", startTs = later - 7 * DAY, endTs = later + HOUR - 7 * DAY,
                timezone = "UTC", rrule = "FREQ=WEEKLY", reminders = listOf("-PT15M"), dtstamp = 0L
            ),
            isLocal = true
        )
        fixture.scheduler.scheduleUpcomingReminders()
        assertEquals(1, alarmsForToday().size)
        return event
    }

    /** Requires exactly [expected] for today after "All events" is saved with a note, and after the next sync's scan. */
    private suspend fun assertUnchangedByTheSeries(event: Event, vararg expected: Triple<String, String, Long>) {
        coordinator.updateEvent(fixture.eventReader.getEventById(event.id)!!.copy(description = "Note"))
        assertEquals("after the save", expected.toList(), alarmsForToday())
        fixture.scheduler.scheduleUpcomingReminders()
        assertEquals("after the scan", expected.toList(), alarmsForToday())
    }

    @Test
    fun `a waiting reminder gives way to the edited date's own, for good`() = runBlocking {
        val event = laterMeeting()

        coordinator.editSingleOccurrence(event.id, later) { it.copy(title = "Meeting, room 4", reminders = listOf("-PT1H")) }
        assertEquals(listOf(Triple("Meeting, room 4", "-PT1H", later - HOUR)), alarmsForToday())

        assertUnchangedByTheSeries(event, Triple("Meeting, room 4", "-PT1H", later - HOUR))
    }

    @Test
    fun `a reminder removed from one date stays removed`() = runBlocking {
        val event = laterMeeting()

        // The form saves no reminder as null.
        val changed = coordinator.editSingleOccurrence(event.id, later) { it.copy(reminders = null) }
        assertUnchangedByTheSeries(event)

        // Another edit of that date, which the form builds from the series again.
        coordinator.editSingleOccurrence(event.id, later) { it.copy(title = "Meeting, room 4", reminders = null) }
        fixture.scheduler.scheduleUpcomingReminders()
        assertEquals(emptyList<Any>(), alarmsForToday())

        coordinator.editSingleOccurrence(event.id, later) { it.copy(title = "Meeting, room 4", reminders = listOf("-PT30M")) }
        assertEquals(listOf(Triple("Meeting, room 4", "-PT30M", later - 30 * MINUTE)), alarmsForToday())
        assertEquals(changed.id, fixture.database.scheduledRemindersDao().getById(fixture.armedReminders().keys.first())?.eventId)
    }

    @Test
    fun `a date that rings by its series still does after it is dragged`() = runBlocking {
        // An organizer's change comes without the user's alarm; the drag passes that date's own row.
        val event = laterMeeting()
        val changed = coordinator.editSingleOccurrence(event.id, later) { it.copy(title = "Meeting, room 4") }
        fixture.database.eventsDao().update(changed.copy(reminders = null, alarmCount = 0))
        val dragged = later + 30 * MINUTE

        coordinator.editSingleOccurrence(event.id, later) {
            changed.copy(reminders = null, alarmCount = 0, startTs = dragged, endTs = dragged + HOUR)
        }
        fixture.scheduler.scheduleUpcomingReminders()

        assertEquals(listOf(Triple("Meeting, room 4", "-PT15M", dragged - 15 * MINUTE)), alarmsForToday())
    }

    @Test
    fun `a reminder switched off for one date of an invitation stays off`() = runBlocking {
        val event = laterMeeting()
        val changed = coordinator.editSingleOccurrence(event.id, later) { it.copy(title = "Meeting, room 4") }

        coordinator.saveAttendeeReminders(changed.id, emptyList())
        assertUnchangedByTheSeries(event)

        coordinator.saveAttendeeReminders(changed.id, listOf(30))
        assertEquals(listOf(Triple("Meeting, room 4", "-PT30M", later - 30 * MINUTE)), alarmsForToday())
    }
}
