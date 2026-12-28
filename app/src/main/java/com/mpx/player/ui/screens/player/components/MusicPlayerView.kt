package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.MusicVisualizerSize
import com.mpx.player.domain.settings.MusicVisualizerStyle
import com.mpx.player.domain.settings.SeekBarStyle
import com.mpx.player.domain.settings.SeekBarThickness
import com.mpx.player.domain.settings.SeekBarThumbStyle
import com.mpx.player.domain.settings.parseSeekBarStyle
import com.mpx.player.domain.settings.parseSeekBarThickness
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.theme.LocalMpxHazeState
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionFast
import com.mpx.player.ui.theme.MpxMotionStandard
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.ui.theme.rememberReducedMotion
import com.mpx.player.util.LyricLine
import com.mpx.player.util.LyricsProvider
import com.mpx.player.util.ThumbnailLoader
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

// mpvRx-style warm brown-to-dark fallback palette when track has no embedded cover art
private val WarmFallbackTop = Color(0xFF5A3D28)
private val WarmFallbackBottom = Color(0xFF241811)
private val WarmFallbackSurface = Color(0xFF0F0D0C)
private val WarmBlobPrimary = Color(0xFFD6A884)
private val WarmBlobSecondary = Color(0xFF7D5338)

/**
 * Clean mpvRx-style Now Playing screen for audio playback:
 * - Minimal top bar: collapse chevron, centered "Now Playing", info icon (long-press for settings).
 * - Centerpiece: pure-Compose 3D wireframe Blob ball by default, mutually exclusive with the
 *   framed album artwork card via [AnimatedContent].
 * - Warm palette gradient backdrop tinted from artwork or a warm brown-to-dark fallback.
 * - Full-width title/artist, unified "Track X/Y | 1.00x" + inline actions row, iconless lyric line,
 *   MPx's Thick+WaveRibbon seekbar with centered format badge, 3-button transport, and 6 round
 *   bottom utility buttons.
 */
