package com.mpx.player.ui.components.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.BottomDockStyle
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.components.AsyncThumbnail
import com.mpx.player.ui.components.AsyncVideoThumbnail
import com.mpx.player.ui.components.mpxDockSurface
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.util.ThumbnailLoader
import java.util.Locale
import kotlin.math.abs

fun formatTimeMs(millis: Long): String {
    if (millis <= 0) return "00:00"
    val totalSeconds = millis / 1000
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

/**
 * Persistent mini-player bar directly wired to the mpv engine via [PlaybackCoordinator].
 * Matches the active [BottomDockStyle] (floating rounded card above Floating/Compact docks,
 * or full-width bar above Docked) with clean Play/Pause, Next, and Close controls.
 */
@Composable
fun MiniPlayer(
    playbackCoordinator: PlaybackCoordinator,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    onBoundsChanged: ((Rect) -> Unit)? = null,
    hideForMorph: Boolean = false,
    onVerticalDragDelta: ((Float) -> Unit)? = null,
    onVerticalDragEnd: ((velocityYPxPerSec: Float) -> Unit)? = null,
) {
    val state by playbackCoordinator.playbackState.collectAsState()
    val item = state.currentItem
    var showQueue by remember { mutableStateOf(false) }

    LaunchedEffect(item) {
        if (item == null) showQueue = false
    }

    if (showQueue && item != null) {
        QueueDialog(
            queue = state.queue,
            currentIndex = state.currentIndex,
            onDismiss = { showQueue = false },
            onSelect = { index ->
                showQueue = false
                playbackCoordinator.playLiveQueueItem(index)
            },
        )
    }

    var lastItem by remember { mutableStateOf<PlayableMedia?>(item) }
    if (item != null) lastItem = item
    val isTv = LocalIsTv.current
    val dockStyle = MpxTheme.appearance.bottomDockStyle
    val isFloatingCard = !isTv && dockStyle != BottomDockStyle.DOCKED

    val miniInsets = WindowInsets.navigationBars
        .union(WindowInsets.displayCutout)
        .only(
            if (isTv) WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
            else WindowInsetsSides.Horizontal,
        )

    AnimatedVisibility(
        visible = item != null,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = modifier,
    ) {
        val displayItem = item ?: lastItem ?: return@AnimatedVisibility

        val dragModifier = if (!displayItem.isVideo && onVerticalDragDelta != null && onVerticalDragEnd != null) {
            Modifier.pointerInput(displayItem.id, onVerticalDragDelta, onVerticalDragEnd) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockedVertical = false
                    val slop = viewConfiguration.touchSlop
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed || change.isConsumed) {
                            break
                        }
                        val delta = change.position - change.previousPosition
                        totalDx += delta.x
                        totalDy += delta.y
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        if (!lockedVertical) {
                            if (abs(totalDx) > slop && abs(totalDx) >= abs(totalDy)) {
                                break
                            }
                            if (totalDy < -slop && abs(totalDy) > abs(totalDx) * 1.2f) {
                                lockedVertical = true
                            }
                        }
                        if (lockedVertical) {
                            change.consume()
                            onVerticalDragDelta(delta.y)
                        }
                    }
                    if (lockedVertical) {
                        onVerticalDragEnd(velocityTracker.calculateVelocity().y)
                    }
                }
            }
        } else {
            Modifier
        }

        val outerModifier = if (isFloatingCard) {
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(miniInsets)
                .padding(start = 16.dp, end = 16.dp, top = 4.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(miniInsets)
        }

        Box(modifier = outerModifier) {
            val cardModifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    onBoundsChanged?.invoke(coords.boundsInRoot())
                }
                .graphicsLayer { alpha = if (hideForMorph) 0f else 1f }
                .then(dragModifier)

            MiniPlayerCardContent(
                state = state,
                displayItem = displayItem,
                playbackCoordinator = playbackCoordinator,
                isFloatingCard = isFloatingCard,
                onOpenPlayer = onOpenPlayer,
                modifier = cardModifier,
            )
        }
    }
}

