package org.onekash.kashcal.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.onekash.kashcal.ui.shared.contrastRatio

/**
 * Returns this dark scheme with the neutral colors of Samsung Calendar's dark theme: a black page,
 * white text, and raised surfaces and outlines in plain greys. The accents stay the scheme's own,
 * except the containers of the black accent, which would be part of the page.
 *
 * From low to high the greys are the side menu, sheets and settings cards; dialogs; menus, which
 * open over all of these; chips, filled fields and cards. Something drawn in `surface` is part of
 * the page, so inside a sheet or a dialog it shows as a black hole; use one of the containers there.
 */
internal fun ColorScheme.withBlackPage(): ColorScheme = copy(
    background = BlackPage,
    onBackground = Color.White,
    surface = BlackPage,
    onSurface = Color.White,
    surfaceDim = BlackPage,
    surfaceContainerLowest = BlackPage,
    surfaceContainerLow = Color(0xFF171719),
    surfaceContainer = Color(0xFF2E2E30),
    surfaceContainerHigh = Color(0xFF252527),
    surfaceContainerHighest = Highest,
    surfaceVariant = Highest,
    onSurfaceVariant = Color(0xFFA9A9A9),
    // Some wallpapers' outlines are too dark for the lightest grey, which carries a switch.
    outline = Color(0xFF8E8E93),
    outlineVariant = Color(0xFF484848),
    primaryContainer = primaryContainer.unlessBlack(),
    secondaryContainer = secondaryContainer.unlessBlack(),
    tertiaryContainer = tertiaryContainer.unlessBlack(),
    onTertiaryContainer = if (tertiaryContainer == Color.Black) Color.White else onTertiaryContainer,
)

/** Whether this is a dark scheme from [withBlackPage]. */
internal val ColorScheme.hasBlackPage: Boolean get() = surface == BlackPage

/**
 * The color of a card that lies on a sheet or over a scrim. It is `surface` in the light theme,
 * where that is the lightest color; on the black page a card in `surface` would be a hole.
 */
internal val ColorScheme.raisedCard: Color get() = if (hasBlackPage) surfaceContainerHigh else surface

/** The color of a sheet as tall as the screen: the page's own in the light theme, a sheet's on the black page. */
internal val ColorScheme.fullSheet: Color get() = if (hasBlackPage) surfaceContainerLow else surface

/** The edge of something that is filled with [color] and lies on the page, or null where the fill shows by itself. */
internal fun ColorScheme.edgeOnPage(color: Color): BorderStroke? =
    if (hasBlackPage && contrastRatio(color, surface) < 1.5) BorderStroke(1.dp, outline) else null

/**
 * The color of a text button on [container]: the accent, or the container's own [onContainer] where
 * the accent can't be read. The white and the black accent fill `secondaryContainer` with themselves.
 */
internal fun ColorScheme.accentOn(container: Color, onContainer: Color): Color =
    if (contrastRatio(primary, container) >= 4.5) primary else onContainer

/** The color of the week numbers beside a month; the light theme keeps KashCal's faint one. */
internal val ColorScheme.weekNumber: Color
    get() = if (hasBlackPage) Color(0xFFBABABA) else onSurface.copy(alpha = 0.4f)

/**
 * Returns the faint accent fill of what is chosen, such as a row in a list of options: the accent's
 * container at [lightAlpha] in the light theme, a tint of the accent itself on the black page. A
 * white or yellow accent has a container as light as itself, too light there under white text.
 */
internal fun ColorScheme.accentTint(lightAlpha: Float): Color =
    if (hasBlackPage) primary.copy(alpha = BLACK_PAGE_TINT) else primaryContainer.copy(alpha = lightAlpha)

/**
 * Returns the fill of a band that carries text in [role], the color [container] belongs to. On the
 * black page it is a faint tint of [role]: the containers of some palettes are too light there for
 * the band's text.
 */
internal fun ColorScheme.bandFill(role: Color, container: Color): Color =
    if (hasBlackPage) role.copy(alpha = BLACK_PAGE_TINT) else container.copy(alpha = 0.55f)

/**
 * Shows [content] with the sheet's color in place of the page's. Material mixes the colors of a
 * disabled switch over `surface`, so on a sheet they need the sheet's.
 */
@Composable
internal fun OnSheetSurface(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val onSheet = remember(scheme) { if (scheme.hasBlackPage) scheme.copy(surface = scheme.surfaceContainerLow) else scheme }
    MaterialTheme(colorScheme = onSheet, content = content)
}

private fun Color.unlessBlack(): Color = if (this == Color.Black) Highest else this

/** Strong enough to be seen on a sheet, faint enough for white and grey text with any accent. */
private const val BLACK_PAGE_TINT = 0.15f

private val BlackPage = Color(0xFF010101)
private val Highest = Color(0xFF3A3A3C)
