package org.onekash.kashcal.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shows the calendar's top bar in Samsung Calendar's order: one button, the title right after it,
 * and [actions] at the far end, every icon in the text's own color.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarTopBar(
    title: @Composable () -> Unit,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        // Starts 62 dp from the edge; the bar's own padding would make it 65.
        title = { Box(Modifier.offset(x = (-3).dp)) { title() } },
        navigationIcon = navigationIcon,
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(actionIconContentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 8.dp),
    )
}

/**
 * Shows the title of a [CalendarTopBar] on one line, in letters of [fontSize]. A title wider than
 * the room between the buttons (a long month with its year, a large font) gets smaller letters,
 * and only then an ellipsis.
 */
@Composable
internal fun CalendarTopBarTitle(text: String, modifier: Modifier = Modifier, fontSize: TextUnit = 24.sp) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = fontSize),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
