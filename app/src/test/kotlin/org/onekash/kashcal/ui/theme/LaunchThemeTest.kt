package org.onekash.kashcal.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.view.ContextThemeWrapper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboSplashScreen

/** Tests that the launch screen, which Android draws by itself, is in the theme chosen in the app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LaunchThemeTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = RuntimeEnvironment.getApplication()

    /** The launch screen's color for [mode], read from its style the way Android does. */
    private fun launchColor(mode: ThemeMode): Int =
        ContextThemeWrapper(context, mode.launchStyle)
            .obtainStyledAttributes(intArrayOf(android.R.attr.windowSplashScreenBackground)).getColor(0, 0)

    /** The color a phone in its [night] or light theme gives the launch screen without this. */
    private fun phonesColor(night: Int): Int {
        val phone = Configuration(context.resources.configuration).apply { uiMode = night }
        return context.createConfigurationContext(phone).getColor(R.color.window_page)
    }

    private fun assertLaunchesInTheChosenTheme() {
        assertEquals(phonesColor(Configuration.UI_MODE_NIGHT_YES), launchColor(ThemeMode.DARK))
        assertEquals(phonesColor(Configuration.UI_MODE_NIGHT_NO), launchColor(ThemeMode.LIGHT))
        assertNotEquals(launchColor(ThemeMode.DARK), launchColor(ThemeMode.LIGHT))
    }

    @Test
    @Config(qualifiers = "notnight")
    fun `on a light phone the launch screen has the chosen theme's colors`() = assertLaunchesInTheChosenTheme()

    @Test
    @Config(qualifiers = "night")
    fun `on a dark phone the launch screen has the chosen theme's colors`() = assertLaunchesInTheChosenTheme()

    @Test
    fun `Android is told the theme at the start and every change of it`() {
        fun told() = (rule.activity.splashScreen as RoboSplashScreen).splashScreenTheme
        var mode by mutableStateOf(ThemeMode.DARK)
        rule.setContent { KashCalTheme(themeMode = mode) {} }
        rule.waitForIdle()
        assertEquals(R.style.Theme_KashCal_LaunchDark, told())

        mode = ThemeMode.LIGHT
        rule.waitForIdle()
        assertEquals(R.style.Theme_KashCal_LaunchLight, told())

        // None of its own for the phone's theme: then the manifest's follows the phone.
        mode = ThemeMode.SYSTEM
        rule.waitForIdle()
        assertEquals(Resources.ID_NULL, told())
    }
}
