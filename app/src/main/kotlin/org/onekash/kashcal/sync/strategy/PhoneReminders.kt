package org.onekash.kashcal.sync.strategy

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import org.onekash.icaldav.parser.ICalParser
import org.onekash.kashcal.data.contacts.ContactEventUtils
import org.onekash.kashcal.data.db.EventIcsSource
import org.onekash.kashcal.data.db.entity.Event
import org.onekash.kashcal.data.db.entity.REMINDERS_REMOVED
import org.onekash.kashcal.data.preferences.KashCalDataStore
import org.onekash.kashcal.reminder.scheduler.parseReminderOffset
import org.onekash.kashcal.sync.parser.icaldav.ICalEventMapper

/**
 * Decides which reminders a pulled event is stored with, so the ones only this phone has survive
 * the server's copy. One instance serves one batch of pulled events.
 *
 * Two kinds never reach the server: the default reminder a new event with no VALARM gets here,
 * and the ones the user sets on an event they attend
 * ([org.onekash.kashcal.domain.writer.EventWriter.saveAttendeeReminders]). Taking the server's
 * copy whole would silence the event after any change made elsewhere, another guest's answer
 * included.
 *
 * Whether the server's reminders changed is read from its two copies, the stored ICS and the new
 * one. Alike, and the row keeps its own reminders; different, and the server's are taken, so a
 * reminder added or removed on another device is followed here.
 *
 * @param isFirstPull set until a pull of the calendar has succeeded: what the first one brings was
 *   there before the user signed in, and gets no default. A later forced full sync does give it,
 *   since an event that is new then is new to the user.
 */
