package com.mpx.player.ui.screens.local

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mpx.player.ui.components.MpxBadge
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.MpxSpaceS
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

/**
 * One level of the Local path visualizer (#146). [onClick] is null for the
 * current level (rendered as plain text); a non-null [onClick] makes the
 * segment a blue, tappable link back to that level.
 */
data class PathSegment(
    val label: String,
    val onClick: (() -> Unit)? = null,
)

/**
 * Local's path visualizer / breadcrumb (#146, root label renamed to
 * "Home" by #170). When [trailingText] (e.g. "25 folders • 339 videos") is
 * provided, it sits attached directly under the header title so it reads as
 * part of the header rather than floating detached in the opposite corner.
 */
@Composable
fun LocalPathBreadcrumb(
    segments: List<PathSegment>,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    badgeText: String? = null,
) {
    val verticalSegPadding = if (trailingText != null) 6.dp else 14.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MpxSpaceL)
            .padding(top = if (trailingText != null) 8.dp else 0.dp, bottom = if (trailingText != null) 8.dp else 0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            segments.forEachIndexed { index, segment ->
                if (index > 0) {
                    Text(
                        text = "/",
                        style = MaterialTheme.typography.titleSmall,
                        color = MpxTheme.colors.textMuted,
                        modifier = Modifier.padding(horizontal = MpxSpaceS),
                    )
                }
                val onClick = segment.onClick
                if (onClick != null) {
                    Box(
                        modifier = Modifier
                            .clip(MpxShapes.small)
                            .mpxFocusHighlight(MpxShapes.small)
                            .clickable(onClick = onClick)
                            .padding(horizontal = 6.dp, vertical = verticalSegPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = segment.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MpxTheme.colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    // Current level: plain text, flexes (without filling) so a
                    // long folder name ellipsizes instead of pushing the badge
                    // — or the row — off-screen.
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(horizontal = 6.dp, vertical = verticalSegPadding),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = segment.label,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MpxTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (badgeText != null) {
                Spacer(modifier = Modifier.weight(1f))
                MpxBadge(text = badgeText, highlighted = true)
            }
        }
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = MpxTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp),
            )
        }
    }
}
