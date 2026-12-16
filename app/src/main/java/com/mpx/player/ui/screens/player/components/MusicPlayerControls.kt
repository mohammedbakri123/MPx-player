package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.SeekBarStyle
import com.mpx.player.domain.settings.SeekBarThickness
import com.mpx.player.domain.settings.SeekBarThumbStyle
import com.mpx.player.playback.ChapterInfo
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.RepeatMode
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.screens.player.components.playbacksheet.formatMultiplier
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionFast
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlin.math.abs
import kotlin.math.roundToInt

private val FavouriteHeartColor = Color(0xFFE91E63)

@Composable
internal fun MusicArtworkHeroCard(
    item: PlayableMedia,
    coverBitmap: Bitmap?,
    artScale: Float,
    isRtl: Boolean,
    hasNext: Boolean,
    hasPrevious: Boolean,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 700f,
            )
        },
        label = "artDragOffset",
    )

    Box(
        modifier = modifier
            .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
            .scale(artScale)
            .shadow(22.dp, RoundedCornerShape(28.dp), clip = false)
            .clip(RoundedCornerShape(28.dp))
            .background(MpxTheme.colors.surfaceVariant)
            .border(
                1.dp,
                Color.White.copy(alpha = 0.12f),
                RoundedCornerShape(28.dp),
            )
            .pointerInput(item.id, item.uri, hasNext, hasPrevious, isRtl) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-160f, 160f)
                    },
                    onDragEnd = {
                        val threshold = 72.dp.toPx()
                        val effectiveDrag = if (isRtl) -dragOffsetX else dragOffsetX
                        when {
                            effectiveDrag < -threshold && hasNext -> onSkipNext()
                            effectiveDrag > threshold && hasPrevious -> onSkipPrevious()
                        }
                        dragOffsetX = 0f
                    },
                    onDragCancel = { dragOffsetX = 0f },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = item.id to coverBitmap,
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 0.95f, animationSpec = tween(240))) togetherWith
                        (fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(180)))
                }
            },
            label = "musicArtworkCrossfade",
        ) { (_, bitmap) ->
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = item.title,
                        tint = MpxTheme.colors.primary,
                        modifier = Modifier.size(84.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun MusicTrackHeaderRow(
    item: PlayableMedia,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    val heartScale by animateFloatAsState(
        targetValue = if (isFavourite) 1.12f else 1.0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 700f,
            )
        },
        label = "musicHeartScale",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                ),
                color = MpxTheme.colors.textPrimary,
                maxLines = 1,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
            )
            if (item.subtitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MpxTheme.colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        IconButton(
            onClick = onAddToPlaylist,
            modifier = Modifier
                .size(44.dp)
                .mpxFocusHighlight(CircleShape),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = stringResource(R.string.music_new_playlist_title),
                tint = MpxTheme.colors.textSecondary,
                modifier = Modifier.size(24.dp),
            )
        }
        IconButton(
            onClick = onToggleFavourite,
            modifier = Modifier
                .size(44.dp)
                .mpxFocusHighlight(CircleShape),
        ) {
            Icon(
                imageVector = if (isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = stringResource(
                    if (isFavourite) R.string.player_cd_favourite_remove else R.string.player_cd_favourite_add,
                ),
                tint = if (isFavourite) FavouriteHeartColor else MpxTheme.colors.textSecondary,
                modifier = Modifier
                    .size(25.dp)
                    .scale(heartScale),
            )
        }
    }
}

