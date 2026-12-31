package org.onekash.kashcal.ui.theme

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import org.onekash.kashcal.data.preferences.KashCalDataStore

private val DarkColorScheme = darkColorScheme(
    primary = Purple80,
    secondary = PurpleGrey80,
    tertiary = Pink80
)

private val LightColorScheme = lightColorScheme(
    primary = Purple40,
    secondary = PurpleGrey40,
    tertiary = Pink40
)

@Composable
fun KashCalTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    colorSource: ColorSource = ColorSource.DYNAMIC,
    accentSeed: Int = KashCalDataStore.ACCENT_SEED_DEFAULT,
    content: @Composable () -> Unit
) {
    val darkTheme = themeMode.isDark(isSystemInDarkTheme())

    val colorScheme = when {
        // Seed source. WCAG AA holds for every selectable seed (`AccentSchemeTest`).
        colorSource == ColorSource.SEED -> accentColorScheme(accentSeed, darkTheme)
        // Dynamic source: Material You on Android 12+, the baseline scheme below that.
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }.let { if (darkTheme) it.withBlackPage() else it }

    // Set the status and navigation bar icon colors from the app's face, not the OS setting:
    // forcing Light on a dark-mode phone, or Dark on a light one, would leave the icons nearly
    // invisible against the app's bars. Keyed on darkTheme, so it writes when the face flips (or
    // the view or activity changes), not on every recomposition.
    // Keyed on the configuration too: when the phone is turned, enableEdgeToEdge sets the icons
    // for the OS setting again.
    val view = LocalView.current
    val activity = LocalActivity.current
    if (!view.isInEditMode && activity != null) {
        LaunchedEffect(darkTheme, view, activity, LocalConfiguration.current) {
            WindowCompat.getInsetsController(activity.window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
        LaunchedEffect(themeMode, activity) { activity.setLaunchTheme(themeMode) }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SamsungTypography,
        content = content
    )
}
