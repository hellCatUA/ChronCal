package org.onekash.kashcal.reminder.scheduler

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dagger.Lazy
import io.mockk.coEvery
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.db.entity.ReminderStatus
import org.onekash.kashcal.reminder.ReminderAlarmFixture
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.DAY
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.HOUR
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.MINUTE
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests that a process start sets the reminder alarms again after something cleared them without
 * telling the app (a force stop before Android 15), and changes nothing when they are still there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class ReminderAlarmReconcilerTest {

    private lateinit var fixture: ReminderAlarmFixture
    private lateinit var reconciler: ReminderAlarmReconciler
    private val now = System.currentTimeMillis()

    @Before
    fun setup() = runTest {
        fixture = ReminderAlarmFixture(ApplicationProvider.getApplicationContext<Context>())
        fixture.seedCalendar()
        reconciler = ReminderAlarmReconciler(Lazy { fixture.scheduler }, Lazy { missed(fixture.scheduler) })
    }

    @After
    fun tearDown() = fixture.close()

    private fun missed(scheduler: ReminderScheduler) = MissedReminders(
        scheduler, fixture.database.scheduledRemindersDao(), fixture.eventReader, fixture.database.occurrencesDao()
    )

    @Test
    fun `a pending reminder rings at its time after a force stop`() = runTest {
        val start = now + 3 * HOUR
        fixture.insertEvent("Dentist", start, listOf("-PT15M"))
        fixture.scheduler.scheduleUpcomingReminders()
        val before = fixture.armedReminders()
        assertEquals(listOf(start - 15 * MINUTE), before.values.toList())
        fixture.clearAlarms()

        reconciler.reconcile()

        assertEquals(before, fixture.armedReminders())
        assertEquals(1, fixture.reminderRowCount())
    }

    @Test
    fun `a snoozed reminder rings at its snooze time after a force stop`() = runTest {
        // Its own time has passed, so only the row says when it is due.
        val start = now + 5 * MINUTE
        val event = fixture.insertEvent("Call", start, listOf("-PT15M"))
        val rowId = fixture.insertReminderRow(event, start, "-PT15M", start - 15 * MINUTE, ReminderStatus.FIRED)
        fixture.scheduler.snoozeReminder(rowId, snoozeDurationMinutes = 15)
        val before = fixture.armedReminders()
        fixture.clearAlarms()

        reconciler.reconcile()

        assertEquals(setOf(rowId), before.keys)
        assertEquals(before, fixture.armedReminders())
    }

    @Test
    fun `a snoozed all-day reminder keeps its snooze time`() = runTest {
        // Its time is worked out anew for the phone's zone, but not once it is snoozed.
        val today = now - now % DAY
        val event = fixture.insertEvent("Delivery", today, listOf("PT0M"), isAllDay = true)
        val rowId = fixture.insertReminderRow(event, today, "PT0M", now - 20 * MINUTE, ReminderStatus.FIRED)
        fixture.scheduler.snoozeReminder(rowId, snoozeDurationMinutes = 15)
        val before = fixture.armedReminders()

        reconciler.reconcile()

        assertEquals(setOf(rowId), before.keys)
        assertEquals(before, fixture.armedReminders())
        assertEquals(before.getValue(rowId), fixture.reminderRow(rowId)?.triggerTime)
    }

    @Test
    fun `an event whose reminder was never set gets it`() = runTest {
        // Stored, then the process died before its reminder was armed.
        val start = now + 3 * HOUR
        fixture.insertEvent("Dentist", start, listOf("-PT15M"))

        reconciler.reconcile()

        assertEquals(listOf(start - 15 * MINUTE), fixture.armedReminders().values.toList())
    }

    @Test
    fun `a start that lost nothing changes nothing`() = runTest {
        fixture.insertEvent("Dentist", now + 3 * HOUR, listOf("-PT15M", "-PT1H"))
        reconciler.reconcile()
        val before = fixture.reminderAlarms()

        reconciler.reconcile()

        assertEquals(2, before.size)
        assertEquals(before.toSet(), fixture.reminderAlarms().toSet())
        assertEquals("no second alarm for a reminder", 2, fixture.reminderAlarms().size)
        assertEquals(2, fixture.reminderRowCount())
    }

    @Test
    fun `a muted calendar stays silent`() = runTest {
        val start = now + 3 * HOUR
        val event = fixture.insertEvent("Quiet", start, listOf("-PT15M"))
        fixture.insertReminderRow(event, start, "-PT15M", start - 15 * MINUTE)
        fixture.setMuted(fixture.calendarId, true)

        reconciler.reconcile()

        assertEquals(emptyMap<Long, Long>(), fixture.armedReminders())
    }

    @Test
    fun `a reminder missed while the app was stopped rings at the start`() = runTest {
        val start = now + 5 * MINUTE
        val event = fixture.insertEvent("Missed", start, listOf("-PT15M"))
        val id = fixture.insertReminderRow(event, start, "-PT15M", start - 15 * MINUTE)

        reconciler.reconcile()

        val armed = fixture.armedReminders()
        assertEquals(setOf(id), armed.keys)
        assertTrue("due in ${armed.getValue(id) - now} ms", armed.getValue(id) - now in 0..MINUTE)
    }

    @Test
    fun `a reminder missed in a muted calendar stays silent, also after an unmute`() = runTest {
        val start = now + 5 * MINUTE
        val event = fixture.insertEvent("Quiet", start, listOf("-PT15M"))
        fixture.insertReminderRow(event, start, "-PT15M", start - 15 * MINUTE)
        fixture.setMuted(fixture.calendarId, true)
        reconciler.reconcile()
        fixture.setMuted(fixture.calendarId, false)

        reconciler.reconcile()

        assertEquals(emptyMap<Long, Long>(), fixture.armedReminders())
    }

    @Test
    fun `missed reminders get their alarms before later ones can take the last`() = runTest {
        // Android refuses alarms past 500 per app.
        val scheduler = mockk<ReminderScheduler>(relaxed = true)
        val missed = mockk<MissedReminders>(relaxed = true)

        ReminderAlarmReconciler(Lazy { scheduler }, Lazy { missed }).reconcile()

        coVerifyOrder {
            scheduler.rescheduleAllPending()
            missed.ring()
            scheduler.scheduleUpcomingReminders()
        }
    }

    @Test
    fun `a failure is logged, never thrown into the process start`() = runTest {
        val broken = mockk<ReminderScheduler> { coEvery { rescheduleAllPending() } throws IllegalStateException("disk full") }

        ReminderAlarmReconciler(Lazy { broken }, Lazy { missed(broken) }).reconcile()
    }

    @Test
    fun `cancellation is passed on`() {
        val cancelled = mockk<ReminderScheduler> { coEvery { rescheduleAllPending() } throws CancellationException("stop") }

        assertThrows(CancellationException::class.java) {
            runTest { ReminderAlarmReconciler(Lazy { cancelled }, Lazy { missed(cancelled) }).reconcile() }
        }
    }
}
