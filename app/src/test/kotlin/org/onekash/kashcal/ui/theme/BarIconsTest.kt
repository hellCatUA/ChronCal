package org.onekash.kashcal.ui.theme

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests that the status bar icons still follow the theme chosen in the app after the phone is turned. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "notnight")
class BarIconsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `a dark app on a light phone keeps its light icons when the phone is turned`() {
        rule.runOnUiThread { rule.activity.enableEdgeToEdge() }
        rule.setContent { KashCalTheme(themeMode = ThemeMode.DARK) { Box(Modifier) } }
        rule.waitForIdle()
        fun darkIcons() = WindowCompat.getInsetsController(rule.activity.window, rule.activity.window.decorView).isAppearanceLightStatusBars
        assertEquals("before", false, darkIcons())

        rule.runOnUiThread {
            val turned = Configuration(rule.activity.resources.configuration).apply { orientation = Configuration.ORIENTATION_LANDSCAPE }
            rule.activity.window.decorView.dispatchConfigurationChanged(turned)
        }
        rule.waitForIdle()

        assertEquals("after", false, darkIcons())
    }
}
