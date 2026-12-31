package org.onekash.kashcal.util

import android.content.Intent
import org.onekash.kashcal.widget.ACTION_GO_TO_DATE
import org.onekash.kashcal.widget.EXTRA_ACTION

/**
 * Takes the date out of an intent that has already sent the calendar to one: a widget's day, or a
 * link to a time in the phone's calendar. Android hands an activity the intent it once started with
 * when it builds the activity again ([rebuilt]) and when the user opens it from Recents after
 * closing it, and the calendar would jump back to that date. Any other intent stays as it is.
 */
fun Intent.forgetUsedDate(rebuilt: Boolean) {
    val fromRecents = flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
    if (!rebuilt && !fromRecents) return
    if (getStringExtra(EXTRA_ACTION) == ACTION_GO_TO_DATE) {
        removeExtra(EXTRA_ACTION)
    } else if (CalendarIntentParser.parseCalendarContractUri(this) is CalendarContractAction.GoToDate) {
        data = null
    }
}
