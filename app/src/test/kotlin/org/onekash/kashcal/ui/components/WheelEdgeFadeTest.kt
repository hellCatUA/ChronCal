package org.onekash.kashcal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tests that a wheel fades into whatever it lies on, with no band of another color at its edges. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(manifest = Config.NONE, sdk = [34], qualifiers = "w384dp-h780dp-mdpi")
class WheelEdgeFadeTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `the edges show the background and the middle the content`() {
        val sheet = Color(0xFF204060)
        rule.setContent {
            Box(Modifier.size(100.dp).background(sheet).testTag("wheel")) {
                Box(Modifier.fillMaxSize().fadeVerticalEdges(40.dp).background(Color.White))
            }
        }
        val pixels = rule.onNodeWithTag("wheel").captureToImage().toPixelMap()

        for (y in listOf(0, 99)) {
            assertEquals("red at $y", sheet.red, pixels[50, y].red, 0.03f)
            assertEquals("blue at $y", sheet.blue, pixels[50, y].blue, 0.03f)
        }
        assertEquals(Color.White, pixels[50, 50])
        // Halfway through the fade the two mix, and never go darker than the background.
        assertTrue("${pixels[50, 20]}", pixels[50, 20].red in 0.4f..0.8f)
        assertTrue((0..99).all { pixels[50, it].red >= sheet.red - 0.03f })
    }

    @Test
    fun `a wheel's own edges show what lies behind it`() {
        val sheet = Color(0xFF204060)
        rule.setContent {
            Box(Modifier.background(sheet).testTag("wheel")) {
                VerticalWheelPicker(items = (0..9).toList(), selectedItem = 5, onItemSelected = {}) { _, _ ->
                    Box(Modifier.fillMaxSize().background(Color.White))
                }
            }
        }
        val pixels = rule.onNodeWithTag("wheel").captureToImage().toPixelMap()

        val middle = pixels.width / 2
        for (y in listOf(0, pixels.height - 1)) assertEquals("red at $y", sheet.red, pixels[middle, y].red, 0.05f)
        assertTrue(pixels[middle, pixels.height / 2].red > 0.5f)
    }
}
