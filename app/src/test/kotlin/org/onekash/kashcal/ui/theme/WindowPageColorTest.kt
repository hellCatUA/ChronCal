package org.onekash.kashcal.ui.theme

import android.graphics.Color
import android.util.TypedValue
import android.view.ContextThemeWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Tests the color of the window itself, which Android shows at launch before the app draws: the
 * page's black at night, Material's light background by day.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WindowPageColorTest {

    /** Resolves [attribute] in the app's theme the way the window does. */
    private fun resolve(attribute: Int) = TypedValue().also {
        val themed = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_KashCal)
        check(themed.theme.resolveAttribute(attribute, it, true))
    }

    @Test
    @Config(qualifiers = "night")
    fun `at night the window is as black as the page`() {
        assertEquals(Color.parseColor("#010101"), resolve(android.R.attr.windowBackground).data)
        assertEquals(Color.parseColor("#010101"), resolve(android.R.attr.colorBackground).data)
    }

    @Test
    @Config(qualifiers = "notnight")
    fun `by day the window keeps Material's light background`() {
        assertEquals(Color.parseColor("#FEF7FF"), resolve(android.R.attr.windowBackground).data)
    }

    @Test
    @Config(qualifiers = "night")
    fun `the launch screen can find the color, which it does by resource id only`() {
        assertNotEquals(0, resolve(android.R.attr.windowBackground).resourceId)
    }
}
