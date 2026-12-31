package org.onekash.kashcal.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.ui.shared.EventColorPalette
import org.onekash.kashcal.ui.shared.contrastRatio
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests the black dark theme: which colors it replaces, that text stays readable on every raised
 * surface with any accent, and that [KashCalTheme] uses it in the dark face only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class BlackSchemeTest {

    @get:Rule
    val rule = createComposeRule()

    private fun hex(color: Color) = "%06X".format(color.toArgb() and 0xFFFFFF)

    /** The dark schemes the app can start from: every accent, and Android 17's own default colors. */
    private val darkSchemes: Map<String, ColorScheme> =
        EventColorPalette.allCss3Colors.associate { it.name to accentColorScheme(it.argb, dark = true) } +
            mapOf(
                "white" to accentColorScheme(0xFFFFFFFF.toInt(), dark = true),
                "black" to accentColorScheme(0xFF000000.toInt(), dark = true),
                "baseline" to darkColorScheme(),
                "wallpaper" to darkColorScheme(
                    primary = Color(0xFFB8C6EE), primaryContainer = Color(0xFF445274), secondaryContainer = Color(0xFF353B4D),
                    tertiary = Color(0xFFEDD8FF), tertiaryContainer = Color(0xFFE1C8F8),
                    onSurfaceVariant = Color(0xFFA9AAB5), outline = Color(0xFF73757F),
                ),
            )

    @Test
    fun `the page is black, text is white and everything raised is a plain grey`() {
        val s = darkSchemes.getValue("baseline").withBlackPage()

        assertEquals(List(4) { "010101" }, listOf(s.background, s.surface, s.surfaceDim, s.surfaceContainerLowest).map(::hex))
        assertEquals(listOf("FFFFFF", "FFFFFF"), listOf(s.onBackground, s.onSurface).map(::hex))
        assertEquals(
            listOf("171719", "252527", "2E2E30", "3A3A3C"),
            listOf(s.surfaceContainerLow, s.surfaceContainerHigh, s.surfaceContainer, s.surfaceContainerHighest).map(::hex)
        )
        // A wallpaper's tint would show beside those greys.
        assertEquals(listOf("3A3A3C", "A9A9A9", "484848"), listOf(s.surfaceVariant, s.onSurfaceVariant, s.outlineVariant).map(::hex))
    }

    @Test
    fun `the accents stay the scheme's own`() {
        for ((name, scheme) in darkSchemes) {
            val s = scheme.withBlackPage()
            assertEquals(name, scheme.primary, s.primary)
            if (name != "black") {
                assertEquals(name, scheme.primaryContainer, s.primaryContainer)
                assertEquals(name, scheme.secondaryContainer, s.secondaryContainer)
            }
            assertEquals(name, scheme.error, s.error)
            assertEquals(name, scheme.inverseSurface, s.inverseSurface)
        }
    }

    @Test
    fun `the black accent's containers can be told from the page`() {
        val s = darkSchemes.getValue("black").withBlackPage()

        for (container in listOf(s.primaryContainer, s.secondaryContainer, s.tertiaryContainer)) assertEquals("3A3A3C", hex(container))
        assertTrue(contrastRatio(s.onPrimaryContainer, s.primaryContainer) >= 4.5)
        assertTrue(contrastRatio(s.onSecondaryContainer, s.secondaryContainer) >= 4.5)
        assertTrue(contrastRatio(s.onTertiaryContainer, s.tertiaryContainer) >= 4.5)
    }

    @Test
    fun `text and outlines stand out from every surface with any accent`() {
        val weak = mutableListOf<String>()
        for ((name, scheme) in darkSchemes) {
            val s = scheme.withBlackPage()
            val surfaces = mapOf(
                "page" to s.surface, "low" to s.surfaceContainerLow, "container" to s.surfaceContainer,
                "high" to s.surfaceContainerHigh, "highest" to s.surfaceContainerHighest,
            )
            for ((where, surface) in surfaces) {
                fun check(what: String, color: Color, least: Double) {
                    val ratio = contrastRatio(color, surface)
                    if (ratio < least) weak += "$name: $what on $where %.2f, needs %.1f".format(ratio, least)
                }
                check("text", s.onSurface, 4.5)
                check("secondary text", s.onSurfaceVariant, 4.5)
                check("accent text", s.primary, 4.5)
                check("error text", s.error, 4.5)
                check("outline", s.outline, 3.0)
            }
        }
        assertTrue(weak.joinToString("\n"), weak.isEmpty())
    }

    @Test
    fun `a reply band's texts can be read on a sheet with any accent`() {
        val weak = mutableListOf<String>()
        for ((name, scheme) in darkSchemes) {
            val s = scheme.withBlackPage()
            for ((role, color, container) in listOf(
                Triple("going", s.primary, s.primaryContainer),
                Triple("maybe", s.tertiary, s.tertiaryContainer),
                Triple("declined", s.error, s.errorContainer),
            )) {
                val band = s.bandFill(color, container).compositeOver(s.surfaceContainerLow)
                for ((what, text) in listOf("title" to color, "Change" to s.primary, "names" to s.onSurfaceVariant)) {
                    val ratio = contrastRatio(text, band)
                    if (ratio < 4.5) weak += "$name: $what on $role %.2f".format(ratio)
                }
            }
        }
        assertTrue(weak.joinToString("\n"), weak.isEmpty())
    }

    @Test
    fun `a text button in a note can be read with any accent and is the accent where that can be read`() {
        val light = EventColorPalette.allCss3Colors.associate { it.name to accentColorScheme(it.argb, dark = false) } +
            mapOf(
                "white" to accentColorScheme(0xFFFFFFFF.toInt(), dark = false),
                "black" to accentColorScheme(0xFF000000.toInt(), dark = false),
                "baseline" to lightColorScheme(),
            )
        for ((name, s) in darkSchemes.mapValues { it.value.withBlackPage() }.toList() + light.toList()) {
            val label = s.accentOn(s.secondaryContainer, s.onSecondaryContainer)
            assertTrue("$name: ${contrastRatio(label, s.secondaryContainer)}", contrastRatio(label, s.secondaryContainer) >= 4.5)
        }
        for (s in listOf(darkSchemes.getValue("baseline").withBlackPage(), light.getValue("baseline"))) {
            assertEquals(s.primary, s.accentOn(s.secondaryContainer, s.onSecondaryContainer))
        }
    }

    @Test
    fun `only a fill the black page would swallow gets an edge`() {
        val dark = darkSchemes.getValue("baseline").withBlackPage()

        for (color in listOf(0xFF000000, 0xFF1A1A1A, 0xFF000080)) assertEquals(dark.outline, (dark.edgeOnPage(Color(color))?.brush as? SolidColor)?.value)
        for (color in listOf(0xFF007C67, 0xFFFF0000, 0xFFFFFFFF)) assertNull(dark.edgeOnPage(Color(color)))
        for (color in listOf(0xFF000000, 0xFFFFFFFF)) assertNull(lightColorScheme().edgeOnPage(Color(color)))
    }

    @Test
    fun `texts can be read on what is chosen, on a sheet and on the page, with any accent`() {
        val weak = mutableListOf<String>()
        for ((name, scheme) in darkSchemes) {
            val s = scheme.withBlackPage()
            for ((where, surface) in mapOf("page" to s.surface, "sheet" to s.surfaceContainerLow, "dialog" to s.surfaceContainerHigh)) {
                val fill = s.accentTint(0.5f).compositeOver(surface)
                val texts = mutableMapOf("name" to s.onSurface, "tick" to s.primary)
                // No dialog has a second line under a chosen name.
                if (where != "dialog") texts["second line"] = s.onSurfaceVariant
                for ((what, text) in texts) {
                    val ratio = contrastRatio(text, fill)
                    if (ratio < 4.5) weak += "$name: $what on the $where %.2f".format(ratio)
                }
                if (contrastRatio(fill, surface) < 1.15) weak += "$name: the fill on the $where can't be told from it"
            }
        }
        assertTrue(weak.joinToString("\n"), weak.isEmpty())
    }

    @Test
    fun `in the light theme what is chosen keeps its color`() {
        val light = lightColorScheme()
        for (alpha in listOf(0.3f, 0.5f)) assertEquals(light.primaryContainer.copy(alpha = alpha), light.accentTint(alpha))
    }

    @Test
    fun `on a sheet the dark theme's page color gives way to the sheet's`() {
        val shown = mutableMapOf<String, ColorScheme>()
        rule.setContent {
            for (mode in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) {
                KashCalTheme(themeMode = mode) {
                    shown["$mode page"] = MaterialTheme.colorScheme
                    OnSheetSurface { shown["$mode sheet"] = MaterialTheme.colorScheme }
                }
            }
        }
        rule.waitForIdle()

        val dark = shown.getValue("${ThemeMode.DARK} sheet")
        assertEquals(dark.surfaceContainerLow, dark.surface)
        assertEquals(shown.getValue("${ThemeMode.DARK} page").primary, dark.primary)
        assertEquals(shown.getValue("${ThemeMode.LIGHT} page"), shown.getValue("${ThemeMode.LIGHT} sheet"))
    }

    @Test
    fun `a card on a sheet is lighter than the sheet in the dark theme and stays as it was in the light one`() {
        val dark = darkSchemes.getValue("baseline").withBlackPage()
        val light = lightColorScheme()

        assertTrue(dark.hasBlackPage && !light.hasBlackPage)
        assertEquals(dark.surfaceContainerHigh, dark.raisedCard)
        assertEquals(light.surface, light.raisedCard)
    }

    @Test
    fun `the theme is black in the dark face only, whatever the color source`() {
        val shown = mutableMapOf<String, ColorScheme>()
        rule.setContent {
            for (mode in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) for (source in ColorSource.entries) {
                KashCalTheme(themeMode = mode, colorSource = source) { shown["$mode $source"] = MaterialTheme.colorScheme }
            }
        }
        rule.waitForIdle()

        for (source in ColorSource.entries) {
            assertEquals("010101", hex(shown.getValue("${ThemeMode.DARK} $source").surface))
            assertTrue("light $source", contrastRatio(shown.getValue("${ThemeMode.LIGHT} $source").surface, Color.Black) > 15)
        }
    }
}