internal class PhoneReminders(
    private val icsSource: EventIcsSource,
    private val dataStore: KashCalDataStore,
    private val isFirstPull: Boolean,
) {
    /** The alarms of one VEVENT: its stored offsets by value, and how many it has in all. */
    private data class Alarms(val offsets: Set<Any>, val count: Int)

    // The alarms each pulled series' resource held before this pull, by UID and instance time:
    // storing the series replaces its text before the changed occurrences bundled with it are read.
    private val beforePull = HashMap<String, Map<Long?, Alarms>?>()

    // The alarms the server gives each series that rings by reminders of this phone, by UID.
    private val keptSeries = HashMap<String, Alarms>()

    /**
     * Returns [incoming], the server's copy of a series or single event, with the reminders to
     * store. [existing] is its row, null for a new one; to the user, a series that takes the place
     * of a pull's placeholder is new too.
     */
    suspend fun forSeries(existing: Event?, incoming: Event): Event {
        if (existing == null) return newSeries(incoming)
        val repeats = listOf(existing.rrule, existing.rdate, incoming.rrule, incoming.rdate).any { it != null }
        if (!repeats && sameOffsets(existing, incoming)) return incoming
        val before = storedAlarms(existing)
        beforePull[incoming.uid] = before
        if (existing.isPullSyntheticMaster) return newSeries(incoming)
        if (!keeps(existing, incoming, before)) return incoming
        keptSeries[incoming.uid] = alarmsOf(incoming)
        return carry(existing, incoming)
    }

    /**
     * Returns [incoming], the server's copy of a changed occurrence of [series], with the
     * reminders to store. A new one ([existing] null) that the server gives the same alarms as
     * its series takes the ones this phone kept for the series. One with no alarm gets the default
     * only when its series has no reminders either: the reminder scan rings it by its series'.
     */
    suspend fun forOccurrence(existing: Event?, series: Event, incoming: Event): Event {
        // No series pass comes before a placeholder's occurrences, and storing the first of them
        // replaces the text the others are compared with.
        if (series.isPullSyntheticMaster && incoming.uid !in beforePull) beforePull[incoming.uid] = storedAlarms(series)
        if (existing == null) {
            return when {
                keptSeries[incoming.uid] == alarmsOf(incoming) -> carry(series, incoming)
                series.reminders.isNullOrEmpty() -> withDefault(incoming)
                else -> incoming
            }
        }
        if (sameOffsets(existing, incoming)) {
            return if (existing.alarmCount == REMINDERS_REMOVED && alarmsOf(incoming) == NONE) carry(existing, incoming) else incoming
        }
        val before = if (incoming.uid in beforePull) beforePull[incoming.uid] else storedAlarms(existing)
        return if (keeps(existing, incoming, before)) carry(existing, incoming) else incoming
    }

    /** Returns the new series [incoming] with the default, from which its changed occurrences in this batch take theirs. */
    private suspend fun newSeries(incoming: Event): Event {
        val stored = withDefault(incoming)
        if (!sameOffsets(stored, incoming)) keptSeries[incoming.uid] = NONE
        return stored
    }

    /**
     * Returns the new event [incoming] with the user's default reminder when the server gives it
     * none. It is stored in the event's own write: a sync cut off after that write is followed by
     * one that sees nothing new, so a default left for the end of the run would never come.
     */
    private suspend fun withDefault(incoming: Event): Event =
        if (isFirstPull || alarmsOf(incoming) != NONE) incoming
        else incoming.copy(reminders = defaultFor(incoming.isAllDay))

    /** Returns whether [existing]'s reminders outlive [incoming]; [before] is what its resource held. */
    private fun keeps(existing: Event, incoming: Event, before: Map<Long?, Alarms>?): Boolean {
        if (sameOffsets(existing, incoming)) return false
        val now = alarmsOf(incoming)
        return when (val then = before?.get(existing.originalInstanceTime)) {
            // Nothing tells what the server had. Reminders beside a count of 0 were added here
            // ([Event.alarmCount]).
            null -> now == NONE && existing.alarmCount == 0
            // An etag is cleared to have the text read anew (KashCalDataStore.CURRENT_PARSER_VERSION),
            // so alarms the server holds replace what the older reading stored.
            else -> now == then && (existing.etag != null || now == NONE)
        }
    }

    /**
     * Returns [to] with [from]'s reminders, or, when the event turned all-day or timed, with the
     * default of its new kind: 15 minutes before an all-day event is a quarter to midnight, and
     * 9 AM on the day is nine hours into a timed one. With that default off, reminders the user set
     * (alarm_count counts them) stay as they are.
     */
    private suspend fun carry(from: Event, to: Event): Event {
        if (from.isAllDay != to.isAllDay && !from.reminders.isNullOrEmpty()) {
            val default = defaultFor(to.isAllDay)
            if (default != null || from.alarmCount == 0) return to.copy(reminders = default, alarmCount = 0)
        }
        return to.copy(reminders = from.reminders, alarmCount = from.alarmCount)
    }

    /** Returns the default as stored offsets; null when it is off or the settings can't be read, which must not cost the event. */
    private suspend fun defaultFor(isAllDay: Boolean): List<String>? {
        val minutes = try {
            (if (isAllDay) dataStore.defaultAllDayReminder else dataStore.defaultReminderMinutes).first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "The default reminder can't be read", e)
            KashCalDataStore.REMINDER_OFF
        }
        return if (minutes == KashCalDataStore.REMINDER_OFF) null else listOf(ContactEventUtils.minutesToIsoDuration(minutes))
    }

    /**
     * Returns the alarms of the resource stored for [event], the series' own under null, mapped as
     * a pull maps them; null when there is no text or it can't be read, which must not fail the pull.
     */
    private suspend fun storedAlarms(event: Event): Map<Long?, Alarms>? = try {
        // A placeholder holds its changed occurrence's text, which read leaves out.
        val stored = if (event.isPullSyntheticMaster) icsSource.readOwn(event.id) else icsSource.read(event)
        stored?.let { ics ->
            val vevents = ICalParser().parseAllEvents(ics).getOrNull().orEmpty()
            val series = vevents.firstOrNull { !ICalEventMapper.isException(it) }
            vevents
                .map { ICalEventMapper.toEntity(it, null, event.calendarId, null, null, masterDtStart = series?.dtStart).event }
                .associate { it.originalInstanceTime to alarmsOf(it) }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "The stored text of event ${event.id} can't be read", e)
        null
    }

    private fun sameOffsets(a: Event, b: Event) = offsets(a) == offsets(b)

    private fun alarmsOf(event: Event) = Alarms(offsets(event), event.alarmCount)

    /** By value: the event form and the pull spell some offsets differently (-PT24H and -P1D). */
    private fun offsets(event: Event): Set<Any> =
        event.reminders.orEmpty().mapTo(HashSet()) { parseReminderOffset(it) ?: it }

    private companion object {
        const val TAG = "PhoneReminders"
        val NONE = Alarms(emptySet(), 0)
    }
}
