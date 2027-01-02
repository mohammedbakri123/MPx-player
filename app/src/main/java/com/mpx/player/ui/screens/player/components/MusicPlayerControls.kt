package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AutoAwesome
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.mpx.player.ui.theme.MpxMotionStandard
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.ui.theme.rememberReducedMotion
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
            tween(durationMillis = MpxMotionFast, easing = MpxEasingStandard)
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
                    (fadeIn(tween(MpxMotionStandard, easing = MpxEasingStandard)) +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(MpxMotionStandard, easing = MpxEasingStandard))) togetherWith
                        (fadeOut(tween(MpxMotionFast, easing = MpxEasingStandard)) +
                            scaleOut(targetScale = 0.97f, animationSpec = tween(MpxMotionFast, easing = MpxEasingStandard)))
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

/**
 * Full-width title, artist, and unified mpvRx-style metadata row:
 * "Track X/Y | 1.00x" on the left and inline A–B, Lyrics, Heart, PlaylistAdd icons on the right.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MusicTitleAndMetadataBlock(
    item: PlayableMedia,
    state: PlaybackState,
    isFavourite: Boolean,
    showLyricsSheet: Boolean,
    accentColor: Color,
    onOpenSpeed: () -> Unit,
    onCycleSpeed: () -> Unit,
    onResetSpeed: () -> Unit,
    onCycleAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit,
    onOpenLyrics: () -> Unit,
    onToggleFavourite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val heartScale by animateFloatAsState(
        targetValue = if (isFavourite) 1.12f else 1.0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MpxMotionFast, easing = MpxEasingStandard)
        },
        label = "musicHeartScale",
    )

    val artistText = item.subtitle?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.music_unknown_artist)
    val trackCount = state.queue.size.coerceAtLeast(1)
    val trackNumber = (state.currentIndex + 1).coerceIn(1, trackCount)
    val speedLabel = "${formatMultiplier(state.speed)}x"
    val isAbActive = state.abLoopAMs != null || state.abLoopBMs != null
    val abLabel = when {
        state.abLoopAMs != null && state.abLoopBMs != null -> "A-B"
        state.abLoopAMs != null -> "A-"
        else -> "A-B"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp),
    ) {
        Text(
            text = item.title,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                letterSpacing = (-0.3).sp,
            ),
            color = MpxTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .basicMarquee(
                    iterations = if (reducedMotion) 0 else Int.MAX_VALUE,
                    initialDelayMillis = 2500,
                ),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = artistText,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
            ),
            color = MpxTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))

        // Unified metadata + inline actions row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = stringResource(R.string.music_track_counter, trackNumber, trackCount),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                    ),
                    color = MpxTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "  |  ",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = MpxTheme.colors.textMuted,
                )
                Text(
                    text = speedLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (state.speed != 1f) FontWeight.SemiBold else FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                    ),
                    color = if (state.speed != 1f) accentColor else MpxTheme.colors.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .combinedClickable(
                            role = Role.Button,
                            onClickLabel = stringResource(R.string.playback_sheet_speed_title),
                            onClick = onOpenSpeed,
                            onDoubleClick = onCycleSpeed,
                            onLongClick = onResetSpeed,
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Inline A-B loop icon/chip
                val abShape = RoundedCornerShape(8.dp)
                Box(
                    modifier = Modifier
                        .clip(abShape)
                        .background(
                            if (isAbActive) accentColor.copy(alpha = 0.22f) else Color.Transparent,
                        )
                        .combinedClickable(
                            role = Role.Button,
                            onClickLabel = stringResource(R.string.music_ab_loop_cd),
                            onClick = onCycleAbLoop,
                            onLongClick = onClearAbLoop,
                        )
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = abLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = if (isAbActive) accentColor else MpxTheme.colors.textSecondary,
                        maxLines = 1,
                    )
                }

                // Inline Lyrics button
                IconButton(
                    onClick = onOpenLyrics,
                    modifier = Modifier
                        .size(34.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lyrics,
                        contentDescription = stringResource(R.string.music_lyrics_title),
                        tint = if (showLyricsSheet) accentColor else MpxTheme.colors.textSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }

                // Inline Heart / Favourite button
                IconButton(
                    onClick = onToggleFavourite,
                    modifier = Modifier
                        .size(34.dp)
                        .scale(heartScale)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = if (isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(if (isFavourite) R.string.player_cd_favourite_remove else R.string.player_cd_favourite_add),
                        tint = if (isFavourite) FavouriteHeartColor else MpxTheme.colors.textSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }

                // Inline Add-to-Playlist button
                IconButton(
                    onClick = onAddToPlaylist,
                    modifier = Modifier
                        .size(34.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = stringResource(R.string.music_menu_add_to_playlist),
                        tint = MpxTheme.colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun MusicSeekBarSection(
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
    seekBarStyle: SeekBarStyle,
    seekBarThumbStyle: SeekBarThumbStyle,
    seekBarThickness: SeekBarThickness,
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

/**
 * mpvRx-style 3-button transport row:
 * small round Previous, BIG wide pill Play/Pause, small round Next.
 */
