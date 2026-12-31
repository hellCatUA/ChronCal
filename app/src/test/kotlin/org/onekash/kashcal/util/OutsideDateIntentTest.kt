package org.onekash.kashcal.util

import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.widget.ACTION_GO_TO_DATE
import org.onekash.kashcal.widget.ACTION_GO_TO_TODAY
import org.onekash.kashcal.widget.ACTION_SHOW_EVENT
import org.onekash.kashcal.widget.EXTRA_ACTION
import org.onekash.kashcal.widget.EXTRA_DAY_CODE
import org.onekash.kashcal.widget.EXTRA_EVENT_ID
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests that [forgetUsedDate] takes only a date, and only out of an intent that was used before. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class OutsideDateIntentTest {

    private fun widgetDay() = Intent().putExtra(EXTRA_ACTION, ACTION_GO_TO_DATE).putExtra(EXTRA_DAY_CODE, 20270118)

    private fun link() = Intent(
        Intent.ACTION_VIEW,
        CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath("1800000000000").build()
    )

    @Test
    fun `an activity built again forgets a widget's day and a link to a time`() {
        val day = widgetDay().apply { forgetUsedDate(rebuilt = true) }
        assertFalse(day.hasExtra(EXTRA_ACTION))

        assertTrue(CalendarIntentParser.parseCalendarContractUri(link()) is CalendarContractAction.GoToDate)
        val link = link().apply { forgetUsedDate(rebuilt = true) }
        assertNull(CalendarIntentParser.parseCalendarContractUri(link))
        assertNull(link.data)
    }

    @Test
    fun `an app closed with back and opened from Recents forgets them too`() {
        val day = widgetDay().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        day.forgetUsedDate(rebuilt = false)
        assertFalse(day.hasExtra(EXTRA_ACTION))
    }

    @Test
    fun `a new tap keeps its date`() {
        for (intent in listOf(widgetDay().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), link())) {
            val before = intent.toUri(0)
            intent.forgetUsedDate(rebuilt = false)
            assertEquals(before, intent.toUri(0))
        }
    }

    @Test
    fun `any other intent stays as it is`() {
        val event = Intent().putExtra(EXTRA_ACTION, ACTION_SHOW_EVENT).putExtra(EXTRA_EVENT_ID, 7L)
        val today = Intent().putExtra(EXTRA_ACTION, ACTION_GO_TO_TODAY)
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val deviceEvent = Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("events").appendPath("5").build())
        val file = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://files/a.ics"), "text/calendar")

        for (intent in listOf(event, today, launcher, deviceEvent, file)) {
            val before = intent.toUri(0)
            intent.forgetUsedDate(rebuilt = true)
            assertEquals(before, intent.toUri(0))
        }
    }
}
