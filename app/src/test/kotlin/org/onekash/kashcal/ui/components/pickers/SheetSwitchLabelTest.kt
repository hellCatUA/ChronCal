package org.onekash.kashcal.ui.components.pickers

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.ui.shared.EventColorPalette
import org.onekash.kashcal.ui.shared.contrastRatio
import org.onekash.kashcal.ui.theme.ColorSource
import org.onekash.kashcal.ui.theme.KashCalTheme
import org.onekash.kashcal.ui.theme.ThemeMode
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests that the small "Starts" of the date sheet's chosen half can be read with any accent. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SheetSwitchLabelTest {

    @get:Rule
    val rule = createComposeRule()

    private var theme by mutableStateOf(ThemeMode.DARK)
    private var accent by mutableStateOf(EventColorPalette.allCss3Colors.first())
    private lateinit var scheme: ColorScheme

    private fun show() {
        rule.setContent {
            KashCalTheme(themeMode = theme, colorSource = ColorSource.SEED, accentSeed = accent.argb) {
                scheme = MaterialTheme.colorScheme
                SheetSwitch(DateSelectionMode.START, "Starts", "18 January", "Ends", "19 January", onFlip = {})
            }
        }
        rule.waitForIdle()
    }

    private fun colorOf(label: String): Color {
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single().layoutInput.style.color
    }

    @Test
    fun `in the dark theme the chosen half's label can be read with any accent`() {
        show()
        val weak = mutableListOf<String>()
        for (color in EventColorPalette.allCss3Colors) {
            accent = color
            rule.waitForIdle()
            val fill = scheme.secondaryContainer
            val ratio = contrastRatio(colorOf("Starts").compositeOver(fill), fill)
            if (ratio < 4.5) weak += "${color.name} %.2f".format(ratio)
        }
        assertTrue(weak.joinToString(), weak.isEmpty())
    }

    @Test
    fun `the other half and the light theme keep the fainter label`() {
        show()
        assertEquals(scheme.onSurfaceVariant.copy(alpha = 0.8f), colorOf("Ends"))

        theme = ThemeMode.LIGHT
        rule.waitForIdle()
        assertEquals(scheme.onSecondaryContainer.copy(alpha = 0.8f), colorOf("Starts"))
    }
}
