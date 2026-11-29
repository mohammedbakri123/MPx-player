package com.mpx.player.ui.screens.player.components

import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.RepeatMode
import com.mpx.player.ui.components.AsyncThumbnail
import com.mpx.player.ui.components.MpxBottomSheet
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.screens.player.components.playbacksheet.formatMultiplier
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.util.PipUtils
import com.mpx.player.util.ThumbnailLoader
import kotlin.math.abs

/**
 * Dedicated Material 3 Expressive Music Player shown for audio playback.
 *
 * Replaces the video SurfaceView / auto-hiding video chrome with a persistent,
 * music-first experience: ambient gradient backdrop, hero album art with spring
 * play/pause scale physics, WavySeekBar, Shuffle/Prev/Morphing Play-Pause/Next/Repeat,
 * and an Expressive bottom pill bar for Queue, Equalizer, Sleep Timer, and Speed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicPlayerView(
    state: PlaybackState,
    item: PlayableMedia,
    viewModel: PlayerViewModel,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onOpenSheet: (PlaybackSheetPage) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val durationMs = state.durationMs.coerceAtLeast(0L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var showQueueSheet by remember { mutableStateOf(false) }

    val displayedPositionMs = if (isScrubbing && durationMs > 0L) {
        (scrubFraction * durationMs).toLong()
    } else {
        state.currentPositionMs
    }
    val sliderProgress = if (isScrubbing) {
        scrubFraction
    } else if (durationMs > 0L) {
        (state.currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.92f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "musicArtScale",
    )

    val playPauseCorner by animateDpAsState(
        targetValue = if (state.isPlaying) 20.dp else 34.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "musicPlayPauseCorner",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MpxTheme.colors.primary.copy(alpha = 0.28f),
                        MpxTheme.colors.surfaceElevated,
                        MpxTheme.colors.black,
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. Top Bar: Collapse, Queue Context, More Sheet
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.player_cd_back),
                        tint = MpxTheme.colors.textPrimary,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.nav_music).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MpxTheme.colors.textSecondary,
                        letterSpacing = 1.sp,
                    )
                    if (state.queue.size > 1) {
                        Text(
                            text = "${state.currentIndex + 1} / ${state.queue.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MpxTheme.colors.textMuted,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }

                IconButton(
                    onClick = { onOpenSheet(PlaybackSheetPage.Main) },
                    modifier = Modifier
                        .size(48.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.player_cd_more),
                        tint = MpxTheme.colors.textPrimary,
                    )
                }
            }

            Spacer(Modifier.weight(0.6f))

            // 2. Hero Album Artwork Card with spring scale
            Box(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth(0.86f)
                    .aspectRatio(1f)
                    .scale(artScale)
                    .shadow(20.dp, RoundedCornerShape(28.dp), clip = false)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MpxTheme.colors.surfaceVariant)
                    .border(
                        1.dp,
                        Color.White.copy(alpha = 0.10f),
                        RoundedCornerShape(28.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AsyncThumbnail(
                    cacheKey = ThumbnailLoader.audioTrackCacheKey(context, item.id, item.uri),
                    loadBitmap = {
                        ThumbnailLoader.loadAudioTrackThumbnail(
                            context = context,
                            trackId = item.id,
                            trackPath = item.uri,
                            width = 640,
                            height = 640,
                        )
                    },
                    placeholderIcon = Icons.Filled.MusicNote,
                    placeholderTint = MpxTheme.colors.primary,
                    iconSize = 84.dp,
                    modifier = Modifier.fillMaxSize(),
                    contentDescription = item.title,
                )
            }

            Spacer(Modifier.weight(0.7f))

            // 3. Track Title, Artist/Album, and Favourite Heart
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
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MpxTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onToggleFavourite,
                    modifier = Modifier
                        .size(48.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = if (isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(
                            if (isFavourite) R.string.player_cd_favourite_remove else R.string.player_cd_favourite_add,
                        ),
                        tint = if (isFavourite) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // 4. Material 3 Expressive WavySeekBar + Timestamps
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp),
            ) {
                WavySeekBar(
                    value = sliderProgress,
                    onValueChange = { fraction ->
                        isScrubbing = true
                        scrubFraction = fraction
                    },
                    onValueChangeFinished = {
                        if (durationMs > 0L) {
                            viewModel.seekTo((scrubFraction * durationMs).toLong())
                        }
                        isScrubbing = false
                    },
                    isPlaying = state.isPlaying,
                    isScrubbing = isScrubbing,
                    activeColor = MpxTheme.colors.primary,
                    inactiveColor = MpxTheme.colors.textPrimary.copy(alpha = 0.22f),
                    bufferedFraction = if (durationMs > 0L) {
                        (state.bufferedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatTimeMs(displayedPositionMs),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MpxTheme.colors.textSecondary,
                    )
                    Text(
                        text = formatTimeMs(durationMs),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MpxTheme.colors.textSecondary,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // 5. Music Transport Row: Shuffle, Prev, Morphing Play/Pause, Next, Repeat
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { viewModel.setShuffleEnabled(!state.shuffleEnabled) },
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

                IconButton(
                    onClick = { viewModel.skipPrevious() },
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

                val playShape = RoundedCornerShape(playPauseCorner)
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(playShape)
                        .background(MpxTheme.colors.primary)
                        .mpxFocusHighlight(playShape)
                        .clickable { viewModel.togglePlayPause() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(
                            if (state.isPlaying) R.string.player_cd_pause else R.string.player_cd_play,
                        ),
                        tint = Color.White,
                        modifier = Modifier.size(36.dp),
                    )
                }

                IconButton(
                    onClick = { viewModel.skipNext() },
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

                IconButton(
                    onClick = { viewModel.cycleRepeatMode() },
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
            }

            Spacer(Modifier.height(24.dp))

            // 6. Bottom Expressive Pill Action Bar: Queue, Equalizer, Sleep Timer, Speed
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MpxTheme.colors.surfaceVariant.copy(alpha = 0.72f))
                    .border(MpxHairline, MpxTheme.colors.border.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MusicPillAction(
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    label = "${state.queue.size}",
                    contentDescription = stringResource(R.string.nav_music),
                    active = showQueueSheet,
                    onClick = { showQueueSheet = true },
                )
                MusicPillAction(
                    icon = Icons.Filled.Equalizer,
                    label = null,
                    contentDescription = stringResource(R.string.music_menu_equalizer),
                    active = false,
                    onClick = {
                        if (!PipUtils.launchSystemEqualizer(context, 0)) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.equalizer_dialog_msg),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
                MusicPillAction(
                    icon = Icons.Filled.Timer,
                    label = state.sleepTimerRemainingSeconds?.let { formatTimeMs(it * 1000L) },
                    contentDescription = stringResource(R.string.player_sleep_timer),
                    active = state.sleepTimerRemainingSeconds != null,
                    onClick = { onOpenSheet(PlaybackSheetPage.SleepTimer) },
                )
                MusicPillAction(
                    icon = Icons.Filled.Speed,
                    label = formatMultiplier(state.speed),
                    contentDescription = stringResource(R.string.playback_sheet_speed_title),
                    active = abs(state.speed - 1.0f) > 0.01f,
                    onClick = { onOpenSheet(PlaybackSheetPage.Speed) },
                )
            }
        }
    }

    if (showQueueSheet) {
        val queueSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        MpxBottomSheet(
            onDismiss = { showQueueSheet = false },
            sheetState = queueSheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    text = "${stringResource(R.string.nav_music)} (${state.queue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MpxTheme.colors.textPrimary,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                ) {
                    itemsIndexed(
                        items = state.queue,
                        key = { idx, qItem -> "${qItem.id}_$idx" },
                    ) { idx, qItem ->
                        val isCurrent = idx == state.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MpxShapes.medium)
                                .background(
                                    if (isCurrent) MpxTheme.colors.primary.copy(alpha = 0.16f)
                                    else Color.Transparent,
                                )
                                .clickable {
                                    viewModel.playLiveQueueItem(idx)
                                    showQueueSheet = false
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (isCurrent) Icons.Filled.GraphicEq else Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = if (isCurrent) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = qItem.title,
                                    color = if (isCurrent) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (qItem.subtitle.isNotBlank()) {
                                    Text(
                                        text = qItem.subtitle,
                                        color = MpxTheme.colors.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            color = MpxTheme.colors.border.copy(alpha = 0.4f),
                            thickness = MpxHairline,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicPillAction(
    icon: ImageVector,
    label: String?,
    contentDescription: String,
    active: Boolean,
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}
