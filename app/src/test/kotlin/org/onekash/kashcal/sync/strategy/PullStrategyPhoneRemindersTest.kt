package org.onekash.kashcal.sync.strategy

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.db.EventIcsStore
import org.onekash.kashcal.data.db.KashCalDatabase
import org.onekash.kashcal.data.db.entity.Account
import org.onekash.kashcal.data.db.entity.Calendar
import org.onekash.kashcal.data.db.entity.Event
import org.onekash.kashcal.data.db.entity.REMINDERS_REMOVED
import org.onekash.kashcal.data.db.entity.ringsBySeries
import org.onekash.kashcal.data.preferences.KashCalDataStore
import org.onekash.kashcal.data.repository.AccountRepository
import org.onekash.kashcal.data.repository.CalendarRepositoryImpl
import org.onekash.kashcal.domain.generator.OccurrenceGenerator
import org.onekash.kashcal.domain.model.AccountProvider
import org.onekash.kashcal.sync.client.CalDavClient
import org.onekash.kashcal.sync.client.model.CalDavEvent
import org.onekash.kashcal.sync.client.model.CalDavResult
import org.onekash.kashcal.sync.client.model.CalendarMetadataProbe
import org.onekash.kashcal.sync.client.model.SyncItem
import org.onekash.kashcal.sync.client.model.SyncItemStatus
import org.onekash.kashcal.sync.client.model.SyncReport
import org.onekash.kashcal.sync.provider.icloud.ICloudQuirks
import org.onekash.kashcal.testutil.TestDataStoreFactory
import org.onekash.kashcal.testutil.TestDatabases
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Tests that a pull keeps the reminders only this phone has ([PhoneReminders]) when an event
 * changes on the server, still follows every reminder change made there, and stores the default
 * reminder together with a new event.
 *
 * Two kinds are only on the phone: the default a new event with no VALARM gets here (alarm_count
 * stays 0), and the ones set on an event the user attends (alarm_count counts them). Losing either
 * makes an event silent after someone else edits its title or answers it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class PullStrategyPhoneRemindersTest {

    private lateinit var database: KashCalDatabase
    private lateinit var pullStrategy: PullStrategy
    private lateinit var dataStore: KashCalDataStore
    private val client: CalDavClient = mockk()
    private val accountRepository: AccountRepository = mockk()

    private val account = Account(id = 1L, provider = AccountProvider.CALDAV, email = "self@example.test")
    private val calendarId = 9L
    private val calendarUrl = "https://caldav.example.test/cal9/"
    private var pullCount = 0

    private val hour = 3_600_000L
    private val day = 24 * hour
    private val start = ((System.currentTimeMillis() / day) + 21) * day + 15 * hour
    private val slot = start + 7 * day

    @Before
    fun setup() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = TestDatabases.inMemory(context).allowMainThreadQueries().build()
        database.accountsDao().insert(account)
        database.calendarsDao().insert(
            Calendar(id = calendarId, accountId = account.id, caldavUrl = calendarUrl, displayName = "Work", color = 0)
        )
        dataStore = TestDataStoreFactory.createDefault()
        defaults(timed = 15, allDay = 15 * 60)
        pullStrategy = PullStrategy(
            database = database,
            calendarRepository = CalendarRepositoryImpl(database.calendarsDao()),
            eventsDao = database.eventsDao(),
            attendeesDao = database.attendeesDao(),
            occurrenceGenerator = OccurrenceGenerator(
                database, database.occurrencesDao(), database.eventsDao(), dataStore
            ),
            defaultQuirks = ICloudQuirks(),
            dataStore = dataStore,
            inviteNotifier = mockk(relaxed = true),
            accountRepository = accountRepository,
            reminderScheduler = mockk(relaxed = true),
            icsSource = EventIcsStore(database),
        )
        coEvery { accountRepository.getAccountById(account.id) } returns account
    }

    @After
    fun tearDown() = database.close()

    // ==================== New events ====================

    @Test
    fun `a new event with no alarm is stored with the default reminder`() = runTest {
        // Stored in the event's own write: a sync cut off right after it is followed by one that
        // sees nothing new, so a default left for later would never come.
        firstSyncDone()

        pull(event("Dentist"))

        assertEquals(listOf("-PT15M"), row().reminders)
        assertEquals("the server has none", 0, row().alarmCount)
    }

    @Test
    fun `a new all-day event is stored with the all-day default`() = runTest {
        firstSyncDone()

        pull(event("Trip", allDay = true))

        assertEquals(listOf("-PT15H"), row().reminders)
    }

    @Test
    fun `a new event keeps its own alarm`() = runTest {
        firstSyncDone()

        pull(event("Dentist", alarm = "-PT2H"))

        assertEquals(listOf("-PT2H"), row().reminders)
    }

    @Test
    fun `a new event has no reminder when the default is off`() = runTest {
        defaults(timed = KashCalDataStore.REMINDER_OFF, allDay = 15 * 60)
        firstSyncDone()

        pull(event("Dentist"))

        assertNoReminder(row())
    }

    @Test
    fun `the first sync adds no default to the events already there`() = runTest {
        pull(event("Dentist"))

        assertNoReminder(row())
    }

    @Test
    fun `a new event that a forced full sync brings gets the default`() = runTest {
        // Signing in again and Force full sync list everything, but this one is new to the user.
        firstSyncDone()

        pull(event("Dentist"), force = true)

        assertEquals(listOf("-PT15M"), row().reminders)
    }

    @Test
    fun `a new event is stored even when the settings can't be read`() = runTest {
        every { dataStore.defaultReminderMinutes } returns flow { throw IOException("settings file damaged") }
        firstSyncDone()

        pull(event("Dentist"))

        assertEquals("Dentist", row().title)
        assertNoReminder(row())
    }

    @Test
    fun `a new changed occurrence of a series without reminders gets the default`() = runTest {
        pull(series("Standup"))
        firstSyncDone()

        pull(series("Standup", changed = "Standup moved"))

        assertEquals(listOf("-PT15M"), row(slot).reminders)
        assertNoReminder(row())
    }

    @Test
    fun `a new changed occurrence without an alarm is left to its series' reminders`() = runTest {
        // The reminder scan rings it by them; the default would replace a day before by 15 minutes.
        firstSyncDone()
        pull(series("Standup", alarm = "-P1D"))

        pull(series("Standup", alarm = "-P1D", changed = "Standup moved"))

        assertNoReminder(row(slot))
    }

    @Test
    fun `a series that arrives after its changed occurrence gets the default`() = runTest {
        // Invited to one meeting first: until the series comes, a placeholder stands for it.
        firstSyncDone()
        pull(calendar(vevent("Standup moved", slot + hour, extra = "RECURRENCE-ID:${utc(slot)}\r\n")))

        pull(series("Standup", changed = "Standup moved"))

        assertEquals("Standup", row().title)
        assertEquals(listOf("-PT15M"), row().reminders)
        assertEquals(listOf("-PT15M"), row(slot).reminders)
    }

    @Test
    fun `reminders set on a single invited meeting stay when its series arrives`() = runTest {
        // The placeholder's text is the only record of what the server had.
        pull(calendar(vevent("Standup moved", slot + hour, extra = "RECURRENCE-ID:${utc(slot)}\r\n")))
        setOwn("-PT1H", of = row(slot))

        pull(series("Standup", changed = "Standup moved"))

        assertEquals(listOf("-PT1H"), row(slot).reminders)
    }

    @Test
    fun `a reminder removed from one date here stays removed when that date changes elsewhere`() = runTest {
        fun resource(title: String) = calendar(
            vevent("Standup", start, alarm = "-PT15M", extra = "RRULE:FREQ=WEEKLY;COUNT=4\r\n"),
            vevent(title, slot, extra = "RECURRENCE-ID:${utc(slot)}\r\n")
        )
        firstSyncDone()
        pull(resource("Standup, room 4"))
        assertTrue("it rings by its series", row(slot).ringsBySeries)
        database.eventsDao().updateRemindersAndAlarmCount(row(slot).id, null, REMINDERS_REMOVED, 1L)

        pull(resource("Standup, room 5"))

        assertEquals("Standup, room 5", row(slot).title)
        assertEquals(REMINDERS_REMOVED, row(slot).alarmCount)
    }

    @Test
    fun `a reminder changed elsewhere on two single invited meetings is followed for both`() = runTest {
        // No series row: the first one stored replaces the text the second is compared with.
        val other = slot + 7 * day
        fun both(alarm: String?) = calendar(
            vevent("One", slot, alarm = alarm, extra = "RECURRENCE-ID:${utc(slot)}\r\n"),
            vevent("Two", other, alarm = alarm, extra = "RECURRENCE-ID:${utc(other)}\r\n")
        )
        firstSyncDone()
        pull(both(alarm = null))
        assertEquals(listOf("-PT15M"), row(other).reminders)

        pull(both(alarm = "-PT2H"))
        assertEquals(listOf("-PT2H"), row(slot).reminders)
        assertEquals(listOf("-PT2H"), row(other).reminders)

        pull(both(alarm = null))
        assertNoReminder(row(slot))
        assertNoReminder(row(other))
    }

    @Test
    fun `an all-day occurrence that arrives with its new series gets the all-day default`() = runTest {
        firstSyncDone()

        pull(
            calendar(
                vevent("Standup", start, extra = "RRULE:FREQ=WEEKLY;COUNT=4\r\n"),
                vevent("Offsite", slot, allDay = true, extra = "RECURRENCE-ID:${utc(slot)}\r\n")
            )
        )

        assertEquals(listOf("-PT15M"), row().reminders)
        assertEquals(listOf("-PT15H"), row(slot).reminders)
    }

    @Test
    fun `an occurrence that loses its alarm as its series arrives has none`() = runTest {
        pull(calendar(vevent("Standup moved", slot + hour, alarm = "-PT5M", extra = "RECURRENCE-ID:${utc(slot)}\r\n")))

        pull(series("Standup", changed = "Standup moved"))

        assertNoReminder(row(slot))
    }

    // ==================== Kept ====================

    @Test
    fun `the default reminder stays when the event is renamed on the server`() = runTest {
        pull(event("Dentist"))
        setDefault("-PT15M")

        pull(event("Dentist, room 4"))

        assertEquals("Dentist, room 4", row().title)
        assertEquals(listOf("-PT15M"), row().reminders)
        assertEquals(0, row().alarmCount)
    }

    @Test
    fun `reminders set on an invitation stay when the organizer moves it`() = runTest {
        pull(event("Meeting"))
        setOwn("-PT1H", "-PT10M")

        pull(event("Meeting", start = start + 2 * hour))

        assertEquals(start + 2 * hour, row().startTs)
        assertEquals(listOf("-PT1H", "-PT10M"), row().reminders)
        assertEquals(2, row().alarmCount)
    }

    @Test
    fun `reminders set on an invitation stay while the organizer's own alarm is unchanged`() = runTest {
        pull(event("Meeting", alarm = "-PT5M"))
        setOwn("-PT1H")

        pull(event("Meeting, new room", alarm = "-PT5M"))

        assertEquals("Meeting, new room", row().title)
        assertEquals(listOf("-PT1H"), row().reminders)
    }

    @Test
    fun `switching an invitation's reminder off here stays off`() = runTest {
        pull(event("Meeting", alarm = "-PT5M"))
        setOwn()

        pull(event("Meeting, new room", alarm = "-PT5M"))

        assertNoReminder(row())
        assertEquals(0, row().alarmCount)
    }

    @Test
    fun `the default stays when an app update makes every event be read again`() = runTest {
        pull(event("Dentist"))
        setDefault("-PT15M")
        database.eventsDao().clearAllEtags()

        pull(event("Dentist"))

        assertEquals(listOf("-PT15M"), row().reminders)
    }

    @Test
    fun `the default stays on a row whose server text was never stored`() = runTest {
        pull(event("Dentist"))
        setDefault("-PT15M")
        EventIcsStore(database).delete(row().id)

        pull(event("Dentist, room 4"))

        assertEquals(listOf("-PT15M"), row().reminders)
    }

    @Test
    fun `without the stored text, reminders counted from the server follow it`() = runTest {
        // alarm_count says a server gave them, so their absence now is a removal.
        pull(event("Dentist", alarm = "-PT15M"))
        EventIcsStore(database).delete(row().id)

        pull(event("Dentist"))

        assertNoReminder(row())
    }

    @Test
    fun `a kept reminder is not reported as a change`() = runTest {
        pull(event("Dentist"))
        setDefault("-PT15M")

        // Only DTSTAMP and the etag differ, as after another guest's answer.
        val result = pull(event("Dentist"))

        assertEquals(emptyList<Any>(), result.changes)
    }

    // ==================== The server's alarms changed ====================

    @Test
    fun `a reminder removed on another device goes here too`() = runTest {
        pull(event("Dentist", alarm = "-PT15M"))
        // As the phone that created it stores it: a create leaves alarm_count 0.
        setDefault("-PT15M")

        pull(event("Dentist"))

        assertNoReminder(row())
    }

    @Test
    fun `a reminder added on another device replaces the default`() = runTest {
        pull(event("Dentist"))
        setDefault("-PT15M")

        pull(event("Dentist", alarm = "-PT2H"))

        assertEquals(listOf("-PT2H"), row().reminders)
        assertEquals(1, row().alarmCount)
    }

    @Test
    fun `an organizer's changed alarm replaces the one set here`() = runTest {
        pull(event("Meeting", alarm = "-PT5M"))
        setOwn("-PT1H")

        pull(event("Meeting", alarm = "-PT30M"))

        assertEquals(listOf("-PT30M"), row().reminders)
    }

    @Test
    fun `after an app update the server's alarms are read anew`() = runTest {
        // The etag is cleared because the reading of the text changed, so a value stored by the
        // old reading must not outlive it.
        pull(event("Dentist", alarm = "-PT5M"))
        setOwn("-P40D")
        database.eventsDao().clearAllEtags()

        pull(event("Dentist", alarm = "-PT5M"))

        assertEquals(listOf("-PT5M"), row().reminders)
    }

    @Test
    fun `an event with no reminder anywhere stays without one`() = runTest {
        pull(event("Dentist"))

        pull(event("Dentist, room 4"))

        assertNoReminder(row())
        assertEquals(0, row().alarmCount)
    }

    // ==================== Timed and all-day ====================

    @Test
    fun `the default follows an event that becomes all-day`() = runTest {
        pull(event("Trip"))
        setDefault("-PT15M")

        pull(event("Trip", allDay = true))

        assertTrue(row().isAllDay)
        // 9 AM the day before, not a quarter to midnight.
        assertEquals(listOf("-PT15H"), row().reminders)
    }

    @Test
    fun `an all-day event that gets a time takes the default for timed events`() = runTest {
        pull(event("Trip", allDay = true))
        setDefault("-PT15H")

        pull(event("Trip"))

        assertEquals(listOf("-PT15M"), row().reminders)
    }

    @Test
    fun `an event that becomes all-day has no reminder when that default is off`() = runTest {
        defaults(timed = 15, allDay = KashCalDataStore.REMINDER_OFF)
        pull(event("Trip"))
        setDefault("-PT15M")

        pull(event("Trip", allDay = true))

        assertNoReminder(row())
    }

    @Test
    fun `a reminder the user set gives way to the default of the event's new kind`() = runTest {
        // Three hours before an all-day event is 9 PM the evening before; 9 AM on the day is nine
        // hours into a timed one.
        pull(event("Trip"))
        setOwn("-PT3H")
        pull(event("Trip", allDay = true))
        assertEquals(listOf("-PT15H"), row().reminders)

        setOwn("PT9H")
        pull(event("Trip"))
        assertEquals(listOf("-PT15M"), row().reminders)
    }

    @Test
    fun `a reminder the user set stays when the default of the event's new kind is off`() = runTest {
        defaults(timed = 15, allDay = KashCalDataStore.REMINDER_OFF)
        pull(event("Trip"))
        setOwn("-PT3H")

        pull(event("Trip", allDay = true))

        assertEquals(listOf("-PT3H"), row().reminders)
    }

    @Test
    fun `a reminder switched off here stays off when the event becomes all-day`() = runTest {
        pull(event("Trip", alarm = "-PT5M"))
        setOwn()

        pull(event("Trip", allDay = true, alarm = "-PT5M"))

        assertNoReminder(row())
    }

    // ==================== Repeating events ====================

    @Test
    fun `the default on a changed occurrence stays when that occurrence changes again`() = runTest {
        pull(series("Standup", changed = "Standup moved"))
        setDefault("-PT15M", of = row(slot))

        pull(series("Standup", changed = "Standup moved again"))

        assertEquals("Standup moved again", row(slot).title)
        assertEquals(listOf("-PT15M"), row(slot).reminders)
    }

    @Test
    fun `a reminder removed on another device from one occurrence goes here too`() = runTest {
        // The series' text is stored before its occurrences are read, so the comparison has to
        // use the text from before this pull.
        pull(series("Standup", changed = "Standup moved", changedAlarm = "-PT15M"))
        setDefault("-PT15M", of = row(slot))

        pull(series("Standup", changed = "Standup moved"))

        assertNoReminder(row(slot))
    }

    @Test
    fun `an occurrence moved by the organizer keeps the reminder set here for the series`() = runTest {
        pull(series("Standup"))
        setOwn("-PT1H")

        pull(series("Standup", changed = "Standup moved"))

        assertEquals(listOf("-PT1H"), row(slot).reminders)
        assertEquals(1, row(slot).alarmCount)
        assertEquals(listOf("-PT1H"), row().reminders)
    }

    @Test
    fun `an occurrence that arrives with its own alarm uses it`() = runTest {
        pull(series("Standup"))
        setOwn("-PT1H")

        pull(series("Standup", changed = "Standup moved", changedAlarm = "-PT5M"))

        assertEquals(listOf("-PT5M"), row(slot).reminders)
    }

    @Test
    fun `an occurrence whose alarm was dropped on the server doesn't take the series' alarm`() = runTest {
        pull(series("Standup", alarm = "-PT15M"))

        pull(series("Standup", alarm = "-PT15M", changed = "Standup, no reminder"))

        assertNoReminder(row(slot))
    }

    // ==================== Helpers ====================

    private fun assertNoReminder(event: Event) =
        assertEquals(emptyList<String>(), event.reminders.orEmpty())

    private fun defaults(timed: Int, allDay: Int) {
        every { dataStore.defaultReminderMinutes } returns flowOf(timed)
        every { dataStore.defaultAllDayReminder } returns flowOf(allDay)
    }

    /** Leaves the calendar as a first sync does, so what later pulls add is new to the user. */
    private suspend fun firstSyncDone() {
        database.calendarsDao().updateSyncToken(calendarId, "token-0", "ctag-0")
        database.calendarsDao().markInitialPullDone(calendarId)
    }

    /** Stores [offsets] as the default is stored: alarm_count stays 0. */
    private suspend fun setDefault(vararg offsets: String, of: Event? = null) =
        database.eventsDao().updateRemindersAndAlarmCount(
            (of ?: row()).id, Json.encodeToString(offsets.toList()), alarmCount = 0, now = 1L
        )

    /** Stores [offsets] as `EventWriter.saveAttendeeReminders` does: alarm_count counts them. */
    private suspend fun setOwn(vararg offsets: String, of: Event? = null) =
        database.eventsDao().updateRemindersAndAlarmCount(
            (of ?: row()).id, offsets.toList().takeIf { it.isNotEmpty() }?.let { Json.encodeToString(it) },
            alarmCount = offsets.size, now = 1L
        )

    /** The series row, or its changed occurrence at [instance]. */
    private suspend fun row(instance: Long? = null): Event =
        database.eventsDao().findAllByUid(UID, calendarId).single { it.originalInstanceTime == instance }

    private fun event(title: String, start: Long = this.start, allDay: Boolean = false, alarm: String? = null) =
        calendar(vevent(title, start, allDay, alarm))

    private fun series(title: String, alarm: String? = null, changed: String? = null, changedAlarm: String? = null) =
        calendar(
            vevent(title, start, alarm = alarm, extra = "RRULE:FREQ=WEEKLY;COUNT=4\r\n"),
            changed?.let {
                vevent(it, slot + hour, alarm = changedAlarm, extra = "RECURRENCE-ID:${utc(slot)}\r\n")
            }.orEmpty()
        )

    private fun calendar(vararg events: String) =
        "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Test//Test//EN\r\n" + events.joinToString("") + "END:VCALENDAR\r\n"

    private fun vevent(
        title: String, start: Long, allDay: Boolean = false, alarm: String? = null, extra: String = ""
    ): String {
        val times = if (allDay) {
            "DTSTART;VALUE=DATE:${date(start)}\r\nDTEND;VALUE=DATE:${date(start + day)}\r\n"
        } else {
            "DTSTART:${utc(start)}\r\nDTEND:${utc(start + hour)}\r\n"
        }
        val valarm = alarm?.let {
            "BEGIN:VALARM\r\nACTION:DISPLAY\r\nDESCRIPTION:x\r\nTRIGGER:$it\r\nEND:VALARM\r\n"
        }.orEmpty()
        return "BEGIN:VEVENT\r\nUID:$UID\r\nDTSTAMP:202601${10 + pullCount}T000000Z\r\n" +
            times + extra + "SUMMARY:$title\r\n" + valarm + "END:VEVENT\r\n"
    }

    private fun utc(ms: Long) = UTC_FORMAT.format(Instant.ofEpochMilli(ms))
    private fun date(ms: Long) = DATE_FORMAT.format(Instant.ofEpochMilli(ms))

    /** Pulls once from a server that serves [body] under a new etag. */
    private suspend fun pull(body: String, force: Boolean = false): PullResult.Success {
        pullCount++
        val href = "/cal9/event.ics"
        val events = listOf(CalDavEvent(href, "https://caldav.example.test$href", "etag-$pullCount", body))
        coEvery { client.getCtag(calendarUrl) } returns CalDavResult.success(
            CalendarMetadataProbe(ctag = "ctag-$pullCount", displayName = null, color = null, isReadOnly = null)
        )
        coEvery { client.getSyncToken(calendarUrl) } returns CalDavResult.error(501, "Not supported")
        coEvery { client.syncCollection(calendarUrl, any()) } returns CalDavResult.success(
            SyncReport("token-$pullCount", events.map { SyncItem(it.href, it.etag, SyncItemStatus.OK) }, emptyList())
        )
        coEvery { client.fetchAllEtags(calendarUrl) } returns CalDavResult.success(events.map { it.href to it.etag })
        coEvery { client.fetchEtagsInRange(calendarUrl, any(), any()) } returns
            CalDavResult.success(events.map { it.href to it.etag })
        coEvery { client.fetchEventsByHref(calendarUrl, any()) } returns CalDavResult.success(events)
        val calendar = database.calendarsDao().getById(calendarId)!!
        val result = pullStrategy.pull(calendar, forceFullSync = force, client = client)
        assertTrue("pull $pullCount must succeed, got $result", result is PullResult.Success)
        return result as PullResult.Success
    }

    private companion object {
        const val UID = "phone-reminder-uid"
        val UTC_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC)
    }
}
