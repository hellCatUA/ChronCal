package org.onekash.kashcal.reminder.scheduler

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.db.entity.Attendee
import org.onekash.kashcal.data.db.entity.Event
import org.onekash.kashcal.data.db.entity.ReminderStatus
import org.onekash.kashcal.reminder.ReminderAlarmFixture
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.DAY
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.HOUR
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.MINUTE
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

/**
 * Tests that an event whose reminders have all passed by the time it reaches the phone still rings:
 * at once when a sync brings it, since the user may not know about it, and at its start when it is
 * saved here (or is all-day: at 9 AM on the day). The window scan gives it the one at its start when
 * neither step ran for it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class PassedReminderTest {

    private lateinit var fixture: ReminderAlarmFixture
    private lateinit var savedZone: TimeZone
    private val now = System.currentTimeMillis()

    @Before
    fun setup() = runTest {
        fixture = ReminderAlarmFixture(ApplicationProvider.getApplicationContext<Context>())
        savedZone = TimeZone.getDefault()
        // Evening on the phone, whatever the hour of the run: this morning's 9 AM has passed.
        phoneClockAt(18)
        fixture.seedCalendar()
    }

    /** Makes the phone's clock show [hour] o'clock and some minutes, whatever the hour of the run. */
    private fun phoneClockAt(hour: Int) {
        val utcHour = ((now % DAY) / HOUR).toInt()
        val offset = (hour - utcHour).let { if (it > 14) it - 24 else if (it < -12) it + 24 else it }
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofHours(offset)))
    }

    @After
    fun tearDown() {
        fixture.close()
        TimeZone.setDefault(savedZone)
    }

    private suspend fun occurrences(event: Event) = fixture.eventReader.getOccurrencesForEventInScheduleWindow(
        event.id, ReminderScheduler.OCCURRENCE_LOOKAHEAD_DAYS, ReminderScheduler.STARTED_LOOKBACK_MS
    )

    /** Runs the reminder step of a save on this phone. */
    private suspend fun saved(event: Event) =
        fixture.scheduler.scheduleRemindersForEvent(event, occurrences(event), calendarColor = -1)

    /** Runs the reminder steps of a sync that brought or changed [event]. */
    private suspend fun synced(event: Event) {
        fixture.scheduler.ringPassedReminders(event, occurrences(event), calendarColor = -1)
        saved(event)
    }

    /** The offset and time of every alarm set, the soonest first. */
    private suspend fun alarms(): List<Pair<String, Long>> =
        fixture.reminderAlarms().sortedBy { it.second }.map { (id, at) -> fixture.reminderRow(id)!!.reminderOffset to at }

    /** Requires a single alarm, within the next minute, and returns its reminder's offset. */
    private suspend fun ringsNow(): String {
        val (offset, at) = alarms().single()
        assertTrue("due in ${at - now} ms", at - now in 0..MINUTE)
        return offset
    }

    private fun tomorrow() = LocalDate.now(ZoneId.systemDefault()).plusDays(1)

    private suspend fun allDayTomorrow(vararg reminders: String) = fixture.insertEvent(
        "Delivery", tomorrow().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), reminders.toList(), isAllDay = true
    )

    // ==================== Brought by a sync ====================

    @Test
    fun `an event synced after its reminder time rings at once, and only once`() = runTest {
        synced(fixture.insertEvent("Call", now + 10 * MINUTE, listOf("-PT15M")))

        assertEquals("-PT15M", ringsNow())
        assertEquals(1, fixture.reminderRowCount())
    }

    @Test
    fun `several passed reminders ring once, as the latest`() = runTest {
        synced(fixture.insertEvent("Call", now + 5 * MINUTE, listOf("-PT15M", "-PT1H", "-PT10M")))

        assertEquals("-PT10M", ringsNow())
        assertEquals(1, fixture.reminderRowCount())
    }

    @Test
    fun `an all-day event synced in the evening rings the next morning, not at once`() = runTest {
        synced(allDayTomorrow("-PT15H"))

        val nineAm = tomorrow().atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(listOf("PT9H" to nineAm), alarms())
    }

    @Test
    fun `a reminder over a day late waits for the start`() = runTest {
        val start = now + 3 * DAY
        synced(fixture.insertEvent("Trip", start, listOf("-P7D")))

        assertEquals(listOf("PT0M" to start), alarms())
    }

    @Test
    fun `an event synced at night rings at once only when it is about to start`() = runTest {
        // "A day before" passed in the evening; ringing at 3 AM would wake the user for a lunch.
        phoneClockAt(3)
        val lunch = now + 10 * HOUR
        val flight = now + 2 * HOUR
        synced(fixture.insertEvent("Lunch", lunch, listOf("-P1D")))
        assertEquals(listOf("PT0M" to lunch), alarms())
        fixture.clearAlarms()

        synced(fixture.insertEvent("Flight", flight, listOf("-PT4H")))

        assertEquals("-PT4H", ringsNow())
    }

    @Test
    fun `an event synced by day rings at once even when it starts tomorrow`() = runTest {
        synced(fixture.insertEvent("Lunch", now + 18 * HOUR, listOf("-P1D")))

        assertEquals("-P1D", ringsNow())
    }

    @Test
    fun `an event moved elsewhere to the next few minutes rings at once`() = runTest {
        // The row belongs to its old time.
        val event = fixture.insertEvent("Call", now + 10 * MINUTE, listOf("-PT15M"))
        fixture.insertReminderRow(event, now + 2 * HOUR, "-PT15M", now + 105 * MINUTE)

        fixture.scheduler.reconcileRemindersForEvent(event)
        synced(event)

        assertEquals("-PT15M", ringsNow())
    }

    // ==================== Saved on this phone ====================

    @Test
    fun `an event saved sooner than its reminder rings at its start`() = runTest {
        val start = now + 10 * MINUTE
        saved(fixture.insertEvent("Call", start, listOf("-PT15M", "-PT1H")))

        assertEquals(listOf("PT0M" to start), alarms())
        assertEquals(1, fixture.reminderRowCount())
    }

    @Test
    fun `an all-day event for tomorrow saved after 9 AM rings at 9 AM on the day`() = runTest {
        // The default all-day reminder is 9 AM the day before.
        saved(allDayTomorrow("-PT15H"))

        val nineAm = tomorrow().atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(listOf("PT9H" to nineAm), alarms())
    }

    @Test
    fun `each occurrence whose reminder has passed rings at its start`() = runTest {
        val start = now + 10 * MINUTE
        val event = fixture.insertEvent("Standup", start, listOf("-PT15M"))
        fixture.insertOccurrence(event, start + DAY)

        saved(event)

        assertEquals(listOf("PT0M" to start, "-PT15M" to start + DAY - 15 * MINUTE), alarms())
    }

    // ==================== Found by the scan ====================

    @Test
    fun `an event stored by a sync that was cut off rings at its start`() = runTest {
        // Its reminder time passed before the next run, which sees nothing new.
        val start = now + 10 * MINUTE
        fixture.insertEvent("Call", start, listOf("-PT15M"))

        fixture.scheduler.scheduleUpcomingReminders()
        fixture.scheduler.scheduleUpcomingReminders()

        assertEquals(listOf("PT0M" to start), alarms())
        assertEquals(1, fixture.reminderRowCount())
    }

    @Test
    fun `an all-day event for tomorrow found in the evening rings at 9 AM on the day`() = runTest {
        allDayTomorrow("-PT15H")

        fixture.scheduler.scheduleUpcomingReminders()

        val nineAm = tomorrow().atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(listOf("PT9H" to nineAm), alarms())
    }

    @Test
    fun `an all-day event of today found before 9 AM rings at 9 AM`() = runTest {
        // Stored at UTC midnight, it started hours ago.
        phoneClockAt(8)
        val today = LocalDate.now(ZoneId.systemDefault())
        fixture.insertEvent("Delivery", today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), listOf("-PT15H"), isAllDay = true)

        fixture.scheduler.scheduleUpcomingReminders()

        val nineAm = today.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(listOf("PT9H" to nineAm), alarms())
    }

    @Test
    fun `a reminder longer than the event was known rings at the start`() = runTest {
        // "Two weeks before", for an event added ten days ahead: past the window alarms are set in.
        val event = fixture.insertEvent("Trip", now + 10 * DAY, listOf("-P14D"))
        saved(event)
        fixture.scheduler.scheduleUpcomingReminders()
        assertEquals(emptyList<Any>(), alarms())

        // A few days on, seen here as the same event closer by.
        val start = now + 5 * DAY
        fixture.database.occurrencesDao().deleteForEvent(event.id)
        fixture.insertOccurrence(event, start)
        fixture.scheduler.scheduleUpcomingReminders()

        assertEquals(listOf("PT0M" to start), alarms())
    }

    @Test
    fun `a reminder that rang weeks before doesn't ring at the start too`() = runTest {
        val start = now + 5 * DAY
        val event = fixture.insertEvent("Trip", start, listOf("-P14D"))
        fixture.insertReminderRow(event, start, "-P14D", now - 9 * DAY, ReminderStatus.FIRED)

        fixture.scheduler.cleanupOldReminders()
        saved(event)
        fixture.scheduler.scheduleUpcomingReminders()

        assertEquals(emptyList<Any>(), alarms())
    }

    @Test
    fun `an occurrence moved close rings at its start by its series' reminder`() = runTest {
        // Its own VEVENT carries no alarm, so it has no reminders of its own.
        val start = now + 10 * MINUTE
        val (_, changed) = seriesWithChange(start, reminders = null)

        fixture.scheduler.scheduleUpcomingReminders()

        assertEquals(listOf("PT0M" to start), alarms().filter { it.first == "PT0M" })
        val rowId = fixture.armedReminders().keys.single { fixture.reminderRow(it)?.reminderOffset == "PT0M" }
        assertEquals(changed.id, fixture.reminderRow(rowId)?.eventId)
        assertEquals("Standup moved", fixture.reminderRow(rowId)?.eventTitle)
    }

    // ==================== Nothing extra ====================

    @Test
    fun `a passed reminder stays silent while another is ahead`() = runTest {
        val start = now + 30 * MINUTE
        synced(fixture.insertEvent("Call", start, listOf("-PT1H", "-PT10M")))

        assertEquals(listOf("-PT10M" to start - 10 * MINUTE), alarms())
    }

    @Test
    fun `an event weeks ahead doesn't ring before its time`() = runTest {
        // Its reminder is due past the window alarms are set in, so it has no row yet.
        synced(fixture.insertEvent("Exam", now + 20 * DAY, listOf("-P1D")))

        assertEquals(emptyList<Any>(), alarms())
        assertEquals(0, fixture.reminderRowCount())
    }

    @Test
    fun `an event that has started doesn't ring`() = runTest {
        synced(fixture.insertEvent("Under way", now - 5 * MINUTE, listOf("-PT15M")))
        fixture.scheduler.scheduleUpcomingReminders()

        assertEquals(emptyList<Any>(), alarms())
        assertEquals(0, fixture.reminderRowCount())
    }

    @Test
    fun `an event that has rung doesn't ring again when it is edited`() = runTest {
        val event = fixture.insertEvent("Call", now + 10 * MINUTE, listOf("-PT15M"))
        synced(event)
        val rowId = fixture.armedReminders().keys.single()
        fixture.clearAlarms() // spent once it has rung
        fixture.scheduler.markAsFired(rowId)

        fixture.scheduler.reconcileRemindersForEvent(event.copy(title = "Call, room 4"))
        synced(event.copy(title = "Call, room 4"))
        fixture.scheduler.scheduleUpcomingReminders()

        assertEquals(emptyList<Any>(), alarms())
        assertEquals(1, fixture.reminderRowCount())
    }

    @Test
    fun `a reminder that rang at the start stays on screen when the event is renamed`() = runTest {
        val start = now - MINUTE
        val event = fixture.insertEvent("Call", start, listOf("-PT15M"))
        val rowId = fixture.insertReminderRow(event, start, "PT0M", start, ReminderStatus.FIRED)

        fixture.scheduler.reconcileRemindersForEvent(event.copy(title = "Call, room 4"))

        verify(exactly = 0) { fixture.channels.cancelForReminder(rowId) }
        assertEquals("Call, room 4", fixture.reminderRow(rowId)?.eventTitle)
    }

    @Test
    fun `a dismissed reminder doesn't come back when the event is edited`() = runTest {
        val start = now + 10 * MINUTE
        val event = fixture.insertEvent("Call", start, listOf("-PT15M"))
        fixture.insertReminderRow(event, start, "-PT15M", start - 15 * MINUTE, ReminderStatus.DISMISSED)

        synced(event.copy(title = "Call, room 4"))

        assertEquals(emptyList<Any>(), alarms())
    }

    @Test
    fun `a changed occurrence is left to its own reminders when its series is saved`() = runTest {
        val (series, _) = seriesWithChange(now + 10 * MINUTE, reminders = listOf("-PT5M"))

        synced(series)

        assertEquals(emptyList<Any>(), alarms())
    }

    /** A weekly series and its occurrence moved to [start], an event with [reminders] of its own. */
    private suspend fun seriesWithChange(start: Long, reminders: List<String>?): Pair<Event, Event> {
        val series = fixture.insertEvent("Standup", start - 7 * DAY, listOf("-PT15M"))
        val changed = series.copy(
            id = 0, title = "Standup moved", originalEventId = series.id, originalInstanceTime = start - HOUR,
            startTs = start, endTs = start + HOUR, reminders = reminders, alarmCount = reminders.orEmpty().size
        ).let { it.copy(id = fixture.database.eventsDao().insert(it)) }
        fixture.insertOccurrence(series, start, exceptionEventId = changed.id)
        return series to changed
    }

    @Test
    fun `an occurrence that rang doesn't ring again when the organizer renames it`() = runTest {
        // It rang under its series; the change arrives as an event of its own.
        val start = now + 10 * MINUTE
        val series = fixture.insertEvent("Standup", start, listOf("-PT15M"))
        fixture.insertReminderRow(series, start, "-PT15M", start - 15 * MINUTE, ReminderStatus.FIRED)
        val changed = series.copy(id = 0, title = "Standup, room 4", originalEventId = series.id, originalInstanceTime = start)
            .let { it.copy(id = fixture.database.eventsDao().insert(it)) }
        fixture.database.occurrencesDao().deleteForEvent(series.id)
        fixture.insertOccurrence(series, start, exceptionEventId = changed.id)
        val occurrence = listOf(fixture.eventReader.getOccurrenceByExceptionEventId(changed.id)!!)

        fixture.scheduler.ringPassedReminders(changed, occurrence, calendarColor = -1)
        fixture.scheduler.scheduleRemindersForEvent(changed, occurrence, calendarColor = -1)

        assertEquals(emptyList<Any>(), alarms())
    }

    @Test
    fun `a muted calendar stays silent`() = runTest {
        fixture.setMuted(fixture.calendarId, true)

        synced(fixture.insertEvent("Call", now + 10 * MINUTE, listOf("-PT15M")))
        fixture.scheduler.scheduleUpcomingReminders()

        assertEquals(emptyList<Any>(), alarms())
    }

    @Test
    fun `a cancelled event loses its alarm, and gets it back when it is restored`() = runTest {
        val start = now + 3 * HOUR
        val event = fixture.insertEvent("Call", start, listOf("-PT15M"))
        saved(event)
        assertEquals(1, alarms().size)

        val cancelled = event.copy(status = "CANCELLED")
        fixture.database.eventsDao().update(cancelled)
        fixture.scheduler.reconcileRemindersForEvent(cancelled)
        synced(cancelled)
        fixture.scheduler.scheduleUpcomingReminders()
        assertEquals(emptyList<Any>(), alarms())

        fixture.database.eventsDao().update(event)
        synced(event)
        assertEquals(listOf("-PT15M" to start - 15 * MINUTE), alarms())
    }

    @Test
    fun `a cancelled event about to start doesn't ring`() = runTest {
        val event = fixture.insertEvent("Call", now + 10 * MINUTE, listOf("-PT15M"))

        synced(event.copy(status = "CANCELLED"))

        assertEquals(emptyList<Any>(), alarms())
    }

    @Test
    fun `an event the user declined stays silent, one a guest declined rings`() = runTest {
        val event = fixture.insertEvent("Call", now + 10 * MINUTE, listOf("-PT15M"))
        // The fixture's account is self@example.test.
        fixture.database.attendeesDao().replaceForEvent(event.id, listOf(declined(event, "mailto:self@example.test")))
        synced(event)
        fixture.scheduler.scheduleUpcomingReminders()
        // Whatever armed it, the last check before the notification stops it too.
        assertFalse(fixture.scheduler.shouldFireReminder(event.id))
        assertEquals(emptyList<Any>(), alarms())

        fixture.database.attendeesDao().replaceForEvent(event.id, listOf(declined(event, "mailto:guest@example.test")))
        synced(event)

        assertEquals("-PT15M", ringsNow())
    }

    private fun declined(event: Event, address: String) =
        Attendee(eventId = event.id, address = address, partstat = "DECLINED")
}
