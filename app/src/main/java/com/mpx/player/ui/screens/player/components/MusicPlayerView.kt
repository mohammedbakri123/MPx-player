package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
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
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import com.mpx.player.util.LyricsProvider
import com.mpx.player.util.LyricsResult
import com.mpx.player.util.LyricsSource
import kotlinx.coroutines.launch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.SeekBarStyle
import com.mpx.player.domain.settings.SeekBarThickness
import com.mpx.player.domain.settings.SeekBarThumbStyle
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Dedicated Material 3 Expressive Music Player shown for audio playback.
 *
 * Features:
 * - Dynamic album-art ambient gradient backdrop extracted from the loaded cover bitmap
 * - Swipe-left/right on album art to skip tracks + swipe-down to collapse
 * - Responsive portrait and two-pane landscape/tablet layouts
 * - Basic marquee for long titles, quick Add to Playlist + Favourite heart, remaining-time toggle,
 *   audio format pill, WavySeekBar, morphing Play/Pause hero button, Shuffle/Repeat active dots,
 *   and an upgraded Up Next Queue sheet that auto-scrolls to the active track with thumbnails.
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
    seekBarStyle: SeekBarStyle = SeekBarStyle.WAVY,
    seekBarThumbStyle: SeekBarThumbStyle = SeekBarThumbStyle.PILL,
    seekBarThickness: SeekBarThickness = SeekBarThickness.MEDIUM,
    onMorphDragDelta: ((Float) -> Unit)? = null,
    onMorphDragEnd: ((velocityYPxPerSec: Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp && configuration.screenWidthDp >= 560
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val defaultPrimary = MpxTheme.colors.primary
    val isMonochrome = MpxTheme.colors.isMonochrome

    val durationMs = state.durationMs.coerceAtLeast(0L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(false) }

    // Load cover bitmap once per track so both the hero card and ambient color extractor share it.
    var coverBitmap by remember(item.id, item.uri) { mutableStateOf<Bitmap?>(null) }
    var extractedAccent by remember(item.id, item.uri) { mutableStateOf<Color?>(null) }

    LaunchedEffect(item.id, item.uri) {
        val loaded = withContext(Dispatchers.IO) {
            ThumbnailLoader.loadAudioTrackThumbnail(
                context = context,
                trackId = item.id,
                trackPath = item.uri,
                width = 640,
                height = 640,
            )
        }
        coverBitmap = loaded
        extractedAccent = loaded?.let { bmp ->
            withContext(Dispatchers.Default) { extractAmbientAccentColor(bmp) }
        }
    }

    val animatedAmbientColor by animateColorAsState(
        targetValue = if (isMonochrome) defaultPrimary else (extractedAccent ?: defaultPrimary),
        animationSpec = tween(durationMillis = 550),
        label = "musicAmbientColor",
    )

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

    val formatBadge = remember(item.uri, item.title) { extractAudioFormatBadge(item.uri, item.title) }
    var verticalDragOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedDismissOffsetY by animateFloatAsState(
        targetValue = verticalDragOffsetY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "musicDismissOffsetY",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .offset { IntOffset(0, animatedDismissOffsetY.roundToInt()) }
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        animatedAmbientColor.copy(alpha = 0.42f),
                        MpxTheme.colors.surfaceElevated,
                        MpxTheme.colors.black,
                    ),
                ),
            )
            .pointerInput(onMorphDragDelta, onMorphDragEnd) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockedVertical = false
                    val slop = viewConfiguration.touchSlop
                    val maxDrag = 240.dp.toPx()
                    val dismissThreshold = 110.dp.toPx()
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
                            if (abs(totalDx) > slop && abs(totalDx) >= totalDy) {
                                break
                            }
                            if (totalDy > slop && totalDy > abs(totalDx) * 1.3f) {
                                lockedVertical = true
                            }
                        }
                        if (lockedVertical) {
                            change.consume()
                            if (onMorphDragDelta != null) {
                                onMorphDragDelta(delta.y)
                            } else {
                                verticalDragOffsetY = totalDy.coerceIn(0f, maxDrag)
                            }
                        }
                    }
                    if (lockedVertical) {
                        if (onMorphDragEnd != null) {
                            onMorphDragEnd(velocityTracker.calculateVelocity().y)
                        } else if (verticalDragOffsetY > dismissThreshold) {
                            onClose()
                        }
                    }
                    verticalDragOffsetY = 0f
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding()
                .navigationBarsPadding()
                .padding(horizontal = if (isLandscape) 20.dp else 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. Top Bar: Collapse, Queue Context + Format Pill, More Sheet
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
                    if (state.queue.size > 1 || formatBadge != null) {
                        Spacer(Modifier.height(2.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (state.queue.size > 1) {
                                Text(
                                    text = "${state.currentIndex + 1} / ${state.queue.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MpxTheme.colors.textMuted,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            if (formatBadge != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(animatedAmbientColor.copy(alpha = 0.22f))
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        text = formatBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = MpxTheme.colors.textPrimary,
                                    )
                                }
                            }
                        }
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

            if (isLandscape) {
                // Two-pane landscape / tablet layout
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        MusicArtworkHeroCard(
                            item = item,
                            coverBitmap = coverBitmap,
                            artScale = artScale,
                            isRtl = isRtl,
                            hasNext = state.hasNext,
                            hasPrevious = state.hasPrevious,
                            onSkipNext = { viewModel.skipNext() },
                            onSkipPrevious = { viewModel.skipPrevious() },
                            modifier = Modifier
                                .widthIn(max = 280.dp)
                                .fillMaxHeight(0.88f)
                                .aspectRatio(1f),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        MusicTrackHeaderRow(
                            item = item,
                            isFavourite = isFavourite,
                            onToggleFavourite = onToggleFavourite,
                            onAddToPlaylist = { viewModel.showAddToPlaylist(item) },
                        )
                        Spacer(Modifier.height(10.dp))
                        MusicSeekSection(
                            sliderProgress = sliderProgress,
                            displayedPositionMs = displayedPositionMs,
                            durationMs = durationMs,
                            bufferedPositionMs = state.bufferedPositionMs,
                            isPlaying = state.isPlaying,
                            isScrubbing = isScrubbing,
                            seekBarStyle = seekBarStyle,
                            seekBarThumbStyle = seekBarThumbStyle,
                            seekBarThickness = seekBarThickness,
                            showRemainingTime = showRemainingTime,
                            onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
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
                        )
                        Spacer(Modifier.height(10.dp))
                        MusicTransportRow(
                            state = state,
                            playPauseCorner = playPauseCorner,
                            onToggleShuffle = { viewModel.setShuffleEnabled(!state.shuffleEnabled) },
                            onPrevious = { viewModel.skipPrevious() },
                            onTogglePlayPause = { viewModel.togglePlayPause() },
                            onNext = { viewModel.skipNext() },
                            onCycleRepeat = { viewModel.cycleRepeatMode() },
                        )
                        Spacer(Modifier.height(14.dp))
                        MusicBottomPillBar(
                            state = state,
                            showQueueSheet = showQueueSheet,
                            showLyricsSheet = showLyricsSheet,
                            onOpenQueue = { showQueueSheet = true },
                            onOpenLyrics = { showLyricsSheet = true },
                            onOpenEqualizer = {
                                if (!PipUtils.launchSystemEqualizer(context, 0)) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.equalizer_dialog_msg),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            onOpenSleepTimer = { onOpenSheet(PlaybackSheetPage.SleepTimer) },
                            onOpenSpeed = { onOpenSheet(PlaybackSheetPage.Speed) },
                        )
                    }
                }
            } else {
                // Spacious portrait layout
                Spacer(Modifier.weight(0.55f))

                MusicArtworkHeroCard(
                    item = item,
                    coverBitmap = coverBitmap,
                    artScale = artScale,
                    isRtl = isRtl,
                    hasNext = state.hasNext,
                    hasPrevious = state.hasPrevious,
                    onSkipNext = { viewModel.skipNext() },
                    onSkipPrevious = { viewModel.skipPrevious() },
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .fillMaxWidth(0.86f)
                        .aspectRatio(1f),
                )

                Spacer(Modifier.weight(0.65f))

                MusicTrackHeaderRow(
                    item = item,
                    isFavourite = isFavourite,
                    onToggleFavourite = onToggleFavourite,
                    onAddToPlaylist = { viewModel.showAddToPlaylist(item) },
                )

                Spacer(Modifier.height(14.dp))

                MusicSeekSection(
                    sliderProgress = sliderProgress,
                    displayedPositionMs = displayedPositionMs,
                    durationMs = durationMs,
                    bufferedPositionMs = state.bufferedPositionMs,
                    isPlaying = state.isPlaying,
                    isScrubbing = isScrubbing,
                    seekBarStyle = seekBarStyle,
                    seekBarThumbStyle = seekBarThumbStyle,
                    seekBarThickness = seekBarThickness,
                    showRemainingTime = showRemainingTime,
                    onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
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
                )

                Spacer(Modifier.height(16.dp))

                MusicTransportRow(
                    state = state,
                    playPauseCorner = playPauseCorner,
                    onToggleShuffle = { viewModel.setShuffleEnabled(!state.shuffleEnabled) },
                    onPrevious = { viewModel.skipPrevious() },
                    onTogglePlayPause = { viewModel.togglePlayPause() },
                    onNext = { viewModel.skipNext() },
                    onCycleRepeat = { viewModel.cycleRepeatMode() },
                )

                Spacer(Modifier.height(22.dp))

                MusicBottomPillBar(
                    state = state,
                    showQueueSheet = showQueueSheet,
                    showLyricsSheet = showLyricsSheet,
                    onOpenQueue = { showQueueSheet = true },
                    onOpenLyrics = { showLyricsSheet = true },
                    onOpenEqualizer = {
                        if (!PipUtils.launchSystemEqualizer(context, 0)) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.equalizer_dialog_msg),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onOpenSleepTimer = { onOpenSheet(PlaybackSheetPage.SleepTimer) },
                    onOpenSpeed = { onOpenSheet(PlaybackSheetPage.Speed) },
                )
            }
        }
    }

    if (showLyricsSheet) {
        val lyricsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val lyricsListState = rememberLazyListState()
        val lyricsScope = rememberCoroutineScope()
        val cacheKey = "${item.id}_${item.uri}"
        var lyricsResult by remember(cacheKey) { mutableStateOf(LyricsProvider.getCached(cacheKey)) }
        var isLoadingLyrics by remember(cacheKey) { mutableStateOf(lyricsResult == null) }
        var onlineTried by remember(cacheKey) { mutableStateOf(false) }

        LaunchedEffect(cacheKey) {
            if (lyricsResult == null) {
                isLoadingLyrics = true
                lyricsResult = withContext(Dispatchers.IO) {
                    LyricsProvider.loadLocalLyrics(item.filePath, cacheKey)
                }
                isLoadingLyrics = false
            }
        }

        val activeIdx = remember(lyricsResult, state.currentPositionMs) {
            val res = lyricsResult
            if (res != null && res.isSynced) {
                LyricsProvider.activeLineIndex(res.lines, state.currentPositionMs)
            } else -1
        }
        LaunchedEffect(activeIdx) {
            if (activeIdx >= 0) {
                lyricsListState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
            }
        }

        MpxBottomSheet(
            onDismiss = { showLyricsSheet = false },
            sheetState = lyricsSheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.music_lyrics_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MpxTheme.colors.textPrimary,
                    )
                    lyricsResult?.let { res ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MpxTheme.colors.primary.copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (res.source == LyricsSource.LOCAL_LRC) R.string.music_lyrics_source_local
                                    else R.string.music_lyrics_source_online,
                                ),
                                color = MpxTheme.colors.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                when {
                    isLoadingLyrics -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(260.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = MpxTheme.colors.primary, modifier = Modifier.size(32.dp))
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.music_lyrics_loading),
                                    color = MpxTheme.colors.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                    lyricsResult == null -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(260.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = stringResource(R.string.music_lyrics_empty),
                                    color = MpxTheme.colors.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                if (!onlineTried) {
                                    Spacer(Modifier.height(14.dp))
                                    Button(
                                        onClick = {
                                            onlineTried = true
                                            isLoadingLyrics = true
                                            lyricsScope.launch {
                                                lyricsResult = withContext(Dispatchers.IO) {
                                                    LyricsProvider.fetchOnlineLyrics(
                                                        trackTitle = item.title,
                                                        artistName = item.subtitle,
                                                        durationMs = durationMs,
                                                        cacheKey = cacheKey,
                                                    )
                                                }
                                                isLoadingLyrics = false
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MpxTheme.colors.primary,
                                            contentColor = MpxTheme.colors.onPrimary,
                                        ),
                                        shape = RoundedCornerShape(18.dp),
                                    ) {
                                        Text(text = stringResource(R.string.music_lyrics_online_button))
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        val lines = lyricsResult!!.lines
                        LazyColumn(
                            state = lyricsListState,
                            modifier = Modifier.fillMaxWidth().height(380.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(lines) { idx, line ->
                                val isActive = idx == activeIdx
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (isActive) MpxTheme.colors.primary.copy(alpha = 0.16f)
                                            else Color.Transparent,
                                        )
                                        .clickable(enabled = line.timeMs != null) {
                                            line.timeMs?.let { viewModel.seekTo(it) }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = line.text,
                                        color = if (isActive) MpxTheme.colors.textPrimary else MpxTheme.colors.textSecondary.copy(alpha = 0.72f),
                                        fontSize = if (isActive) 18.sp else 15.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                        lineHeight = if (isActive) 24.sp else 21.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQueueSheet) {
        val queueSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val queueListState = rememberLazyListState(
            initialFirstVisibleItemIndex = (state.currentIndex - 1).coerceAtLeast(0),
        )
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
                    text = "${stringResource(R.string.music_up_next_title)} (${state.queue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MpxTheme.colors.textPrimary,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                LazyColumn(
                    state = queueListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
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
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MpxTheme.colors.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                AsyncThumbnail(
                                    cacheKey = ThumbnailLoader.audioTrackCacheKey(context, qItem.id, qItem.uri),
                                    loadBitmap = {
                                        ThumbnailLoader.loadAudioTrackThumbnail(
                                            context = context,
                                            trackId = qItem.id,
                                            trackPath = qItem.uri,
                                            width = 160,
                                            height = 160,
                                        )
                                    },
                                    placeholderIcon = Icons.Filled.MusicNote,
                                    placeholderTint = if (isCurrent) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                                    iconSize = 20.dp,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (isCurrent) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.48f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.GraphicEq,
                                            contentDescription = null,
                                            tint = MpxTheme.colors.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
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
private fun MusicArtworkHeroCard(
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
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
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
                (fadeIn(tween(240)) + scaleIn(initialScale = 0.95f, animationSpec = tween(240))) togetherWith
                    (fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(180)))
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
private fun MusicTrackHeaderRow(
    item: PlayableMedia,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    val heartScale by animateFloatAsState(
        targetValue = if (isFavourite) 1.12f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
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
                tint = if (isFavourite) Color(0xFFE91E63) else MpxTheme.colors.textSecondary,
                modifier = Modifier
                    .size(25.dp)
                    .scale(heartScale),
            )
        }
    }
}

@Composable
private fun MusicSeekSection(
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
    seekBarStyle: SeekBarStyle = SeekBarStyle.WAVY,
    seekBarThumbStyle: SeekBarThumbStyle = SeekBarThumbStyle.PILL,
    seekBarThickness: SeekBarThickness = SeekBarThickness.MEDIUM,
) {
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
            activeColor = MpxTheme.colors.primary,
            inactiveColor = MpxTheme.colors.textPrimary.copy(alpha = 0.22f),
            bufferedFraction = if (durationMs > 0L) {
                (bufferedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f,
            barStyle = seekBarStyle,
            thumbStyle = seekBarThumbStyle,
            thickness = seekBarThickness,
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

@Composable
private fun MusicTransportRow(
    state: PlaybackState,
    playPauseCorner: androidx.compose.ui.unit.Dp,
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
                    (fadeIn(tween(140)) + scaleIn(initialScale = 0.8f, animationSpec = tween(140))) togetherWith
                        (fadeOut(tween(110)) + scaleOut(targetScale = 0.8f, animationSpec = tween(110)))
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
private fun MusicBottomPillBar(
    state: PlaybackState,
    showQueueSheet: Boolean,
    showLyricsSheet: Boolean,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenSpeed: () -> Unit,
) {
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
            contentDescription = stringResource(R.string.music_up_next_title),
            active = showQueueSheet,
            onClick = onOpenQueue,
        )
        MusicPillAction(
            icon = Icons.Filled.Lyrics,
            label = null,
            contentDescription = stringResource(R.string.music_lyrics_title),
            active = showLyricsSheet,
            onClick = onOpenLyrics,
        )
        MusicPillAction(
            icon = Icons.Filled.Equalizer,
            label = null,
            contentDescription = stringResource(R.string.music_cd_equalizer),
            active = false,
            onClick = onOpenEqualizer,
        )
        MusicPillAction(
            icon = Icons.Filled.Timer,
            label = state.sleepTimerRemainingSeconds?.let { formatTimeMs(it * 1000L) },
            contentDescription = stringResource(R.string.player_sleep_timer),
            active = state.sleepTimerRemainingSeconds != null,
            onClick = onOpenSleepTimer,
        )
        MusicPillAction(
            icon = Icons.Filled.Speed,
            label = formatMultiplier(state.speed),
            contentDescription = stringResource(R.string.playback_sheet_speed_title),
            active = abs(state.speed - 1.0f) > 0.01f,
            onClick = onOpenSpeed,
        )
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

/**
 * Lightweight pure-Kotlin dominant accent color sampler from an album art bitmap.
 * Prefers vibrant, mid-luminance pixels and returns null for near-grayscale covers.
 */
private fun extractAmbientAccentColor(bitmap: Bitmap): Color? {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null
    val stepX = (w / 24).coerceAtLeast(1)
    val stepY = (h / 24).coerceAtLeast(1)
    val hsv = FloatArray(3)
    var rSum = 0.0
    var gSum = 0.0
    var bSum = 0.0
    var weightSum = 0.0

    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val pixel = bitmap.getPixel(x, y)
            if (AndroidColor.alpha(pixel) >= 200) {
                AndroidColor.colorToHSV(pixel, hsv)
                val sat = hsv[1]
                val value = hsv[2]
                if (sat >= 0.22f && value in 0.18f..0.92f) {
                    val weight = (sat * sat).toDouble()
                    rSum += AndroidColor.red(pixel) * weight
                    gSum += AndroidColor.green(pixel) * weight
                    bSum += AndroidColor.blue(pixel) * weight
                    weightSum += weight
                }
            }
            x += stepX
        }
        y += stepY
    }
    if (weightSum < 1.0) return null
    val r = (rSum / weightSum).roundToInt().coerceIn(0, 255)
    val g = (gSum / weightSum).roundToInt().coerceIn(0, 255)
    val b = (bSum / weightSum).roundToInt().coerceIn(0, 255)
    return Color(r, g, b)
}

private fun extractAudioFormatBadge(uri: String, title: String): String? {
    val known = setOf("FLAC", "MP3", "OPUS", "M4A", "AAC", "WAV", "OGG", "ALAC", "WMA", "APE", "DSF")
    val ext = uri.substringBefore('?').substringAfterLast('.', "").uppercase()
        .ifBlank { title.substringAfterLast('.', "").uppercase() }
    return ext.takeIf { it in known }
}
