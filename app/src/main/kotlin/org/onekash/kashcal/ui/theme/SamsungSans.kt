package org.onekash.kashcal.ui.theme

import android.graphics.Typeface
import androidx.compose.material3.Typography as MaterialTypography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The name Samsung gives its own typeface in the phone's font list: One UI Sans since One UI 6. */
private const val SAMSUNG_FAMILY = "sec"

/**
 * Samsung's typeface, taken from the phone; the app ships no font file. On a phone without it, or
 * with another font style chosen in the phone's settings, Compose uses the default font instead.
 *
 * All nine weights are listed because Compose picks only among declared fonts: with Regular alone,
 * Medium text would be drawn as Regular.
 */
val SamsungSans: FontFamily = FontFamily(
    (100..900 step 100).map { Font(DeviceFontFamilyName(SAMSUNG_FAMILY), FontWeight(it)) }
)

/** The app's type scale in [SamsungSans], without Material's extra letter spacing, as in One UI. */
val SamsungTypography: MaterialTypography = with(Typography) {
    MaterialTypography(
        displayLarge = displayLarge.inSamsungSans(),
        displayMedium = displayMedium.inSamsungSans(),
        displaySmall = displaySmall.inSamsungSans(),
        headlineLarge = headlineLarge.inSamsungSans(),
        headlineMedium = headlineMedium.inSamsungSans(),
        headlineSmall = headlineSmall.inSamsungSans(),
        titleLarge = titleLarge.inSamsungSans(),
        titleMedium = titleMedium.inSamsungSans(),
        titleSmall = titleSmall.inSamsungSans(),
        bodyLarge = bodyLarge.inSamsungSans(),
        bodyMedium = bodyMedium.inSamsungSans(),
        bodySmall = bodySmall.inSamsungSans(),
        labelLarge = labelLarge.inSamsungSans(),
        labelMedium = labelMedium.inSamsungSans(),
        labelSmall = labelSmall.inSamsungSans(),
    )
}

private fun TextStyle.inSamsungSans() = copy(fontFamily = SamsungSans, letterSpacing = 0.sp)

/** The same font for text drawn on a native canvas. */
fun samsungTypeface(weight: Int): Typeface =
    Typeface.create(Typeface.create(SAMSUNG_FAMILY, Typeface.NORMAL), weight, false)