@Composable
internal fun MusicSeekSection(
    sliderProgress: Float,
    displayedPositionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long,
    isPlaying: Boolean,
    isScrubbing: Boolean,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    seekBarStyle: SeekBarStyle = SeekBarStyle.THICK,
    seekBarThumbStyle: SeekBarThumbStyle = SeekBarThumbStyle.PILL,
    seekBarThickness: SeekBarThickness = SeekBarThickness.MEDIUM,
    chapters: List<ChapterInfo> = emptyList(),
    abLoopAMs: Long? = null,
    abLoopBMs: Long? = null,
    formatBadge: String? = null,
    accentColor: Color = MpxTheme.colors.primary,
    showWaveRibbon: Boolean = true,
    waveRibbonSecondaryColor: Color = accentColor.copy(alpha = 0.72f),
    waveRibbonTertiaryColor: Color = accentColor.copy(alpha = 0.48f),
    isLive: Boolean = false,
    onOpenMediaInfo: () -> Unit = {},
) {
    val chapterFractions = remember(chapters, durationMs) {
        if (chapters.isNotEmpty() && durationMs > 0L) {
            chapters.map { (it.timeMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) }
        } else {
            emptyList()
        }
    }
    val abLoopStartFraction = if (abLoopAMs != null && durationMs > 0L) {
        (abLoopAMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }
    val abLoopEndFraction = if (abLoopBMs != null && durationMs > 0L) {
        (abLoopBMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp),
    ) {
        WavySeekBar(
            value = sliderProgress,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            isPlaying = isPlaying,
            isScrubbing = isScrubbing,
            activeColor = accentColor,
            inactiveColor = accentColor.copy(alpha = SEEKBAR_UNPLAYED_ALPHA),
            bufferedFraction = if (durationMs > 0L) {
                (bufferedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            },
            bufferedColor = accentColor.copy(alpha = SEEKBAR_BUFFERED_ALPHA),
            chapterFractions = chapterFractions,
            barStyle = seekBarStyle,
            thumbStyle = seekBarThumbStyle,
            thickness = seekBarThickness,
            abLoopStartFraction = abLoopStartFraction,
            abLoopEndFraction = abLoopEndFraction,
            durationMs = durationMs,
            touchHeight = if (showWaveRibbon) 64.dp else 52.dp,
            showWaveRibbon = showWaveRibbon,
            waveRibbonSecondaryColor = waveRibbonSecondaryColor,
            waveRibbonTertiaryColor = waveRibbonTertiaryColor,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatTimeMs(displayedPositionMs),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = MpxTheme.colors.textSecondary,
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (!formatBadge.isNullOrBlank()) {
                    AudioFormatBadgePill(
                        label = formatBadge,
                        onClick = onOpenMediaInfo,
                    )
                }
            }
            if (isLive) {
                SeekBarLiveBadge()
            } else {
                val rightLabel = if (showRemainingTime && durationMs > 0L) {
                    "-${formatTimeMs((durationMs - displayedPositionMs).coerceAtLeast(0L))}"
                } else {
                    formatTimeMs(durationMs)
                }
                Text(
                    text = rightLabel,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MpxTheme.colors.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleRemainingTime)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
internal fun MusicTransportRow(
    state: PlaybackState,
    playPauseCorner: Dp,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier
                    .size(48.dp)
                    .mpxFocusHighlight(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Filled.Shuffle,
                    contentDescription = stringResource(R.string.player_cd_shuffle),
                    tint = if (state.shuffleEnabled) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(if (state.shuffleEnabled) MpxTheme.colors.primary else Color.Transparent),
            )
        }

        IconButton(
            onClick = onPrevious,
            enabled = state.hasPrevious,
            modifier = Modifier
                .size(52.dp)
                .mpxFocusHighlight(CircleShape),
        ) {
            Icon(
                imageVector = Icons.Filled.SkipPrevious,
                contentDescription = stringResource(R.string.player_cd_previous),
                tint = if (state.hasPrevious) MpxTheme.colors.textPrimary else MpxTheme.colors.textPrimary.copy(alpha = 0.3f),
                modifier = Modifier.size(34.dp),
            )
        }

        val reducedMotion = rememberReducedMotion()
        val playShape = RoundedCornerShape(playPauseCorner)
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(playShape)
                .background(MpxTheme.colors.primary)
                .mpxFocusHighlight(playShape)
                .clickable(onClick = onTogglePlayPause),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = state.isPlaying,
                transitionSpec = {
                    if (reducedMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (fadeIn(tween(140, easing = MpxEasingStandard)) +
                            scaleIn(initialScale = 0.8f, animationSpec = tween(MpxMotionFast, easing = MpxEasingStandard))) togetherWith
                            (fadeOut(tween(110, easing = MpxEasingStandard)) +
                                scaleOut(targetScale = 0.8f, animationSpec = tween(110, easing = MpxEasingStandard)))
                    }
                },
                label = "musicPlayPauseIcon",
            ) { playing ->
                Icon(
                    imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (playing) R.string.player_cd_pause else R.string.player_cd_play,
                    ),
                    tint = MpxTheme.colors.onPrimary,
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        IconButton(
            onClick = onNext,
            enabled = state.hasNext,
            modifier = Modifier
                .size(52.dp)
                .mpxFocusHighlight(CircleShape),
        ) {
            Icon(
                imageVector = Icons.Filled.SkipNext,
                contentDescription = stringResource(R.string.player_cd_next),
                tint = if (state.hasNext) MpxTheme.colors.textPrimary else MpxTheme.colors.textPrimary.copy(alpha = 0.3f),
                modifier = Modifier.size(34.dp),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(
                onClick = onCycleRepeat,
                modifier = Modifier
                    .size(48.dp)
                    .mpxFocusHighlight(CircleShape),
            ) {
                Icon(
                    imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    contentDescription = stringResource(R.string.playback_sheet_repeat),
                    tint = if (state.repeatMode != RepeatMode.OFF) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(if (state.repeatMode != RepeatMode.OFF) MpxTheme.colors.primary else Color.Transparent),
            )
        }
    }
}

@Composable
internal fun MusicBottomPillBar(
    state: PlaybackState,
    showQueueSheet: Boolean,
    showLyricsSheet: Boolean,
    eqActive: Boolean = false,
    visualizerActive: Boolean = false,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenAudioOutput: () -> Unit = {},
    onVisualizerClick: () -> Unit = {},
) {
    val pillShape = RoundedCornerShape(24.dp)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp)
            .playerPillSurface(hideBackground = false, shape = pillShape),
    ) {
        val compact = maxWidth < 380.dp
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .widthIn(min = maxWidth)
                .padding(horizontal = if (compact) 4.dp else 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MusicPillAction(
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                label = "${state.queue.size}",
                contentDescription = stringResource(R.string.music_up_next_title),
                active = showQueueSheet,
                compact = compact,
                onClick = onOpenQueue,
            )
            MusicPillAction(
                icon = Icons.Filled.Lyrics,
                label = null,
                contentDescription = stringResource(R.string.music_lyrics_title),
                active = showLyricsSheet,
                compact = compact,
                onClick = onOpenLyrics,
            )
            MusicPillAction(
                icon = Icons.Filled.Equalizer,
                label = null,
                contentDescription = stringResource(R.string.music_cd_equalizer),
                active = eqActive,
                compact = compact,
                onClick = onOpenEqualizer,
            )
            MusicPillAction(
                icon = Icons.Filled.Headphones,
                label = null,
                contentDescription = stringResource(R.string.music_audio_output_title),
                active = false,
                compact = compact,
                onClick = onOpenAudioOutput,
            )
            MusicPillAction(
                icon = Icons.Filled.GraphicEq,
                label = null,
                contentDescription = stringResource(R.string.music_visualizer_label),
                active = visualizerActive,
                compact = compact,
                onClick = onVisualizerClick,
            )
            MusicPillAction(
                icon = Icons.Filled.Timer,
                label = state.sleepTimerRemainingSeconds?.let { formatTimeMs(it * 1000L) },
                contentDescription = stringResource(R.string.player_sleep_timer),
                active = state.sleepTimerRemainingSeconds != null,
                compact = compact,
                onClick = onOpenSleepTimer,
            )
            MusicPillAction(
                icon = Icons.Filled.Speed,
                label = if (abs(state.speed - 1.0f) > 0.01f) formatMultiplier(state.speed) else null,
                contentDescription = stringResource(R.string.playback_sheet_speed_title),
                active = abs(state.speed - 1.0f) > 0.01f,
                compact = compact,
                onClick = onOpenSpeed,
            )
        }
    }
}

@Composable
private fun MusicPillAction(
    icon: ImageVector,
    label: String?,
    contentDescription: String,
    active: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (active) MpxTheme.colors.primary.copy(alpha = 0.20f)
                else Color.Transparent,
            )
            .mpxFocusHighlight(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
            modifier = Modifier.size(20.dp),
        )
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                color = if (active) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}
