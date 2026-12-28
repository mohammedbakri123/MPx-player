package com.mpx.player.ui.components.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxMotionFast
import com.mpx.player.ui.theme.MpxMotionStandard
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.ui.theme.rememberReducedMotion
import com.mpx.player.util.ThumbnailLoader
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sign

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
 * Matches the active [BottomDockStyle] (60dp capsule above Floating dock, 52dp compact pill
 * above Compact dock, or full-width bar above Docked) with Previous, Play/Pause, Next, and Close controls.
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

    var lastItem by remember { mutableStateOf<PlayableMedia?>(item) }
    if (item != null) lastItem = item
    val isTv = LocalIsTv.current
    val reducedMotion = rememberReducedMotion()
    val dockSpec = resolveMiniPlayerDockSpec(
        dockStyle = MpxTheme.appearance.bottomDockStyle,
        isTv = isTv,
    )
    var dismissedBySwipe by remember { mutableStateOf(false) }

    val miniInsets = WindowInsets.navigationBars
        .union(WindowInsets.displayCutout)
        .only(
            if (isTv) WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
            else WindowInsetsSides.Horizontal,
        )

    AnimatedVisibility(
        visible = item != null,
        enter = if (reducedMotion) {
            EnterTransition.None
        } else {
            slideInVertically(
                animationSpec = tween(durationMillis = MpxMotionStandard, easing = MpxEasingStandard),
                initialOffsetY = { it / 2 },
            ) + fadeIn(
                animationSpec = tween(durationMillis = MpxMotionFast, easing = MpxEasingStandard),
            )
        },
        exit = if (reducedMotion || dismissedBySwipe) {
            ExitTransition.None
        } else {
            slideOutVertically(
                animationSpec = tween(durationMillis = MpxMotionFast, easing = MpxEasingStandard),
                targetOffsetY = { it / 2 },
            ) + fadeOut(
                animationSpec = tween(durationMillis = MpxMotionFast, easing = MpxEasingStandard),
            )
        },
        modifier = modifier,
    ) {
        val displayItem = item ?: lastItem ?: return@AnimatedVisibility

        DisposableEffect(Unit) {
            onDispose {
                dismissedBySwipe = false
            }
        }

        val coroutineScope = rememberCoroutineScope()
        val density = LocalDensity.current
        val offsetX = remember { Animatable(0f) }
        var isDismissing by remember { mutableStateOf(false) }
        var cardWidthPx by remember { mutableFloatStateOf(0f) }
        var settleJob by remember { mutableStateOf<Job?>(null) }

        LaunchedEffect(displayItem.id, displayItem.uri) {
            if (!isDismissing) {
                settleJob?.cancel()
                offsetX.snapTo(0f)
            }
        }

        val dismissThresholdPx = with(density) { 100.dp.toPx() }
        val dismissFlingVelocityPx = with(density) { 700.dp.toPx() }
        val clearancePx = with(density) { 32.dp.toPx() }

        fun settleHorizontalDismiss(velocityX: Float) {
            if (isDismissing) return
            val currentOffset = offsetX.value
            val towardEdge = currentOffset != 0f && sign(velocityX) == sign(currentOffset)
            val flungOut = (towardEdge && abs(velocityX) >= dismissFlingVelocityPx) ||
                (currentOffset == 0f && abs(velocityX) >= dismissFlingVelocityPx)
            val flungBack = currentOffset != 0f && !towardEdge && abs(velocityX) >= dismissFlingVelocityPx
            val shouldDismiss = flungOut || (abs(currentOffset) >= dismissThresholdPx && !flungBack)

            settleJob?.cancel()
            if (shouldDismiss) {
                isDismissing = true
                val direction = when {
                    currentOffset != 0f -> sign(currentOffset)
                    velocityX != 0f -> sign(velocityX)
                    else -> 1f
                }
                val travelWidth = if (cardWidthPx > 0f) cardWidthPx else with(density) { 400.dp.toPx() }
                val targetX = direction * (travelWidth + clearancePx)
                settleJob = coroutineScope.launch {
                    try {
                        if (!reducedMotion) {
                            offsetX.animateTo(
                                targetValue = targetX,
                                initialVelocity = velocityX,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 700f,
                                ),
                            )
                        }
                    } finally {
                        dismissedBySwipe = true
                        playbackCoordinator.stop()
                    }
                }
            } else {
                settleJob = coroutineScope.launch {
                    if (reducedMotion) {
                        offsetX.snapTo(0f)
                    } else {
                        offsetX.animateTo(
                            targetValue = 0f,
                            initialVelocity = velocityX,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 700f,
                            ),
                        )
                    }
                }
            }
        }

        val dragModifier = if (displayItem.isAudioPlayback && onVerticalDragDelta != null && onVerticalDragEnd != null) {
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

        val horizontalDragModifier = if (!isTv) {
            Modifier.pointerInput(displayItem.id, dismissThresholdPx, dismissFlingVelocityPx, reducedMotion) {
                val velocityTracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = {
                        if (!isDismissing) {
                            settleJob?.cancel()
                            velocityTracker.resetTracking()
                        }
                    },
                    onDragEnd = { settleHorizontalDismiss(velocityTracker.calculateVelocity().x) },
                    onDragCancel = { settleHorizontalDismiss(0f) },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        if (!isDismissing) {
                            val nextOffset = offsetX.value + dragAmount
                            coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                offsetX.snapTo(nextOffset)
                            }
                            velocityTracker.addPosition(change.uptimeMillis, Offset(nextOffset, 0f))
                        }
                    },
                )
            }
        } else {
            Modifier
        }

        val outerModifier = if (dockSpec.isFloating) {
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(miniInsets)
                .padding(
                    start = dockSpec.horizontalMargin,
                    end = dockSpec.horizontalMargin,
                    top = dockSpec.topPadding,
                )
        } else {
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(miniInsets)
        }

        Box(modifier = outerModifier) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        cardWidthPx = coords.size.width.toFloat()
                        if (!isDismissing && abs(offsetX.value) < 0.5f) {
                            onBoundsChanged?.invoke(coords.boundsInRoot())
                        }
                    }
                    .then(dragModifier)
                    .then(horizontalDragModifier),
            ) {
                val cardModifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = offsetX.value
                        alpha = if (hideForMorph) 0f else 1f
                    }

                MiniPlayerCardContent(
                    state = state,
                    displayItem = displayItem,
                    playbackCoordinator = playbackCoordinator,
                    dockSpec = dockSpec,
                    onOpenPlayer = { if (!isDismissing) onOpenPlayer() },
                    modifier = cardModifier,
                )
            }
        }
    }
}

