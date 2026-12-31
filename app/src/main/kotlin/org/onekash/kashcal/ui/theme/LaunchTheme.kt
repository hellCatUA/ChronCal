package org.onekash.kashcal.ui.theme

import android.app.Activity
import android.content.res.Resources
import org.onekash.kashcal.R

/** The style of the launch screen for this choice, or [Resources.ID_NULL] where the phone's theme decides. */
internal val ThemeMode.launchStyle: Int
    get() = when (forcedDark) {
        null -> Resources.ID_NULL
        true -> R.style.Theme_KashCal_LaunchDark
        false -> R.style.Theme_KashCal_LaunchLight
    }

/**
 * Has Android draw the launch screen for [mode] from the next start on. Android draws it before the
 * app runs and colors it for the phone's theme, so a dark app on a light phone opened with a white
 * flash. That flash stays when Android ended the app in the background and it is opened while it is
 * still in Recents: this choice is read only for a new start.
 *
 * `UiModeManager.setApplicationNightMode` would cover that too, but with it Android stops storing
 * the language chosen for the app, which is then lost when the phone restarts (Android 13 to 17).
 */
internal fun Activity.setLaunchTheme(mode: ThemeMode) = splashScreen.setSplashScreenTheme(mode.launchStyle)
