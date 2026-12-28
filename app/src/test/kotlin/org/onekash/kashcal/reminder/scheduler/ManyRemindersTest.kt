package org.onekash.kashcal.reminder.scheduler

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.db.EventIcsStore
import org.onekash.kashcal.data.db.entity.Event
import org.onekash.kashcal.data.db.entity.SyncStatus
import org.onekash.kashcal.reminder.ReminderAlarmFixture
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.HOUR
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.MINUTE
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests that an event the server gave four or more alarms rings by the reminders the user sees and
 * edits. The stored ICS still holds the old ones until the edit is sent, so it is read only for the
 * alarms past the five a row can hold.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class ManyRemindersTest {

    private lateinit var fixture: ReminderAlarmFixture
    private val start = System.currentTimeMillis() + 5 * HOUR

    @Before
    fun setup() = runTest {
        fixture = ReminderAlarmFixture(ApplicationProvider.getApplicationContext<Context>())
        fixture.seedCalendar()
    }

    @After
    fun tearDown() = fixture.close()

    /** An event as a pull stores one with [alarms], minutes before the start: five on the row, all in the text. */
    private suspend fun pulled(vararg alarms: Int): Event {
        val event = fixture.insertEvent("Exam", start, alarms.sorted().take(5).map { "-PT${it}M" }).copy(alarmCount = alarms.size)
        fixture.database.eventsDao().update(event)
        val text = "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//t//EN\r\nBEGIN:VEVENT\r\nUID:${event.uid}\r\n" +
            "DTSTAMP:20260101T000000Z\r\nDTSTART:20300101T100000Z\r\nSUMMARY:Exam\r\n" +
            alarms.joinToString("") { "BEGIN:VALARM\r\nACTION:DISPLAY\r\nTRIGGER:-PT${it}M\r\nEND:VALARM\r\n" } +
            "END:VEVENT\r\nEND:VCALENDAR\r\n"
        EventIcsStore(fixture.database).write(event.id, text)
        return event
    }

    /** Stores [edited] and runs the reminder step of a save. */
    private suspend fun save(edited: Event) {
        fixture.database.eventsDao().update(edited)
        fixture.scheduler.reconcileRemindersForEvent(edited)
        fixture.scheduler.scheduleRemindersForEvent(
            edited,
            fixture.eventReader.getOccurrencesForEventInScheduleWindow(
                edited.id, ReminderScheduler.OCCURRENCE_LOOKAHEAD_DAYS, ReminderScheduler.STARTED_LOOKBACK_MS
            ),
            calendarColor = -1
        )
    }

    private fun minutesBefore() = fixture.armedReminders().values.map { (start - it) / MINUTE }.sorted()

    @Test
    fun `reminders changed on an event with four alarms ring at once, before the change is sent`() = runTest {
        val event = pulled(10, 20, 30, 40)
        fixture.scheduler.scheduleUpcomingReminders()

        save(event.copy(reminders = listOf("-PT2H"), syncStatus = SyncStatus.PENDING_UPDATE))

        assertEquals(listOf(120L), minutesBefore())
    }

    @Test
    fun `reminders changed on an event with six alarms ring at once, before the change is sent`() = runTest {
        val event = pulled(10, 20, 30, 40, 50, 60)
        fixture.scheduler.scheduleUpcomingReminders()

        save(event.copy(reminders = listOf("-PT2H"), syncStatus = SyncStatus.PENDING_UPDATE))

        assertEquals(listOf(120L), minutesBefore())
    }

    @Test
    fun `four own reminders on an invitation ring, not the invitation's`() = runTest {
        val event = pulled(5)

        save(event.copy(reminders = listOf("-PT10M", "-PT20M", "-PT30M", "-PT40M"), alarmCount = 4))

        assertEquals(listOf(10L, 20L, 30L, 40L), minutesBefore())
    }

    @Test
    fun `every alarm of an unchanged event with six rings`() = runTest {
        pulled(10, 20, 30, 40, 50, 60)

        fixture.scheduler.scheduleUpcomingReminders()

        assertEquals(listOf(10L, 20L, 30L, 40L, 50L, 60L), minutesBefore())
    }
}
