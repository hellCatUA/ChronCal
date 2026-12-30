package org.onekash.kashcal.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp

/**
 * Fades the content out toward its top and bottom edge, over [edge] at each.
 *
 * It thins the content's own pixels rather than painting a color over them, so it fits whatever
 * lies behind: wheels are shown on sheets, menus and the event form's panels, and in the dark
 * theme each of those has a color of its own.
 */
internal fun Modifier.fadeVerticalEdges(edge: Dp): Modifier = this
    // Masked in a layer of its own, or the mask would cut through what is behind too.
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val stop = (edge.toPx() / size.height).coerceIn(0f, 0.5f)
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, stop to Color.Black, 1f - stop to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }
