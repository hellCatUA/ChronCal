package org.onekash.kashcal.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import java.time.DayOfWeek
import java.time.format.TextStyle

/**
 * Shows [day]'s letter above a column of days, the same for a weekday and a weekend day. A letter
 * alone can stand for two days, so screen readers get the full name; [spoken] false leaves that
 * out inside an item that says the whole date.
 */
@Composable
internal fun WeekdayLetter(day: DayOfWeek, modifier: Modifier = Modifier, spoken: Boolean = true) {
    val locale = LocalLocale.current.platformLocale
    val fullName = remember(day, locale) { day.getDisplayName(TextStyle.FULL_STANDALONE, locale) }
    Text(
        text = remember(day, locale) { AgendaWeekBarLogic.narrowWeekdayLetter(day) },
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        // Some languages have no single letter ("Sz", "Huw").
        maxLines = 1,
        softWrap = false,
        modifier = if (spoken) modifier.semantics { contentDescription = fullName } else modifier,
    )
}
