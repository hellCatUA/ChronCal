package org.onekash.kashcal.reminder.scheduler

import java.time.Instant
import java.time.ZoneId

/**
 * Finds the events all of whose reminder times have passed by the time they are saved or reach the
 * phone. Without this they stay silent: a 14:00 call added elsewhere at 13:40 and pulled at 13:50,
 * a call saved here ten minutes ahead, or an all-day event for tomorrow saved after 9 AM today, the
 * default reminder of which was due at 9.
 */
internal object PassedReminder {

    /** How long after its time a reminder may still ring at once. */
    const val RING_NOW_MS = 24 * 60 * 60 * 1000L

    // An event this close may ring at any hour, one further off only by day
    private const val SOON_MS = 3 * 60 * 60 * 1000L
    private val DAY_HOURS = 7..21

    /**
     * Returns the offset that passed last; null when a reminder is still ahead or the last one
     * passed more than [withinMs] ago.
     *
     * @param triggers each reminder's offset and time
     * @param armableFrom the earliest time an alarm is set for; anything sooner counts as passed
     */
    fun last(triggers: Map<String, Long>, armableFrom: Long, withinMs: Long = Long.MAX_VALUE): String? {
        val (offset, time) = triggers.maxByOrNull { it.value } ?: return null
        return offset.takeIf { time in armableFrom - withinMs until armableFrom }
    }

    /**
     * Returns whether an event the user may not know about yet, starting at [start], may ring at
     * [now]: a lunch added elsewhere late in the evening must not wake the user when it is synced.
     */
    fun mayRingAt(now: Long, start: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        start - now <= SOON_MS || Instant.ofEpochMilli(now).atZone(zone).hour in DAY_HOURS

    /** Returns the offset to ring at instead: the start, or 9 AM on the day of an all-day event. */
    fun atStart(isAllDay: Boolean): String = if (isAllDay) "PT9H" else "PT0M"
}
