package org.onekash.kashcal.reminder.scheduler

import org.onekash.kashcal.data.db.dao.OccurrencesDao
import org.onekash.kashcal.data.db.dao.ScheduledRemindersDao
import org.onekash.kashcal.data.db.entity.Occurrence
import org.onekash.kashcal.data.db.entity.ReminderStatus
import org.onekash.kashcal.data.db.entity.ScheduledReminder
import org.onekash.kashcal.domain.reader.EventReader
import org.onekash.kashcal.util.DateTimeUtils
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Rings the reminders that came due while nothing could ring them: the phone was off, restarting or
 * not yet unlocked after a restart, or the app was stopped. Their rows are still pending, but a
 * reboot or a force stop took their alarms, and every scan arms only what is ahead.
 */
@Singleton
class MissedReminders @Inject constructor(
    private val reminderScheduler: ReminderScheduler,
    private val scheduledRemindersDao: ScheduledRemindersDao,
    private val eventReader: EventReader,
    private val occurrencesDao: OccurrencesDao,
) {
    private companion object {
        // Leaves the alarm that started this process time to show its own reminder
        const val RING_DELAY_MS = 10_000L
        const val KEEP_MS = 24 * 60 * 60 * 1000L
    }

    /**
     * Sets an alarm a few seconds ahead for each occurrence with a missed reminder that isn't over
     * or cancelled; a snoozed reminder, which the user asked for, rings after the end too, for
     * [KEEP_MS]. An occurrence rings once, by its latest missed reminder; the earlier ones count as
     * shown. The alarm takes the usual way through ReminderAlarmReceiver, with all its checks. A
     * missed reminder no longer of use is deleted once [KEEP_MS] old, or every start would read it.
     *
     * A reminder whose own alarm started the process is pending here too until it is shown;
     * [ReminderScheduler.markAsFired] then cancels the second alarm. An own alarm still set for
     * later (an inexact one, or the old time of an all-day reminder after a time-zone change) is
     * cancelled, or it would ring again. A muted calendar's are left to the window scan, which
     * dismisses them.
     */
    suspend fun ring() {
        val now = System.currentTimeMillis()
        val (missed, useless) = scheduledRemindersDao.getAllPendingAfter(0L)
            .filter { it.triggerTime <= now }
            .partition { isOfUse(it, now) }
        useless.filter { it.triggerTime < now - KEEP_MS }.forEach { scheduledRemindersDao.deleteById(it.id) }
        for (rows in missed.groupBy { it.eventId to it.occurrenceTime }.values) {
            val latest = rows.maxBy { it.triggerTime }
            if (reminderScheduler.isCalendarMutedForReminder(latest)) continue
            rows.forEach { reminderScheduler.cancelAlarm(it.id) }
            (rows - latest).forEach { reminderScheduler.markAsFired(it.id) }
            reminderScheduler.scheduleAlarm(latest.id, now + RING_DELAY_MS, late = true)
            // Shown between the read and the alarm just set, so its cancel came too early
            if (reminderScheduler.getReminder(latest.id)?.status == ReminderStatus.FIRED) {
                reminderScheduler.cancelAlarm(latest.id, late = true)
            }
        }
    }

    private suspend fun isOfUse(reminder: ScheduledReminder, now: Long): Boolean {
        val event = eventReader.getEventById(reminder.eventId) ?: return false
        if (event.status == "CANCELLED") return false
        // A changed occurrence's row belongs to its series and is found by its link
        val occurrence = if (event.isException) {
            occurrencesDao.getByExceptionEventId(event.id)
        } else {
            occurrencesDao.getOccurrenceNearTime(event.id, reminder.occurrenceTime)
        }
        if (occurrence == null || occurrence.isCancelled) return false
        val snoozed = reminder.status == ReminderStatus.SNOOZED && reminder.triggerTime >= now - KEEP_MS
        return snoozed || endOf(occurrence, event.isAllDay) > now
    }

    /** Returns when [occurrence] is over for the user: an all-day one, stored in UTC dates, at the end of its last day here. */
    private fun endOf(occurrence: Occurrence, isAllDay: Boolean): Long {
        if (!isAllDay) return occurrence.endTs
        val zone = ZoneId.systemDefault()
        return DateTimeUtils.eventTsToLocalDate(occurrence.endTs, isAllDay = true, zone)
            .plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    }
}
