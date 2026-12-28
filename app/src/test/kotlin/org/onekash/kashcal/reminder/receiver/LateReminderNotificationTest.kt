package org.onekash.kashcal.reminder.receiver

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.db.entity.ReminderStatus
import org.onekash.kashcal.data.preferences.KashCalDataStore
import org.onekash.kashcal.reminder.ReminderAlarmFixture
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.DAY
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.HOUR
import org.onekash.kashcal.reminder.ReminderAlarmFixture.Companion.MINUTE
import org.onekash.kashcal.reminder.notification.ReminderNotificationChannels
import org.onekash.kashcal.reminder.notification.ReminderNotificationManager
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

/**
 * Tests that a reminder rung late, once the phone is on again, tells the user the truth: an all-day
 * one names its day as seen today, not as on the day it was due ("Tomorrow"), and a timed one shows
 * its start instead of "Starting now" when the event has been under way for a while.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class LateReminderNotificationTest {

    private lateinit var context: Context
    private lateinit var fixture: ReminderAlarmFixture
    private lateinit var savedZone: TimeZone
    private lateinit var savedLocale: Locale
    private val now = System.currentTimeMillis()

    @Before
    fun setup() = runBlocking {
        context = RuntimeEnvironment.getApplication()
        fixture = ReminderAlarmFixture(context)
        savedZone = TimeZone.getDefault()
        savedLocale = Locale.getDefault()
        // Around noon on the phone, whatever the hour of the run.
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofHours(12 - ((now % DAY) / HOUR).toInt())))
        Locale.setDefault(Locale.US)
        ReminderNotificationChannels(context).createChannels()
        fixture.seedCalendar()
    }

    @After
    fun tearDown() {
        fixture.close()
        TimeZone.setDefault(savedZone)
        Locale.setDefault(savedLocale)
    }

    /** Rings the reminder of an all-day event [days] days from today that was due at [due]; returns the text shown. */
    private fun textOf(days: Long, due: Long): String? = runBlocking {
        val date = LocalDate.now(ZoneId.systemDefault()).plusDays(days)
        val event = fixture.insertEvent(
            "Delivery", date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), listOf("-PT15H"), isAllDay = true
        )
        shownFor(fixture.insertReminderRow(event, event.startTs, "-PT15H", due, ReminderStatus.PENDING))
    }

    /** Rings the "at the start" reminder of a timed event that started [ago] ms ago; returns the text shown. */
    private fun textAfterStart(ago: Long): String? = runBlocking {
        val start = now - ago
        val event = fixture.insertEvent("Call", start, listOf("PT0M"))
        shownFor(fixture.insertReminderRow(event, start, "PT0M", start, ReminderStatus.PENDING))
    }

    private suspend fun shownFor(rowId: Long): String? {
        val store = mockk<KashCalDataStore> { coEvery { getTimeFormat() } returns KashCalDataStore.TIME_FORMAT_24H }
        val notifications = ReminderNotificationManager(context, ReminderNotificationChannels(context), store)

        ReminderAlarmReceiver().handleAlarm(fixture.scheduler, notifications, rowId)

        val shown = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        return shown.extras.getString(Notification.EXTRA_TEXT)
    }

    @Test
    fun `one due yesterday for today says Today`() {
        assertEquals("Today", textOf(days = 0, due = now - 27 * HOUR))
    }

    @Test
    fun `one due this morning for tomorrow says Tomorrow`() {
        assertEquals("Tomorrow", textOf(days = 1, due = now - 3 * HOUR))
    }

    @Test
    fun `one due at the start says Starting now while that is true`() {
        assertEquals("Starting now", textAfterStart(ago = 2 * MINUTE))
    }

    @Test
    fun `one due at the start shows the start when the event has been under way for a while`() {
        val start = Instant.ofEpochMilli(now - 40 * MINUTE).atZone(ZoneId.systemDefault())
        assertEquals(DateTimeFormatter.ofPattern("HH:mm").format(start), textAfterStart(ago = 40 * MINUTE))
    }
}
