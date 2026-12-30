package org.onekash.kashcal.ui.theme

import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography as MaterialTypography
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tests the type scale in Samsung's font, and what a phone without that font gets. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(manifest = Config.NONE, sdk = [34])
class SamsungSansTest {

    @get:Rule
    val rule = createComposeRule()

    private fun MaterialTypography.all(): List<TextStyle> = listOf(
        displayLarge, displayMedium, displaySmall, headlineLarge, headlineMedium, headlineSmall,
        titleLarge, titleMedium, titleSmall, bodyLarge, bodyMedium, bodySmall,
        labelLarge, labelMedium, labelSmall,
    )

    @Test
    fun `only the family and the letter spacing differ from the app's type scale`() {
        val expected = Typography.all().map { it.copy(fontFamily = SamsungSans, letterSpacing = 0.sp) }
        assertEquals(expected, SamsungTypography.all())
    }

    @Test
    fun `every weight is asked for by itself`() {
        assertEquals((100..900 step 100).toList(), (SamsungSans as FontListFontFamily).fonts.map { it.weight.weight })
    }

    @Test
    fun `the app's theme hands out this scale`() {
        lateinit var shown: MaterialTypography
        rule.setContent { KashCalTheme { shown = MaterialTheme.typography } }
        rule.waitForIdle()

        assertEquals(SamsungTypography.all(), shown.all())
    }

    @Test
    fun `a phone without Samsung's font draws every weight in the default one`() {
        val resolver = createFontFamilyResolver(RuntimeEnvironment.getApplication())
        for (weight in 100..900 step 100) for (style in listOf(FontStyle.Normal, FontStyle.Italic)) {
            val default = resolver.resolve(FontFamily.Default, FontWeight(weight), style).value
            assertSame("$weight $style", default, resolver.resolve(SamsungSans, FontWeight(weight), style).value)
        }
        assertEquals(Typeface.create(Typeface.DEFAULT, 700, false), samsungTypeface(700))
    }
}
