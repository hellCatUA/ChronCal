package org.onekash.kashcal.reminder.scheduler

import android.util.Log
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sets the reminder alarms again once per process start, and rings the reminders missed meanwhile.
 *
 * A force stop clears an app's alarms and leaves its reminder rows. Android 15 and later send
 * BOOT_COMPLETED once the app is opened again, which
 * [org.onekash.kashcal.reminder.receiver.BootCompletedReceiver] handles; before Android 15 nothing
 * tells the app, and its reminders would stay silent until the daily refresh. An alarm that is
 * still set is replaced with itself, so a start that lost nothing changes nothing.
 *
 * Its collaborators are built on first use, off the main thread.
 */
@Singleton
class ReminderAlarmReconciler @Inject constructor(
    private val reminderScheduler: Lazy<ReminderScheduler>,
    private val missedReminders: Lazy<MissedReminders>,
) {
    /**
     * Arms the stored pending and snoozed reminders (the scan alone would leave out a snoozed one,
     * whose own time has passed), then rings the missed ones ([MissedReminders]), then arms those
     * an event has with no row yet. In that order, since Android caps an app's alarms and the scan
     * may take the last one. A failure is logged: the caller is a bare launch at start, where a
     * throw would crash the process.
     */
    suspend fun reconcile() {
        try {
            reminderScheduler.get().rescheduleAllPending()
            missedReminders.get().ring()
            reminderScheduler.get().scheduleUpcomingReminders()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not set the reminder alarms at start, ReminderRefreshWorker will", e)
        }
    }

    private companion object {
        const val TAG = "ReminderAlarmReconciler"
    }
}
