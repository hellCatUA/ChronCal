package org.onekash.kashcal.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/**
 * Holds the app's outbound web links, so screens don't duplicate them, and a launcher for them.
 *
 * [openUrl] catches [ActivityNotFoundException], so a device or profile with no browser
 * (managed work profile, kiosk build) never crashes when a link is tapped.
 */
object ExternalLinks {

    const val HOME = "https://kashcal.onekash.org/"
    const val DONATE = "https://kashcal.onekash.org/donate/"
    const val PRIVACY = "https://kashcal.onekash.org/docs/privacy/overview"
    const val HELP = "https://kashcal.onekash.org/docs/category/get-help"
    const val BOOKING = "https://kashcal.onekash.org/booking/"
    const val ONEKASH_LABS = "https://onekash.org/"
    const val KASHPASS = "https://kashpass.onekash.org/"
    const val KASHCAKE = "https://kashcake.onekash.org/"
    const val SOURCE = "https://github.com/hellCatUA/ChronCal"

    /**
     * Whether to show what the maker of KashCal offers: the KashCal Booking waitlist, the other
     * OneKash Labs apps and the donation prompts outside About. ChronCal is built from KashCal but
     * isn't theirs, so they are off. The code behind the flag stays as KashCal has it, which keeps
     * merging KashCal's updates easy.
     */
    const val SHOW_KASHCAL_OFFERS = false

    /**
     * Opens [url] in an external handler, or logs and returns false when none exists. Adds
     * [Intent.FLAG_ACTIVITY_NEW_TASK] so it works from a non-Activity context too.
     */
    fun openUrl(context: Context, url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w("ExternalLinks", "No handler for $url")
            false
        }
    }
}