@Composable
fun MusicPlayerView(
    state: PlaybackState,
    item: PlayableMedia,
    viewModel: PlayerViewModel,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onOpenSheet: (PlaybackSheetPage) -> Unit,
    onClose: () -> Unit,
    currentSettings: AppSettings = AppSettings(),
    onMorphDragDelta: ((Float) -> Unit)? = null,
    onMorphDragEnd: ((velocityYPxPerSec: Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp && configuration.screenWidthDp >= 560
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reducedMotion = rememberReducedMotion()
    val defaultPrimary = MpxTheme.colors.primary

    val durationMs = state.durationMs.coerceAtLeast(0L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var showVisualizer by rememberSaveable { mutableStateOf(currentSettings.musicShowVisualizer) }
    LaunchedEffect(currentSettings.musicShowVisualizer) {
        showVisualizer = currentSettings.musicShowVisualizer
    }
    val visualizerStyle = remember(currentSettings.musicVisualizerStyle) {
        MusicVisualizerStyle.fromId(currentSettings.musicVisualizerStyle)
    }
    val visualizerSize = remember(currentSettings.musicVisualizerSize) {
        MusicVisualizerSize.fromId(currentSettings.musicVisualizerSize)
    }
    val musicSeekBarStyle = remember(currentSettings.musicSeekBarStyle) {
        parseSeekBarStyle(currentSettings.musicSeekBarStyle)
    }
    val musicSeekBarThickness = remember(currentSettings.musicSeekBarThickness) {
        parseSeekBarThickness(currentSettings.musicSeekBarThickness)
    }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showAudioOutputSheet by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(false) }

    val coverSource = item.filePath?.takeIf { it.isNotBlank() } ?: item.uri
    // The large cover is decoded at 1080px: the cache key carries that size,
    // so a 160px list thumbnail can never be served back as the hero cover.
    val coverCacheKey = remember(context, item.id, coverSource, item.isVideo) {
        if (item.isVideo) {
            ThumbnailLoader.videoCacheKey(context, item.id.toLongOrNull() ?: -1L, coverSource, 1080, 1080)
        } else {
            ThumbnailLoader.audioTrackCacheKey(context, item.id, item.uri, 1080, 1080)
        }
    }
    var coverBitmap by remember(coverCacheKey) {
        mutableStateOf(ThumbnailLoader.getCached(coverCacheKey))
    }
    var artworkColors by remember(coverCacheKey) {
        mutableStateOf<MusicArtworkColors?>(null)
    }

    LaunchedEffect(item.id, item.uri, item.filePath, item.isVideo) {
        val cached = coverBitmap
        val loaded = if (cached != null && cached.width >= 900) {
            cached
        } else {
            withContext(Dispatchers.IO) {
                if (item.isVideo) {
                    ThumbnailLoader.loadVideoThumbnail(
                        context = context,
                        videoId = item.id.toLongOrNull() ?: -1L,
                        filePath = coverSource,
                        width = 1080,
                        height = 1080,
                    )
                } else {
                    ThumbnailLoader.loadAudioTrackThumbnail(
                        context = context,
                        trackId = item.id,
                        trackPath = item.uri,
                        width = 1080,
                        height = 1080,
                    )
                }
            } ?: cached
        }
        coverBitmap = loaded
        artworkColors = loaded?.let { extractMusicArtworkColors(it) }
    }

    LaunchedEffect(
        currentSettings.musicEqEnabled,
        currentSettings.musicEqBands,
    ) {
        viewModel.applyPlaybackTweaks(currentSettings)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecycleResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(viewModel, showVisualizer, isLifecycleResumed) {
        viewModel.setAudioVisualizerEnabled(showVisualizer && isLifecycleResumed)
        onDispose { viewModel.setAudioVisualizerEnabled(false) }
    }

    val colorAnimSpec = if (reducedMotion) {
        snap<Color>()
    } else {
        tween(durationMillis = MpxMotionStandard, easing = MpxEasingStandard)
    }
    val targetTopBackdrop = artworkColors?.let { lerp(it.darkVibrant, WarmFallbackSurface, 0.30f) } ?: WarmFallbackTop
    val targetBottomBackdrop = artworkColors?.let { lerp(it.muted, WarmFallbackSurface, 0.65f) } ?: WarmFallbackBottom
    val targetAccent = artworkColors?.vibrant ?: defaultPrimary
    val targetBlobPrimary = artworkColors?.vibrant ?: WarmBlobPrimary
    val targetBlobSecondary = artworkColors?.muted ?: WarmBlobSecondary

    val animatedTopBackdrop by animateColorAsState(
        targetValue = targetTopBackdrop,
        animationSpec = colorAnimSpec,
        label = "musicWarmTopBackdrop",
    )
    val animatedBottomBackdrop by animateColorAsState(
        targetValue = targetBottomBackdrop,
        animationSpec = colorAnimSpec,
        label = "musicWarmBottomBackdrop",
    )
    val animatedAccentColor by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = colorAnimSpec,
        label = "musicAccentColor",
    )
    val animatedBlobPrimary by animateColorAsState(
        targetValue = targetBlobPrimary,
        animationSpec = colorAnimSpec,
        label = "musicBlobPrimary",
    )
    val animatedBlobSecondary by animateColorAsState(
        targetValue = targetBlobSecondary,
        animationSpec = colorAnimSpec,
        label = "musicBlobSecondary",
    )

    val lyricsCacheKey = item.filePath ?: item.uri
    var lyricsResult by remember(lyricsCacheKey) {
        mutableStateOf(LyricsProvider.getCached(lyricsCacheKey))
    }
    LaunchedEffect(lyricsCacheKey, showLyricsSheet) {
        val cached = LyricsProvider.getCached(lyricsCacheKey)
        if (cached != null) {
            lyricsResult = cached
        } else if (lyricsResult == null) {
            lyricsResult = withContext(Dispatchers.IO) {
                LyricsProvider.loadLocalLyrics(item.filePath, lyricsCacheKey)
            }
        }
    }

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

    val playPauseCorner by animateDpAsState(
        targetValue = if (state.isPlaying) 24.dp else 30.dp,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MpxMotionFast, easing = MpxEasingStandard)
        },
        label = "musicPlayPauseCorner",
    )
    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.94f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MpxMotionStandard, easing = MpxEasingStandard)
        },
        label = "musicArtworkScale",
    )

    val formatBadge = remember(item.uri, item.title) { extractAudioFormatBadge(item.uri, item.title) }
    var verticalDragOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedDismissOffsetY by animateFloatAsState(
        targetValue = verticalDragOffsetY,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MpxMotionFast, easing = MpxEasingStandard)
        },
        label = "musicDismissOffsetY",
    )

    val heroCenterpiece: @Composable (Modifier) -> Unit = { heroModifier ->
        AnimatedContent(
            targetState = showVisualizer,
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(MpxMotionStandard, easing = MpxEasingStandard)) togetherWith
                        fadeOut(tween(MpxMotionFast, easing = MpxEasingStandard))
                }
            },
            label = "musicHeroVisualizerSwitch",
            modifier = heroModifier,
        ) { visualizerOn ->
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (visualizerOn) {
                    MusicHeroVisualizer(
                        style = visualizerStyle,
                        isPlaying = state.isPlaying,
                        playbackSpeed = state.speed,
                        primaryColor = animatedBlobPrimary,
                        secondaryColor = animatedBlobSecondary,
                        onBlobClick = { showVisualizer = false },
                        visualizerSize = visualizerSize,
                        readAudioSpectrum = { viewModel.readAudioSpectrum() },
                        modifier = Modifier.size(if (isLandscape) 240.dp else 284.dp),
                    )
                } else {
                    MusicArtworkHeroCard(
                        item = item,
                        coverBitmap = coverBitmap,
                        artScale = artScale,
                        isRtl = isRtl,
                        hasNext = state.hasNext,
                        hasPrevious = state.hasPrevious,
                        onSkipNext = { viewModel.skipNext() },
                        onSkipPrevious = { viewModel.skipPrevious() },
                        modifier = Modifier.size(if (isLandscape) 220.dp else 268.dp),
                    )
                }
            }
        }
    }

    val controlsPanel: @Composable (Boolean) -> Unit = { compactSpacing ->
        MusicControlsColumn(
            state = state,
            item = item,
            isFavourite = isFavourite,
            onToggleFavourite = onToggleFavourite,
            onAddToPlaylist = { viewModel.showAddToPlaylist(item) },
            lyricLines = lyricsResult?.lines.orEmpty(),
            accentColor = animatedAccentColor,
            formatBadge = formatBadge,
            sliderProgress = sliderProgress,
            displayedPositionMs = displayedPositionMs,
            durationMs = durationMs,
            isScrubbing = isScrubbing,
            showRemainingTime = showRemainingTime,
            onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
            onScrubChange = { fraction ->
                isScrubbing = true
                scrubFraction = fraction
            },
            onScrubFinished = {
                if (durationMs > 0L) {
                    viewModel.seekTo((scrubFraction * durationMs).toLong())
                }
                isScrubbing = false
            },
            showLiveLyricStrip = currentSettings.musicLiveLyricStrip,
            showVolumeSlider = currentSettings.musicVolumeSlider,
            seekBarStyle = musicSeekBarStyle,
            showWaveRibbon = currentSettings.musicWavySeekBar,
            tertiaryAccentColor = artworkColors?.muted ?: animatedAccentColor.copy(alpha = 0.65f),
            seekBarThumbStyle = SeekBarThumbStyle.PILL,
            seekBarThickness = musicSeekBarThickness,
            playPauseCorner = playPauseCorner,
            showQueueSheet = showQueueSheet,
            showLyricsSheet = showLyricsSheet,
            eqActive = currentSettings.musicEqEnabled,
            visualizerActive = showVisualizer,
            onToggleShuffle = { viewModel.setShuffleEnabled(!state.shuffleEnabled) },
            onPrevious = { viewModel.skipPrevious() },
            onTogglePlayPause = { viewModel.togglePlayPause() },
            onNext = { viewModel.skipNext() },
            onCycleRepeat = { viewModel.cycleRepeatMode() },
            onOpenQueue = { showQueueSheet = true },
            onOpenLyrics = { showLyricsSheet = true },
            onOpenEqualizer = { onOpenSheet(PlaybackSheetPage.Equalizer) },
            onOpenSpeed = { onOpenSheet(PlaybackSheetPage.Speed) },
            onOpenAudioOutput = { showAudioOutputSheet = true },
            onToggleVisualizer = { showVisualizer = !showVisualizer },
            onCycleAbLoop = { viewModel.cycleAbLoop() },
            onClearAbLoop = { viewModel.clearAbLoop() },
            onOpenMediaInfo = { onOpenSheet(PlaybackSheetPage.MediaInfo) },
            compactSpacing = compactSpacing,
        )
    }

    val hazeState = LocalMpxHazeState.current
    val useMorphDrag = onMorphDragDelta != null && onMorphDragEnd != null

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (hazeState != null) Modifier.hazeSource(hazeState) else Modifier)
                .then(
                    if (useMorphDrag) Modifier else Modifier.offset { IntOffset(0, animatedDismissOffsetY.roundToInt()) },
                )
                .drawBehind { drawRect(WarmFallbackSurface) }
                .drawWithCache {
                    val radialGradient = Brush.radialGradient(
                        colors = listOf(
                            animatedTopBackdrop.copy(alpha = 0.92f),
                            animatedBottomBackdrop.copy(alpha = 0.65f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.30f),
                        radius = size.width * 1.25f,
                    )
                    val linearGradient = Brush.verticalGradient(
                        colors = listOf(
                            animatedTopBackdrop.copy(alpha = 0.55f),
                            animatedBottomBackdrop.copy(alpha = 0.35f),
                            WarmFallbackSurface,
                        ),
                        startY = 0f,
                        endY = size.height * 0.88f,
                    )
                    onDrawBehind {
                        drawRect(radialGradient)
                        drawRect(linearGradient)
                    }
                }
                .pointerInput(onClose, onMorphDragDelta, onMorphDragEnd) {
                    val dismissThreshold = 120.dp.toPx()
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var dragStarted = false
                        var totalDx = 0f
                        var totalDy = 0f
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                break
                            }
                            val delta = change.position - change.previousPosition
                            if (!dragStarted) {
                                totalDx += delta.x
                                totalDy += delta.y
                                if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx) * 1.3f && totalDy > 0f) {
                                    dragStarted = true
                                } else if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)) {
                                    break
                                }
                            }
                            if (dragStarted) {
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                if (useMorphDrag) {
                                    onMorphDragDelta?.invoke(delta.y)
                                } else {
                                    verticalDragOffsetY = (verticalDragOffsetY + delta.y).coerceIn(0f, 320f)
                                }
                            }
                        }
                        if (dragStarted) {
                            if (useMorphDrag) {
                                val velocityY = velocityTracker.calculateVelocity().y
                                onMorphDragEnd?.invoke(velocityY)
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
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                MusicTopActionBar(
                    onClose = onClose,
                    onOpenInfo = { onOpenSheet(PlaybackSheetPage.MediaInfo) },
                    onOpenSettings = { onOpenSheet(PlaybackSheetPage.Main) },
                )

                if (isLandscape) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        heroCenterpiece(
                            Modifier
                                .weight(0.45f)
                                .fillMaxHeight(),
                        )
                        Column(
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            controlsPanel(true)
                        }
                    }
                } else {
                    heroCenterpiece(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        controlsPanel(false)
                    }
                }
            }
        }

        if (showQueueSheet) {
            MusicQueueBottomSheet(
                state = state,
                onSelectQueueItem = { index ->
                    viewModel.playLiveQueueItem(index)
                    showQueueSheet = false
                },
                onDismiss = { showQueueSheet = false },
            )
        }

        if (showLyricsSheet) {
            MusicLyricsBottomSheet(
                item = item,
                currentPositionMs = state.currentPositionMs,
                durationMs = durationMs,
                onSeekTo = { positionMs -> viewModel.seekTo(positionMs) },
                onDismiss = { showLyricsSheet = false },
            )
        }

        if (showAudioOutputSheet) {
            MusicAudioOutputBottomSheet(
                onOpenAudioInfo = {
                    showAudioOutputSheet = false
                    onOpenSheet(PlaybackSheetPage.MediaInfo)
                },
                onDismiss = { showAudioOutputSheet = false },
            )
        }
    }
}

