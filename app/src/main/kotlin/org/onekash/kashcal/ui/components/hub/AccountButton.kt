package org.onekash.kashcal.ui.components.hub

import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.onekash.kashcal.R
import org.onekash.kashcal.ui.components.formatBadgeCount
import org.onekash.kashcal.ui.components.overflowContentDescription

/**
 * Shows the avatar that opens the account hub: the user's initials, or a neutral glyph when
 * unset, with a count badge when [pendingInvitesCount] > 0. Tapping calls [onClick]. The
 * accessibility label comes from [overflowContentDescription], so the announcement and badge
 * never disagree on the count, and TalkBack still announces it as "More menu".
 */
@Composable
internal fun AccountButton(
    pendingInvitesCount: Int,
    userInitials: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = overflowContentDescription(
        count = pendingInvitesCount,
        baseLabel = stringResource(R.string.menu_more),
        withInvitesLabel = pluralStringResource(R.plurals.menu_more_with_invites, pendingInvitesCount, pendingInvitesCount),
    )
    InvitesBadge(pendingInvitesCount, iconSize = 30.dp, modifier = modifier) {
        IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = description }) {
            AccountAvatar(initials = userInitials, size = 30.dp, fontSize = 13.sp)
        }
    }
}

/**
 * Shows [button], a 48 dp icon button, with [count] waiting invitations as a badge on the corner
 * of its [iconSize] icon, or alone for none.
 *
 * The badge lies over the button, whose round clip would cut it, and keeps its size at large
 * fonts, so it stays clear of the title beside the menu button. Screen readers get the count from
 * the button's own label ([labelWithInvites]).
 */
@Composable
internal fun InvitesBadge(count: Int, iconSize: Dp, modifier: Modifier = Modifier, button: @Composable () -> Unit) {
    val inset = (48.dp - iconSize) / 2
    BadgedBox(
        modifier = modifier,
        badge = {
            formatBadgeCount(count)?.let { number ->
                Badge(Modifier.offset(x = -inset, y = inset).clearAndSetSemantics {}) {
                    with(LocalDensity.current) { Text(number, fontSize = 11.dp.toSp(), lineHeight = 16.dp.toSp()) }
                }
            }
        },
    ) { button() }
}

/**
 * Returns what a screen reader says for a button labelled [label] that carries an [InvitesBadge]:
 * the label, and the count when invitations wait. Put together from words every language has.
 */
@Composable
internal fun labelWithInvites(label: String, count: Int): String =
    if (count > 0) "$label, ${stringResource(R.string.menu_invites)}: $count" else label