@Composable
internal fun MiniPlayerCardContent(
    state: PlaybackState,
    displayItem: PlayableMedia,
    playbackCoordinator: PlaybackCoordinator,
    isFloatingCard: Boolean = true,
    showBorder: Boolean = true,
    onOpenPlayer: () -> Unit = {},
    backgroundColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
) {
    val progress = if (state.durationMs > 0) {
        (state.currentPositionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val shape: Shape = if (isFloatingCard) RoundedCornerShape(MiniPlayerMorphCornerRadiusDp) else RoundedCornerShape(0.dp)
    val useCustomSurface = backgroundColor == Color.Unspecified
    val borderStroke = if (!useCustomSurface && isFloatingCard && showBorder) {
        BorderStroke(MpxHairline, MpxTheme.colors.borderSubtle)
    } else {
        null
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (useCustomSurface) {
                    Modifier.mpxDockSurface(
                        shape = shape,
                        isDocked = !isFloatingCard,
                        showBorder = showBorder,
                    )
                } else {
                    Modifier.clip(shape)
                },
            )
            .mpxFocusHighlight(shape)
            .clickable { onOpenPlayer() },
        shape = shape,
        color = if (useCustomSurface) Color.Transparent else backgroundColor,
        border = borderStroke,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!isFloatingCard && showBorder) {
                HorizontalDivider(
                    color = MpxTheme.colors.borderSubtle,
                    thickness = MpxHairline,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val context = LocalContext.current
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MpxTheme.colors.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (displayItem.isVideo) {
                        AsyncVideoThumbnail(
                            mediaUri = displayItem.uri,
                            mediaId = displayItem.id,
                            title = displayItem.title,
                            modifier = Modifier.fillMaxSize(),
                            iconSize = 20.dp,
                        )
                    } else {
                        AsyncThumbnail(
                            cacheKey = ThumbnailLoader.audioTrackCacheKey(
                                context, displayItem.id, displayItem.uri,
                            ),
                            loadBitmap = {
                                ThumbnailLoader.loadAudioTrackThumbnail(
                                    context = context,
                                    trackId = displayItem.id,
                                    trackPath = displayItem.uri,
                                    width = 160,
                                    height = 160,
                                )
                            },
                            placeholderIcon = Icons.Filled.MusicNote,
                            modifier = Modifier.fillMaxSize(),
                            iconSize = 20.dp,
                            contentDescription = stringResource(R.string.mini_player_audio),
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayItem.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                        ),
                        color = MpxTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    val secondaryLine = displayItem.subtitle.ifBlank {
                        "${formatTimeMs(state.currentPositionMs)} / ${formatTimeMs(state.durationMs)}"
                    }
                    Text(
                        text = secondaryLine,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = MpxTheme.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(6.dp))

                IconButton(
                    onClick = { playbackCoordinator.togglePlayPause() },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MpxTheme.colors.primary.copy(alpha = 0.14f))
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) {
                            stringResource(R.string.mini_player_pause)
                        } else {
                            stringResource(R.string.mini_player_play)
                        },
                        tint = MpxTheme.colors.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Spacer(Modifier.width(2.dp))

                IconButton(
                    onClick = { playbackCoordinator.skipNext() },
                    enabled = state.hasNext,
                    modifier = Modifier
                        .size(38.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.mini_player_next),
                        tint = if (state.hasNext) {
                            MpxTheme.colors.textPrimary
                        } else {
                            MpxTheme.colors.textPrimary.copy(alpha = 0.3f)
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = { playbackCoordinator.stop() },
                    modifier = Modifier
                        .size(36.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.mini_player_close),
                        tint = MpxTheme.colors.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Subtle progress hairline along the bottom edge inside the clipped card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(MpxTheme.colors.borderSubtle.copy(alpha = 0.45f)),
            ) {
                if (progress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(2.dp)
                            .background(MpxTheme.colors.primary),
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueDialog(
    queue: List<PlayableMedia>,
    currentIndex: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MpxTheme.colors.black,
        tonalElevation = 0.dp,
        modifier = Modifier.border(MpxHairline, MpxTheme.colors.border, AlertDialogDefaults.shape),
        title = {
            Text(
                text = stringResource(R.string.mini_player_queue),
                color = MpxTheme.colors.textPrimary,
            )
        },
        text = {
            if (queue.isEmpty()) {
                Text(
                    text = stringResource(R.string.mini_player_queue_empty),
                    color = MpxTheme.colors.textMuted,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                ) {
                    itemsIndexed(queue) { index, entry ->
                        val isCurrent = index == currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .mpxFocusHighlight(MpxShapes.small)
                                .clickable { onSelect(index) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (isCurrent) Icons.Filled.PlayArrow
                                else if (entry.isVideo) Icons.Filled.Movie
                                else Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = if (isCurrent) MpxTheme.colors.primary
                                else MpxTheme.colors.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isCurrent) MpxTheme.colors.primary
                                    else MpxTheme.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (entry.subtitle.isNotBlank()) {
                                    Text(
                                        text = entry.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MpxTheme.colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (isCurrent) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.mini_player_queue_now_playing),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MpxTheme.colors.primary,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.mpxFocusHighlight(MpxShapes.medium),
            ) {
                Text(
                    text = stringResource(R.string.action_close),
                    color = MpxTheme.colors.primary,
                )
            }
        },
    )
}
