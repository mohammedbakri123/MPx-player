package com.mpx.player.ui.components.player
import com.mpx.player.ui.theme.LocalIsTv
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import com.mpx.player.ui.theme.MpxTheme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.mpx.player.playback.PlaybackState
import kotlin.math.abs
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.ui.components.AsyncThumbnail
import com.mpx.player.ui.components.AsyncVideoThumbnail
import com.mpx.player.util.ThumbnailLoader
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.mpxFocusHighlight
import java.util.Locale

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
 * MX Player inspired persistent mini-player bar.
 * Directly wired to the real mpv engine via PlaybackCoordinator.
 * Displays the real playing media item, real live progress tick, real duration,
 * and responsive play/pause/prev/next controls.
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

    // Issue #291: the queue dialog used to outlive the mini-player —
    // it was rendered outside the AnimatedVisibility and showQueue was
    // never cleared when playback stopped, so stopping playback left
    // the dialog floating over the home screen with an empty queue.
    // Clear the flag when the item goes null (stop() sets currentItem
    // to null, PlaybackCoordinator.kt:888), and gate the render on the
    // item too so it vanishes in the same composition instead of one
    // frame later. A track change (non-null item to another non-null
    // item) does not dismiss the dialog.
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
                // Issue #203: this is a pick inside the live queue, not a
                // new queue — playLiveQueueItem keeps the shuffle state
                // (pre-shuffle order + flag) instead of destroying it.
                playbackCoordinator.playLiveQueueItem(index)
            },
        )
    }

    var lastItem by remember { mutableStateOf<PlayableMedia?>(item) }
    if (item != null) lastItem = item
    val isTv = LocalIsTv.current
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
            miniInsets = miniInsets,
            onOpenPlayer = onOpenPlayer,
            onShowQueue = { showQueue = true },
            modifier = cardModifier,
        )
    }
}

@Composable
internal fun MiniPlayerCardContent(
    state: PlaybackState,
    displayItem: PlayableMedia,
    playbackCoordinator: PlaybackCoordinator,
    miniInsets: WindowInsets = WindowInsets.navigationBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal),
    onOpenPlayer: () -> Unit = {},
    onShowQueue: () -> Unit = {},
    backgroundColor: Color = MpxTheme.colors.black,
    modifier: Modifier = Modifier,
) {
    val progress = if (state.durationMs > 0) {
        (state.currentPositionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .mpxFocusHighlight(MpxShapes.small)
            .clickable { onOpenPlayer() },
        color = backgroundColor,
        tonalElevation = 0.dp,
    ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Real live progress indicator bar
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = MpxTheme.colors.primary,
                    trackColor = MpxTheme.colors.border,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(miniInsets)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Current track artwork: real MediaStore/ID3 thumbnail via the
                    // same cache keys the list rows use, so artwork already loaded
                    // while browsing shows instantly. Falls back to the honest
                    // vector placeholder only when no artwork exists.
                    val context = LocalContext.current
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(MpxShapes.small)
                            .background(MpxTheme.colors.primary.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (displayItem.isVideo) {
                            AsyncVideoThumbnail(
                                mediaUri = displayItem.uri,
                                mediaId = displayItem.id,
                                title = displayItem.title,
                                modifier = Modifier.fillMaxSize(),
                                iconSize = 24.dp,
                            )
                        } else {
                            AsyncThumbnail(
                                // Issue #278: the key must match
                                // ThumbnailLoader.loadAudioTrackThumbnail's
                                // volume-scoped key, or the synchronous
                                // cache check misses.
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
                                iconSize = 24.dp,
                                contentDescription = stringResource(R.string.mini_player_audio),
                            )
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    // Real title and duration info
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayItem.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                            ),
                            color = MpxTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        val timeFormatted = "${formatTimeMs(state.currentPositionMs)} / ${formatTimeMs(state.durationMs)}"
                        Text(
                            text = if (displayItem.subtitle.isNotBlank()) "${displayItem.subtitle} • $timeFormatted" else timeFormatted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MpxTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    // Controls: Prev, Hero Play/Pause, Next, Close.
                    // Issue #290: Prev/Next are always emitted and
                    // disabled when there is no previous/next item —
                    // they used to vanish, which shifted the play
                    // button sideways at the first/last queue displayItem.
                    // Mirrors PlayerScreen's transport (enabled +
                    // 0.3f-alpha tint when disabled).
                    IconButton(
                        onClick = { playbackCoordinator.skipPrevious() },
                        enabled = state.hasPrevious,
                        modifier = Modifier
                            .size(36.dp)
                            .mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = stringResource(R.string.mini_player_prev),
                            tint = if (state.hasPrevious) MpxTheme.colors.textPrimary else MpxTheme.colors.textPrimary.copy(alpha = 0.3f),
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    IconButton(
                        onClick = { playbackCoordinator.togglePlayPause() },
                        modifier = Modifier
                            .size(40.dp)
                            .mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (state.isPlaying) stringResource(R.string.mini_player_pause) else stringResource(R.string.mini_player_play),
                            tint = MpxTheme.colors.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    IconButton(
                        onClick = { playbackCoordinator.skipNext() },
                        enabled = state.hasNext,
                        modifier = Modifier
                            .size(36.dp)
                            .mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = stringResource(R.string.mini_player_next),
                            tint = if (state.hasNext) MpxTheme.colors.textPrimary else MpxTheme.colors.textPrimary.copy(alpha = 0.3f),
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // Queue button (issue #73): opens the real current queue.
                    IconButton(
                        onClick = onShowQueue,
                        modifier = Modifier
                            .size(32.dp)
                            .mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = stringResource(R.string.mini_player_queue),
                            tint = MpxTheme.colors.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    IconButton(
                        onClick = { playbackCoordinator.stop() },
                        modifier = Modifier
                            .size(32.dp)
                            .mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.mini_player_close),
                            tint = MpxTheme.colors.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
}

/**
 * Real current-queue list for the mini-player queue button (issue #73).
 * Shows exactly PlaybackState.queue — never invented entries. Tapping an
 * entry plays that queue position via PlaybackCoordinator.playLiveQueueItem
 * (issue #203: a live-queue pick, so the shuffle state is preserved); the
 * current entry is highlighted and labelled. Screenshot-only evidence
 * per the V1 re-grounding report: the local mini-player has no layout
 * in the decoded MX tree, so this follows the screenshots, not the decode.
 */
@Composable
private fun QueueDialog(
    queue: List<PlayableMedia>,
    currentIndex: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.mini_player_queue)) },
        text = {
            if (queue.isEmpty()) {
                Text(text = stringResource(R.string.mini_player_queue_empty))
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
                                        color = MpxTheme.colors.textSecondary,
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
                Text(text = stringResource(R.string.action_close))
            }
        },
    )
}