@Composable
internal fun MiniPlayerCardContent(
    state: PlaybackState,
    displayItem: PlayableMedia,
    playbackCoordinator: PlaybackCoordinator,
    dockSpec: MiniPlayerDockSpec = resolveMiniPlayerDockSpec(BottomDockStyle.FLOATING),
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

    val isFloatingCard = dockSpec.isFloating
    val isCompactPill = dockSpec.dockStyle == BottomDockStyle.COMPACT && isFloatingCard
    val shape: Shape = dockSpec.shape
    val useCustomSurface = backgroundColor == Color.Unspecified
    val borderStroke = if (!useCustomSurface && isFloatingCard && showBorder) {
        BorderStroke(MpxHairline, MpxTheme.colors.borderSubtle)
    } else {
        null
    }

    val progressColor = MpxTheme.colors.primary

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

            val rowHeightModifier = dockSpec.height?.let { Modifier.height(it) } ?: Modifier
            val rowPaddingModifier = when {
                isCompactPill -> Modifier.padding(start = 8.dp, end = 4.dp)
                isFloatingCard -> Modifier.padding(start = 10.dp, end = 6.dp)
                else -> Modifier.padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
            }
            val coverSize = if (isCompactPill) 36.dp else 42.dp
            val coverShape = if (isFloatingCard) CircleShape else RoundedCornerShape(10.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(rowHeightModifier)
                    .drawBehind {
                        if (progress > 0f) {
                            val playedWidth = (size.width * progress).coerceIn(0f, size.width)
                            drawRect(
                                color = progressColor.copy(alpha = 0.16f),
                                size = Size(width = playedWidth, height = size.height),
                            )
                            val edgeWidth = 2.dp.toPx().coerceAtMost(playedWidth)
                            drawRect(
                                color = progressColor.copy(alpha = 0.85f),
                                topLeft = Offset(x = playedWidth - edgeWidth, y = 0f),
                                size = Size(width = edgeWidth, height = size.height),
                            )
                        }
                    }
                    .then(rowPaddingModifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val context = LocalContext.current
                Box(
                    modifier = Modifier
                        .size(coverSize)
                        .clip(coverShape)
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
                                context, displayItem.id, displayItem.uri, 160, 160,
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

                Spacer(Modifier.width(if (isCompactPill) 10.dp else 12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayItem.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = if (isCompactPill) 13.sp else 14.sp,
                        ),
                        color = MpxTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(if (isCompactPill) 1.dp else 2.dp))
                    val secondaryLine = displayItem.subtitle.ifBlank {
                        "${formatTimeMs(state.currentPositionMs)} / ${formatTimeMs(state.durationMs)}"
                    }
                    Text(
                        text = secondaryLine,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = if (isCompactPill) 11.sp else 11.5.sp),
                        color = MpxTheme.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(if (isCompactPill) 4.dp else 6.dp))

                IconButton(
                    onClick = { playbackCoordinator.skipPrevious() },
                    enabled = state.hasPrevious,
                    modifier = Modifier
                        .size(if (isCompactPill) 34.dp else 38.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.mini_player_prev),
                        tint = if (state.hasPrevious) {
                            MpxTheme.colors.textPrimary
                        } else {
                            MpxTheme.colors.textPrimary.copy(alpha = 0.3f)
                        },
                        modifier = Modifier.size(if (isCompactPill) 18.dp else 20.dp),
                    )
                }

                Spacer(Modifier.width(2.dp))

                IconButton(
                    onClick = { playbackCoordinator.togglePlayPause() },
                    modifier = Modifier
                        .size(if (isCompactPill) 36.dp else 40.dp)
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
                        modifier = Modifier.size(if (isCompactPill) 20.dp else 22.dp),
                    )
                }

                Spacer(Modifier.width(2.dp))

                IconButton(
                    onClick = { playbackCoordinator.skipNext() },
                    enabled = state.hasNext,
                    modifier = Modifier
                        .size(if (isCompactPill) 34.dp else 38.dp)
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
                        modifier = Modifier.size(if (isCompactPill) 18.dp else 20.dp),
                    )
                }

                IconButton(
                    onClick = { playbackCoordinator.stop() },
                    modifier = Modifier
                        .size(if (isCompactPill) 32.dp else 36.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.music_mini_dismiss_cd),
                        tint = MpxTheme.colors.textMuted,
                        modifier = Modifier.size(if (isCompactPill) 16.dp else 18.dp),
                    )
                }
            }
        }
    }
}
