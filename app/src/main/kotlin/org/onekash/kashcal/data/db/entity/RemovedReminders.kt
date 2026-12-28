package org.onekash.kashcal.data.db.entity

/**
 * [Event.alarmCount] of a changed occurrence whose reminders the user removed.
 *
 * A changed occurrence with no reminders otherwise rings by its series': an organizer's change
 * arrives without the user's alarms. The empty list can't tell the two apart, since the database
 * reads a missing one as empty.
 */
const val REMINDERS_REMOVED = -1

/** Whether this changed occurrence has no reminders of its own and rings by its series'. */
val Event.ringsBySeries: Boolean
    get() = reminders.isNullOrEmpty() && alarmCount != REMINDERS_REMOVED

/**
 * Returns the [Event.alarmCount] of one date of a series after the user edited it from [before] to
 * [after]: [REMINDERS_REMOVED] if that took its last reminder away.
 */
fun alarmCountAfterEdit(before: Event, after: Event): Int = when {
    !after.reminders.isNullOrEmpty() -> after.alarmCount.coerceAtLeast(0)
    before.reminders.isNullOrEmpty() -> before.alarmCount.coerceAtMost(0)
    else -> REMINDERS_REMOVED
}

/** Returns the [Event.alarmCount] for the user's own [reminders] on an invitation, [event]. */
fun alarmCountOfOwn(event: Event?, reminders: List<String>): Int =
    if (reminders.isEmpty() && event?.originalEventId != null) REMINDERS_REMOVED else reminders.size
