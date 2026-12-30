package org.onekash.kashcal.reminder.scheduler

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.db.entity.Event
import org.onekash.kashcal.data.db.entity.Occurrence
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
 * Tests that a reminder that came due while nothing could ring it (the phone off, restarting or not
 * yet unlocked, the app stopped) rings at the next start, while its event isn't over.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class MissedRemindersTest {

    private lateinit var fixture: ReminderAlarmFixture
    private lateinit var missed: MissedReminders
    private lateinit var savedZone: TimeZone
    private val now = System.currentTimeMillis()

    @Before
    fun setup() = runTest {
        fixture = ReminderAlarmFixture(ApplicationProvider.getApplicationContext<Context>())
        savedZone = TimeZone.getDefault()
        // Early evening on the phone, whatever the hour of the run, and west of Greenwich when the
        // run allows it: an all-day event's stored end, UTC midnight, is then already past.
        val utcHour = ((now % DAY) / HOUR).toInt()
        val offset = (18 - utcHour).let { if (it > 11) it - 24 else it }
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofHours(offset)))
        fixture.seedCalendar()
        missed = MissedReminders(
            fixture.scheduler, fixture.database.scheduledRemindersDao(), fixture.eventReader,
            fixture.database.occurrencesDao()
        )
    }

    @After
    fun tearDown() {
        fixture.close()
        TimeZone.setDefault(savedZone)
    }

    /** Stores an event with a reminder [offset] whose alarm is gone, and returns the reminder's id. */
    private suspend fun lost(
        start: Long, end: Long = start + HOUR, offset: String = "-PT15M", due: Long = start - 15 * MINUTE,
        status: ReminderStatus = ReminderStatus.PENDING, isAllDay: Boolean = false
    ): Long {
        val event = event("Event at $start", start, end, isAllDay, offset)
        return fixture.insertReminderRow(event, start, offset, due, status)
    }

    private suspend fun event(title: String, start: Long, end: Long, isAllDay: Boolean, vararg offsets: String): Event {
        val event = Event(
            uid = "$title@kashcal.test", calendarId = fixture.calendarId, title = title, startTs = start, endTs = end,
            dtstamp = 0L, isAllDay = isAllDay, reminders = offsets.toList(), alarmCount = offsets.size
        )
        val saved = event.copy(id = fixture.database.eventsDao().insert(event))
        fixture.database.occurrencesDao().insert(
            Occurrence(
                eventId = saved.id, calendarId = saved.calendarId, startTs = start, endTs = end,
                startDay = 20260101, endDay = 20260101
            )
        )
        return saved
    }

    /** Requires alarms for exactly [ids], all within the next minute. */
    private fun assertRing(vararg ids: Long) {
        val armed = fixture.armedReminders()
        assertEquals(ids.toSet(), armed.keys)
        assertTrue("due in ${armed.values.map { it - now }} ms", armed.values.all { it - now in 0..MINUTE })
    }

    @Test
    fun `a reminder missed before its event starts rings`() = runTest {
        val id = lost(start = now + 10 * MINUTE)

        missed.ring()

        assertRing(id)
    }

    @Test
    fun `a reminder of an event under way rings`() = runTest {
        val id = lost(start = now - 20 * MINUTE)

        missed.ring()

        assertRing(id)
    }

    @Test
    fun `a reminder of an event that is over stays silent`() = runTest {
        lost(start = now - 2 * HOUR)

        missed.ring()

        assertRing()
    }

    @Test
    fun `today's all-day event is not over in the evening`() = runTest {
        val today = LocalDate.now(ZoneId.systemDefault()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val id = lost(today, end = today + DAY - 1, offset = "PT9H", due = now - 9 * HOUR, isAllDay = true)

        missed.ring()

        assertRing(id)
    }

    @Test
    fun `yesterday's all-day event is over`() = runTest {
        val yesterday = LocalDate.now(ZoneId.systemDefault()).minusDays(1)
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        lost(yesterday, end = yesterday + DAY - 1, offset = "PT23H", due = now - 19 * HOUR, isAllDay = true)

        missed.ring()

        assertRing()
    }

    @Test
    fun `a snoozed reminder rings even when the event is over`() = runTest {
        // The user asked for this one.
        val id = lost(start = now - 2 * HOUR, due = now - 5 * MINUTE, status = ReminderStatus.SNOOZED)

        missed.ring()

        assertRing(id)
    }

    @Test
    fun `a reminder missed days ago rings while its event is ahead`() = runTest {
        // Off for the weekend, with "a week before" due on Saturday.
        val id = lost(start = now + 5 * DAY, offset = "-P7D", due = now - 2 * DAY)

        missed.ring()

        assertRing(id)
    }

    @Test
    fun `a reminder no longer of use is deleted after a day`() = runTest {
        val old = lost(start = now - 2 * DAY, due = now - 2 * DAY)
        val oldSnooze = lost(start = now - 3 * DAY, due = now - 2 * DAY, status = ReminderStatus.SNOOZED)
        // Its own alarm, an hour after the end, may be ringing it right now.
        val afterTheEnd = lost(start = now - 3 * HOUR, offset = "PT3H", due = now - 100)

        missed.ring()

        assertRing()
        assertEquals(listOf(null, null), listOf(fixture.reminderRow(old), fixture.reminderRow(oldSnooze)))
        assertEquals(ReminderStatus.PENDING, fixture.reminderRow(afterTheEnd)?.status)
    }

    @Test
    fun `two missed reminders of one event ring once, as the latest`() = runTest {
        val start = now + 5 * MINUTE
        val event = event("Call", start, start + HOUR, false, "-PT1H", "-PT15M")
        val first = fixture.insertReminderRow(event, start, "-PT1H", start - HOUR)
        val second = fixture.insertReminderRow(event, start, "-PT15M", start - 15 * MINUTE)

        missed.ring()

        assertRing(second)
        assertEquals("not left for the next start", ReminderStatus.FIRED, fixture.reminderRow(first)?.status)
    }

    @Test
    fun `reminders that rang or were dismissed stay silent`() = runTest {
        lost(start = now + 10 * MINUTE, status = ReminderStatus.FIRED)
        lost(start = now + 11 * MINUTE, due = now - 4 * MINUTE, status = ReminderStatus.DISMISSED)

        missed.ring()

        assertRing()
    }

    @Test
    fun `a cancelled or moved occurrence stays silent`() = runTest {
        val start = now + 10 * MINUTE
        val cancelled = event("Cancelled", start, start + HOUR, false, "-PT15M")
        fixture.insertReminderRow(cancelled, start, "-PT15M", start - 15 * MINUTE)
        fixture.database.occurrencesDao().markCancelled(cancelled.id, start)
        val moved = event("Moved", start + DAY, start + DAY + HOUR, false, "-PT15M")
        fixture.insertReminderRow(moved, start, "-PT15M", start - 15 * MINUTE)

        missed.ring()

        assertRing()
    }

    @Test
    fun `a cancelled event stays silent`() = runTest {
        val start = now + 10 * MINUTE
        val event = event("Cancelled", start, start + HOUR, false, "-PT15M")
        fixture.database.eventsDao().update(event.copy(status = "CANCELLED"))
        fixture.insertReminderRow(event, start, "-PT15M", start - 15 * MINUTE)

        missed.ring()

        assertRing()
    }

    @Test
    fun `a reminder still ahead is left to its own alarm`() = runTest {
        lost(start = now + 3 * HOUR, due = now + 165 * MINUTE)

        missed.ring()

        assertRing()
    }

    @Test
    fun `a reminder being shown right now rings once`() = runTest {
        // Its own alarm started the process: the catch-up arms it while the receiver posts it.
        val id = lost(start = now + 15 * MINUTE - 1_000, due = now - 1_000)
        missed.ring()
        assertRing(id)

        fixture.scheduler.markAsFired(id)

        assertRing()
    }

    @Test
    fun `an all-day reminder rings once when the phone moved east past its time`() = runTest {
        // 9 AM the day before: set for 9 AM in the old zone, already past 9 AM in the new one, 16
        // hours east. Zones end at +18, so it starts from an evening no further east than +2.
        val utcHour = ((now % DAY) / HOUR).toInt()
        val offset = (2 downTo -18).first { Math.floorMod(utcHour + it, 24) >= 18 }
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofHours(offset)))
        val day = LocalDate.now(ZoneId.systemDefault()).plusDays(2)
        val start = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val event = event("Delivery", start, start + DAY - 1, true, "-PT15H")
        val due = day.minusDays(1).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val id = fixture.insertReminderRow(event, start, "-PT15H", due)
        fixture.scheduler.scheduleAlarm(id, due)
        assertTrue("still ahead here", due - now in HOUR..23 * HOUR)

        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofHours(offset + 16)))
        fixture.scheduler.rescheduleAllPending()
        missed.ring()

        assertRing(id)
        assertEquals("the alarm of the old zone is gone", 1, fixture.reminderAlarms().size)
    }

    @Test
    fun `a snooze set while the reminder is being shown is kept`() = runTest {
        // Shown at 14:45 and snoozed at once, before the receiver got to mark it shown.
        val id = lost(start = now + 15 * MINUTE - 1_000, due = now - 1_000)
        missed.ring()
        fixture.scheduler.snoozeReminder(id, snoozeDurationMinutes = 15)

        fixture.scheduler.markAsFired(id)

        val (alarmId, at) = fixture.reminderAlarms().single()
        assertEquals(id, alarmId)
        assertTrue("due in ${at - now} ms", at - now > 14 * MINUTE)
    }

    @Test
    fun `a changed occurrence rings under its own id`() = runTest {
        val start = now + 10 * MINUTE
        val master = event("Standup", start - 7 * DAY, start - 7 * DAY + HOUR, false, "-PT15M")
        val changed = master.copy(
            id = 0, title = "Standup moved", originalEventId = master.id, originalInstanceTime = start - HOUR,
            startTs = start, endTs = start + HOUR
        ).let { it.copy(id = fixture.database.eventsDao().insert(it)) }
        fixture.insertOccurrence(master, start, exceptionEventId = changed.id)
        val id = fixture.insertReminderRow(changed, start, "-PT15M", start - 15 * MINUTE)

        missed.ring()

        assertRing(id)
    }
}