@Composable
internal fun MusicTransportRow(
    state: PlaybackState,
    playPauseCorner: Dp,
    accentColor: Color,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Small round Previous button
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .mpxFocusHighlight(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.player_cd_previous),
                    onClick = onPrevious,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.SkipPrevious,
                contentDescription = stringResource(R.string.player_cd_previous),
                tint = MpxTheme.colors.textPrimary,
                modifier = Modifier.size(26.dp),
            )
        }

        // BIG wide pill Play/Pause button
        val playShape = RoundedCornerShape(playPauseCorner)
        Box(
            modifier = Modifier
                .width(104.dp)
                .height(60.dp)
                .shadow(14.dp, playShape, clip = false)
                .clip(playShape)
                .background(accentColor)
                .mpxFocusHighlight(playShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(
                        if (state.isPlaying) R.string.player_cd_pause else R.string.player_cd_play,
                    ),
                    onClick = onTogglePlayPause,
                ),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = state.isPlaying,
                transitionSpec = {
                    if (reducedMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (fadeIn(tween(MpxMotionFast, easing = MpxEasingStandard)) +
                            scaleIn(initialScale = 0.85f, animationSpec = tween(MpxMotionFast, easing = MpxEasingStandard))) togetherWith
                            (fadeOut(tween(MpxMotionFast, easing = MpxEasingStandard)) +
                                scaleOut(targetScale = 0.85f, animationSpec = tween(MpxMotionFast, easing = MpxEasingStandard)))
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
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        // Small round Next button
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .mpxFocusHighlight(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.player_cd_next),
                    onClick = onNext,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.SkipNext,
                contentDescription = stringResource(R.string.player_cd_next),
                tint = MpxTheme.colors.textPrimary,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

/**
 * mpvRx-style bottom utility row: 6 round icon buttons
 * (EQ, Shuffle, Repeat, Sparkles/Visualizer, Audio Output, Queue).
 */
@Composable
internal fun MusicBottomActionRow(
    state: PlaybackState,
    showQueueSheet: Boolean,
    eqActive: Boolean,
    visualizerActive: Boolean,
    accentColor: Color,
    onOpenEqualizer: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleVisualizer: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 440.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MusicRoundUtilityButton(
            icon = Icons.Filled.GraphicEq,
            contentDescription = stringResource(R.string.music_action_eq),
            active = eqActive,
            accentColor = accentColor,
            onClick = onOpenEqualizer,
        )
        MusicRoundUtilityButton(
            icon = Icons.Filled.Shuffle,
            contentDescription = stringResource(R.string.player_cd_shuffle),
            active = state.shuffleEnabled,
            accentColor = accentColor,
            onClick = onToggleShuffle,
        )
        MusicRoundUtilityButton(
            icon = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
            contentDescription = stringResource(when (state.repeatMode) { RepeatMode.ONE -> R.string.player_cd_repeat_one; RepeatMode.ALL -> R.string.player_cd_repeat_all; RepeatMode.OFF -> R.string.player_cd_repeat_off }),
            active = state.repeatMode != RepeatMode.OFF,
            accentColor = accentColor,
            onClick = onCycleRepeat,
        )
        MusicRoundUtilityButton(
            icon = Icons.Filled.AutoAwesome,
            contentDescription = stringResource(R.string.music_visualizer_toggle_cd),
            active = visualizerActive,
            accentColor = accentColor,
            onClick = onToggleVisualizer,
        )
        MusicRoundUtilityButton(
            icon = Icons.Filled.Headphones,
            contentDescription = stringResource(R.string.music_audio_output_title),
            active = false,
            accentColor = accentColor,
            onClick = onOpenAudioOutput,
        )
        MusicRoundUtilityButton(
            icon = Icons.AutoMirrored.Filled.QueueMusic,
            contentDescription = stringResource(R.string.mini_player_queue),
            active = showQueueSheet,
            accentColor = accentColor,
            onClick = onOpenQueue,
        )
    }
}

@Composable
private fun MusicRoundUtilityButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val bgColor = if (active) {
        accentColor.copy(alpha = 0.24f)
    } else {
        Color.White.copy(alpha = 0.08f)
    }
    val iconTint = if (active) accentColor else MpxTheme.colors.textSecondary
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(bgColor)
            .mpxFocusHighlight(CircleShape)
            .clickable(
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(21.dp),
        )
    }
}
