package org.onekash.kashcal.ui.components.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Tests that the count of waiting invitations is drawn whole over an icon button, which clips its
 * own content to a circle, and doesn't grow with the font. mdpi, so 1dp is 1px.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(manifest = Config.NONE, sdk = [34], qualifiers = "w384dp-h780dp-mdpi")
class InvitesBadgeTest {

    @get:Rule
    val rule = createComposeRule()

    private val badge = Color.Red

    private fun show(count: Int, fontScale: Float = 1f) {
        rule.setContent {
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(error = badge, onError = badge)) {
                Column {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(fontScale)) {
                        Box(Modifier.testTag("button").background(Color.White).padding(20.dp)) {
                            InvitesBadge(count, iconSize = 26.dp) {
                                IconButton(onClick = {}) { Box(Modifier.size(26.dp)) }
                            }
                        }
                    }
                    Box(Modifier.testTag("alone").background(Color.White).padding(20.dp)) {
                        Badge { Text("$count", fontSize = 11.sp, lineHeight = 16.sp) }
                    }
                }
            }
        }
    }

    /** The badge's pixels, letters included, as they share its color here. */
    private fun badgeArea(tag: String): Int {
        val pixels = rule.onNodeWithTag(tag).captureToImage().toPixelMap()
        return (0 until pixels.height).sumOf { y -> (0 until pixels.width).count { x -> pixels[x, y].run { red > 0.9f && green < 0.3f } } }
    }

    @Test
    fun `a two-digit count is drawn whole`() {
        show(12)

        assertTrue(badgeArea("alone") > 200)
        assertEquals(badgeArea("alone").toFloat(), badgeArea("button").toFloat(), 6f)
    }

    @Test
    fun `a large font leaves it the same size`() {
        show(12, fontScale = 2f)

        // To a pixel of its width: the letters are rounded at another density.
        assertEquals(badgeArea("alone").toFloat(), badgeArea("button").toFloat(), 17f)
    }

    @Test
    fun `no invitations, no badge`() {
        show(0)

        assertEquals(0, badgeArea("button"))
    }
}
