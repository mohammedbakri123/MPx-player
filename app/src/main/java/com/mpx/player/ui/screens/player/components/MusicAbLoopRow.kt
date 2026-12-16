package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionFast
import com.mpx.player.ui.theme.MpxMotionStandard
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.ui.theme.rememberReducedMotion

private val QuickActionsFavouriteColor = Color(0xFFE91E63)

/**
 * Compact quick-actions pill row for the music player: expandable A–B loop controls,
 * optional Switch-to-Video action when [hasVideoTrack] is true, Favourite, and Add-to-Playlist.
 */
@Composable
internal fun MusicQuickActionsRow(
    abLoopAMs: Long?,
    abLoopBMs: Long?,
    hasVideoTrack: Boolean,
    isFavourite: Boolean,
    onCycleAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit,
    onSwitchToVideo: () -> Unit,
    onToggleFavourite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    showAbLoop: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    var abExpanded by rememberSaveable { mutableStateOf(false) }
    val isAbActive = abLoopAMs != null || abLoopBMs != null
    val showExpandedAb = abExpanded || isAbActive

    val heartScale by animateFloatAsState(
        targetValue = if (isFavourite) 1.1f else 1.0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MpxMotionFast, easing = MpxEasingStandard)
        },
        label = "quickActionHeartScale",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp),
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .widthIn(min = maxWidth),
            horizontalArrangement = if (showAbLoop) Arrangement.SpaceBetween else Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showAbLoop) {
            AnimatedContent(
                targetState = showExpandedAb,
                transitionSpec = {
                    if (reducedMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (fadeIn(tween(MpxMotionFast, easing = MpxEasingStandard)) +
                            expandHorizontally(tween(MpxMotionStandard, easing = MpxEasingStandard)))
                            .togetherWith(
                                fadeOut(tween(MpxMotionFast, easing = MpxEasingStandard)) +
                                    shrinkHorizontally(tween(MpxMotionStandard, easing = MpxEasingStandard)),
                            )
                    }
                },
                label = "musicAbLoopExpand",
            ) { expanded ->
                if (expanded) {
                    AbLoopExpandedControls(
                        abLoopAMs = abLoopAMs,
                        abLoopBMs = abLoopBMs,
                        onCycleAbLoop = onCycleAbLoop,
                        onClearOrCollapse = {
                            if (isAbActive) {
                                onClearAbLoop()
                            }
                            abExpanded = false
                        },
                    )
                } else {
                    AbLoopCollapsedButton(
                        onClick = { abExpanded = true },
                    )
                }
            }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (hasVideoTrack) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .playerPillSurface(hideBackground = false, shape = CircleShape)
                            .mpxFocusHighlight(CircleShape)
                            .clickable(role = Role.Button, onClick = onSwitchToVideo)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OndemandVideo,
                                contentDescription = null,
                                tint = MpxTheme.colors.textPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.music_switch_to_video),
                                color = MpxTheme.colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onToggleFavourite,
                    modifier = Modifier
                        .size(36.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = if (isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(
                            if (isFavourite) {
                                R.string.player_cd_favourite_remove
                            } else {
                                R.string.player_cd_favourite_add
                            },
                        ),
                        tint = if (isFavourite) QuickActionsFavouriteColor else MpxTheme.colors.textSecondary,
                        modifier = Modifier
                            .size(21.dp)
                            .scale(heartScale),
                    )
                }

                IconButton(
                    onClick = onAddToPlaylist,
                    modifier = Modifier
                        .size(36.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = stringResource(R.string.music_menu_add_to_playlist),
                        tint = MpxTheme.colors.textSecondary,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AbLoopCollapsedButton(
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .playerPillSurface(hideBackground = false, shape = CircleShape)
            .mpxFocusHighlight(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Repeat,
                contentDescription = null,
                tint = MpxTheme.colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.music_ab_loop_active),
                color = MpxTheme.colors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AbLoopExpandedControls(
    abLoopAMs: Long?,
    abLoopBMs: Long?,
    onCycleAbLoop: () -> Unit,
    onClearOrCollapse: () -> Unit,
) {
    val isActive = abLoopAMs != null || abLoopBMs != null
    val cycleLabel = when {
        abLoopAMs == null -> stringResource(R.string.music_ab_loop_set_a)
        abLoopBMs == null -> "A ${formatTimeMs(abLoopAMs)} · ${stringResource(R.string.music_ab_loop_set_b)}"
        else -> "${formatTimeMs(abLoopAMs)} – ${formatTimeMs(abLoopBMs)}"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .height(34.dp)
                .playerPillSurface(hideBackground = false, shape = CircleShape)
                .then(
                    if (isActive) {
                        Modifier.background(MpxTheme.colors.primary.copy(alpha = 0.22f), CircleShape)
                    } else {
                        Modifier
                    },
                )
                .mpxFocusHighlight(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClick = if (abLoopAMs != null && abLoopBMs != null) onClearOrCollapse else onCycleAbLoop,
                )
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = cycleLabel,
                color = if (isActive) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                fontSize = 11.sp,
                fontFamily = if (isActive) FontFamily.Monospace else FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }

        Box(
            modifier = Modifier
                .size(34.dp)
                .playerPillSurface(hideBackground = false, shape = CircleShape)
                .mpxFocusHighlight(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.music_ab_loop_clear),
                    onClick = onClearOrCollapse,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.music_ab_loop_clear),
                tint = MpxTheme.colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