/**
 * Minimal mpvRx-style top bar: collapse chevron left, centered "Now Playing",
 * info icon right (tap = media info, long-press = playback settings).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MusicTopActionBar(
    onClose: () -> Unit,
    onOpenInfo: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(44.dp)
                .mpxFocusHighlight(CircleShape),
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.player_cd_back),
                tint = MpxTheme.colors.textPrimary,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.width(44.dp))

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.music_now_playing),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                ),
                color = MpxTheme.colors.textPrimary,
                maxLines = 1,
            )
        }

        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .mpxFocusHighlight(CircleShape)
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.music_info_cd),
                    onClick = onOpenInfo,
                    onLongClickLabel = stringResource(R.string.player_cd_more),
                    onLongClick = onOpenSettings,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = stringResource(R.string.music_info_cd),
                tint = MpxTheme.colors.textPrimary,
                modifier = Modifier.size(22.dp),
            )
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .size(44.dp)
                .mpxFocusHighlight(CircleShape),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.player_cd_more),
                tint = MpxTheme.colors.textPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun MusicControlsColumn(
    state: PlaybackState,
    item: PlayableMedia,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    lyricLines: List<LyricLine>,
    accentColor: Color,
    formatBadge: String?,
    showLiveLyricStrip: Boolean,
    showVolumeSlider: Boolean,
    sliderProgress: Float,
    displayedPositionMs: Long,
    durationMs: Long,
    isScrubbing: Boolean,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    seekBarStyle: SeekBarStyle,
    showWaveRibbon: Boolean,
    tertiaryAccentColor: Color,
    seekBarThumbStyle: SeekBarThumbStyle,
    seekBarThickness: SeekBarThickness,
    playPauseCorner: Dp,
    showQueueSheet: Boolean,
    showLyricsSheet: Boolean,
    eqActive: Boolean,
    visualizerActive: Boolean,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onToggleVisualizer: () -> Unit,
    onCycleAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit,
    onOpenMediaInfo: () -> Unit,
    compactSpacing: Boolean,
) {
    MusicTitleAndMetadataBlock(
        item = item,
        state = state,
        isFavourite = isFavourite,
        showLyricsSheet = showLyricsSheet,
        accentColor = accentColor,
        onOpenSpeed = onOpenSpeed,
        onCycleAbLoop = onCycleAbLoop,
        onClearAbLoop = onClearAbLoop,
        onOpenLyrics = onOpenLyrics,
        onToggleFavourite = onToggleFavourite,
        onAddToPlaylist = onAddToPlaylist,
    )
    if (showLiveLyricStrip) {
        Spacer(Modifier.height(if (compactSpacing) 4.dp else 8.dp))
        LiveLyricStrip(
            lines = lyricLines,
            currentPositionMs = displayedPositionMs,
            onClick = onOpenLyrics,
        )
    }
    Spacer(Modifier.height(if (compactSpacing) 4.dp else 6.dp))
    MusicSeekBarSection(
        sliderProgress = sliderProgress,
        displayedPositionMs = displayedPositionMs,
        durationMs = durationMs,
        bufferedPositionMs = state.bufferedPositionMs,
        isPlaying = state.isPlaying,
        isScrubbing = isScrubbing,
        showRemainingTime = showRemainingTime,
        onToggleRemainingTime = onToggleRemainingTime,
        onValueChange = onScrubChange,
        onValueChangeFinished = onScrubFinished,
        seekBarStyle = seekBarStyle,
        seekBarThumbStyle = seekBarThumbStyle,
        seekBarThickness = seekBarThickness,
        chapters = state.chapters,
        abLoopAMs = state.abLoopAMs,
        abLoopBMs = state.abLoopBMs,
        formatBadge = formatBadge,
        accentColor = accentColor,
        showWaveRibbon = showWaveRibbon,
        waveRibbonSecondaryColor = accentColor.copy(alpha = 0.70f),
        waveRibbonTertiaryColor = tertiaryAccentColor.copy(alpha = 0.50f),
        isLive = isLiveMediaStream(
            isPreparing = state.isPreparing,
            durationMs = durationMs,
            isPlaying = state.isPlaying,
            positionMs = displayedPositionMs,
            uri = item.uri,
        ),
        onOpenMediaInfo = onOpenMediaInfo,
    )
    Spacer(Modifier.height(if (compactSpacing) 8.dp else 16.dp))
    MusicTransportRow(
        state = state,
        playPauseCorner = playPauseCorner,
        accentColor = accentColor,
        onPrevious = onPrevious,
        onTogglePlayPause = onTogglePlayPause,
        onNext = onNext,
    )
    if (showVolumeSlider) {
        Spacer(Modifier.height(if (compactSpacing) 8.dp else 12.dp))
        MusicVolumeSlider()
    }
    Spacer(Modifier.height(if (compactSpacing) 10.dp else 18.dp))
    MusicBottomActionRow(
        state = state,
        showQueueSheet = showQueueSheet,
        eqActive = eqActive,
        visualizerActive = visualizerActive,
        accentColor = accentColor,
        onOpenEqualizer = onOpenEqualizer,
        onToggleShuffle = onToggleShuffle,
        onCycleRepeat = onCycleRepeat,
        onToggleVisualizer = onToggleVisualizer,
        onOpenAudioOutput = onOpenAudioOutput,
        onOpenQueue = onOpenQueue,
    )
}
