package org.onekash.kashcal.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.onekash.kashcal.R
import java.time.LocalDate

/**
 * Draws the app logo for the top app bar: a calendar page with [today]'s day of month. The caller
 * passes "go to today" as [onClick], so the logo doubles as the today button.
 *
 * The mark is a monochrome line drawing in the theme's on-surface color, so it follows light,
 * dark and dynamic color. It is the themed layer of the date icon (DAY_OUTLINE in
 * images/make_launcher_icons.py, on an 88x88 canvas); mirror any change to that here.
 */
@Composable
fun TopBarLogoButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    today: LocalDate = LocalDate.now(),
) {
    val description = stringResource(R.string.shortcut_today_long)
    val scheme = MaterialTheme.colorScheme
    // The page is dimmed so it sits below the toolbar title; the numeral stays at full
    // on-surface so the date is the focal point.
    val pageColor = scheme.onSurface.copy(alpha = 0.7f)
    val numeralColor = scheme.onSurface.toArgb()
    Canvas(
        modifier = modifier
            .size(size)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
    ) {
        val day = today.dayOfMonth
        val scale = this.size.width / 88f

        // One calendar page around the center (44,44), with two binding rings through its top edge.
        // A single path: drawn one by one, the see-through lines would show darker where they cross.
        val page = Path().apply {
            addRoundRect(
                RoundRect(
                    left = -18.75f * scale,
                    top = -19.25f * scale,
                    right = 18.75f * scale,
                    bottom = 20.25f * scale,
                    cornerRadius = CornerRadius(6.25f * scale, 6.25f * scale),
                )
            )
            for (x in listOf(-9.4f, 9.4f)) {
                moveTo(x * scale, -23f * scale)
                lineTo(x * scale, -14f * scale)
            }
        }
        translate(left = 44f * scale, top = 44f * scale) {
            drawPath(
                path = page,
                color = pageColor,
                style = Stroke(width = 3.5f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = numeralColor
                    textSize = 26f * scale
                    textAlign = android.graphics.Paint.Align.CENTER
                    typeface = android.graphics.Typeface.create(
                        android.graphics.Typeface.DEFAULT,
                        android.graphics.Typeface.BOLD,
                    )
                }
                // Baseline that centers the glyphs vertically in the part of the page below the
                // rings, whose middle is 2 below (0,0).
                val fm = paint.fontMetrics
                val baselineY = 2f * scale - (fm.ascent + fm.descent) / 2f
                canvas.nativeCanvas.drawText(day.toString(), 0f, baselineY, paint)
            }
        }
    }
}
