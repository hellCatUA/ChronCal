package org.onekash.kashcal.ui.screens.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.onekash.kashcal.R
import org.onekash.kashcal.ui.appicon.AppIconPreset
import org.onekash.kashcal.ui.theme.accentTint
import java.time.LocalDate

/**
 * Shows the launcher icon picker; picking a row calls [onPresetSelect] and then [onDismiss].
 *
 * Layout: the icon options as one uninterrupted list, a divider, and an inline note on what
 * switching does. The note stays in the sheet instead of a blocking dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppIconSheet(
    sheetState: SheetState,
    currentPreset: AppIconPreset,
    onPresetSelect: (AppIconPreset) -> Unit,
    onDismiss: () -> Unit,
) {
    // The date icon's row previews today's number; read once for the sheet's lifetime.
    val today = remember { LocalDate.now() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp)
                // Groups the icon option rows for TalkBack "N of M"; the info note isn't
                // selectable, so it stays outside the radio group.
                .selectableGroup(),
        ) {
            Text(
                text = stringResource(R.string.settings_app_icon),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )

            AppIconPreset.entries.forEach { preset ->
                AppIconOptionRow(
                    preset = preset,
                    today = today,
                    isSelected = currentPreset == preset,
                    onSelect = {
                        onPresetSelect(preset)
                        onDismiss()
                    },
                )
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(top = 8.dp),
            )

            // What to expect when switching.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, top = 16.dp, end = 24.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp).padding(top = 2.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.app_icon_switch_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AppIconOptionRow(
    preset: AppIconPreset,
    today: LocalDate,
    isSelected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Radio-button role + selected state so TalkBack announces the choice and its
            // group position, not just the label (the checkmark alone is a sighted-only cue).
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect)
            .background(
                if (isSelected) MaterialTheme.colorScheme.accentTint(0.3f)
                else Color.Transparent,
            )
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Composites the adaptive icon's foreground over its background color, as
            // AppLockVeil does: painterResource can't inflate the adaptive-icon XML itself.
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colorResource(R.color.ic_launcher_background)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(preset.previewForegroundFor(today)),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(AppIconPreset.PREVIEW_FOREGROUND_SCALE),
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = stringResource(preset.labelRes),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                // Decorative: the row's radio-button selected state already announces selection.
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
