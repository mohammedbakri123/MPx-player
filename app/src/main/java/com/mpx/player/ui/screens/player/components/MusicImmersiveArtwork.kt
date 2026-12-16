package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionFast
import com.mpx.player.ui.theme.MpxMotionStandard
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

private const val IMMERSIVE_PORTRAIT_HEIGHT_FRACTION = 0.64f
private const val IMMERSIVE_SWIPE_FLING_VELOCITY_PX = 600f
private const val IMMERSIVE_PARALLAX_FACTOR = 0.12f

/**
 * Full-bleed immersive album artwork backdrop for the music player.
 *
 * Portrait renders artwork across the top ~64% with a smooth bottom fade mask and top header
 * vignette; landscape renders the left pane fading smoothly into the controls pane. Supports
 * horizontal swipe track switching with preloaded adjacent covers and a non-bouncy settle,
 * and falls back cleanly to [MusicArtworkHeroCard] when [coverBitmap] is null.
 */
@Composable
internal fun ImmersiveArtworkBackground(
    item: PlayableMedia,
    coverBitmap: Bitmap?,
    previousBitmap: Bitmap?,
    nextBitmap: Bitmap?,
    hasPrevious: Boolean,
    hasNext: Boolean,
    isRtl: Boolean,
    isPlaying: Boolean,
    isLandscape: Boolean,
    immersive: Boolean = true,
    animatedArtwork: Boolean = true,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val isDarkSurface = MpxTheme.colors.black.luminance() < 0.45f
    var artworkBreathPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animatedArtwork, isPlaying, reducedMotion) {
        if (!animatedArtwork || !isPlaying || reducedMotion) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    artworkBreathPhase += dt * 0.55f
                }
                lastNanos = now
            }
        }
    }
    val livingMotionBlend by animateFloatAsState(
        targetValue = if (animatedArtwork && isPlaying && !reducedMotion) 1f else 0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else MpxMotionStandard, easing = MpxEasingStandard),
        label = "musicAnimatedArtworkBlend",
    )
    val livingScale = 1f + (0.025f + 0.020f * sin(artworkBreathPhase)) * livingMotionBlend
    val livingDriftPx = (sin(artworkBreathPhase * 0.7f) * 8f) * livingMotionBlend
    val headerShadeColor = if (isDarkSurface) Color.Black else Color.White

    if (coverBitmap == null || !immersive) {
        val artScale by animateFloatAsState(
            targetValue = if (isPlaying || reducedMotion) 1.0f else 0.94f,
            animationSpec = if (reducedMotion) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 700f,
                )
            },
            label = "musicFallbackArtScale",
        )
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            if (isLandscape) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.42f)
                        .fillMaxHeight()
                        .align(Alignment.CenterStart)
                        .statusBarsPadding()
                        .padding(start = 24.dp, end = 16.dp, top = 56.dp, bottom = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MusicArtworkHeroCard(
                        item = item,
                        coverBitmap = coverBitmap,
                        artScale = artScale * livingScale,
                        isRtl = isRtl,
                        hasNext = hasNext,
                        hasPrevious = hasPrevious,
                        onSkipNext = onSkipNext,
                        onSkipPrevious = onSkipPrevious,
                        modifier = Modifier
                            .widthIn(max = 260.dp)
                            .fillMaxHeight(0.84f)
                            .aspectRatio(1f, matchHeightConstraintsFirst = true),
                    )
                }
            } else {
                val artworkHeight = minOf(maxHeight * IMMERSIVE_PORTRAIT_HEIGHT_FRACTION, maxWidth * 1.7f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(artworkHeight)
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 28.dp)
                        .padding(top = 60.dp, bottom = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MusicArtworkHeroCard(
                        item = item,
                        coverBitmap = coverBitmap,
                        artScale = artScale * livingScale,
                        isRtl = isRtl,
                        hasNext = hasNext,
                        hasPrevious = hasPrevious,
                        onSkipNext = onSkipNext,
                        onSkipPrevious = onSkipPrevious,
                        modifier = Modifier
                            .widthIn(max = 280.dp)
                            .fillMaxWidth(0.78f)
                            .aspectRatio(1f),
                    )
                }
            }
        }
        return
    }

    val coroutineScope = rememberCoroutineScope()
    val animatableOffsetX = remember { Animatable(0f) }
    var dragOffsetX by remember { mutableFloatStateOf(Float.NaN) }
    val currentSwipeOffset = remember {
        { if (!dragOffsetX.isNaN()) dragOffsetX else animatableOffsetX.value }
    }

    var swipeHandoffItemId by remember { mutableStateOf<String?>(null) }
    var swipeOutgoingBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var swipeCoverOverride by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.id, coverBitmap) {
        if (swipeHandoffItemId != null && swipeHandoffItemId != item.id && coverBitmap !== swipeOutgoingBitmap) {
            swipeHandoffItemId = null
            swipeOutgoingBitmap = null
            swipeCoverOverride = null
        }
        if (swipeHandoffItemId == null && dragOffsetX.isNaN() && animatableOffsetX.value != 0f) {
            animatableOffsetX.snapTo(0f)
        }
    }

    val latestHasNext by rememberUpdatedState(hasNext)
    val latestHasPrevious by rememberUpdatedState(hasPrevious)
    val latestIsRtl by rememberUpdatedState(isRtl)
    val latestOnSkipNext by rememberUpdatedState(onSkipNext)
    val latestOnSkipPrevious by rememberUpdatedState(onSkipPrevious)
    val latestNextBitmap by rememberUpdatedState(nextBitmap)
    val latestPrevBitmap by rememberUpdatedState(previousBitmap)
    val latestCoverBitmap by rememberUpdatedState(coverBitmap)
    val latestItemId by rememberUpdatedState(item.id)

    val settleSpec: AnimationSpec<Float> = remember(reducedMotion) {
        if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 700f,
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        val artworkHeight = if (isLandscape) {
            maxHeight
        } else {
            minOf(maxHeight * IMMERSIVE_PORTRAIT_HEIGHT_FRACTION, maxWidth * 1.7f)
        }
        val viewportWidth = constraints.maxWidth.toFloat()
        val swipeWidth = if (isLandscape) viewportWidth * 0.48f else viewportWidth

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(artworkHeight)
                .pointerInput(swipeWidth, settleSpec) {
                    if (swipeWidth <= 0f) return@pointerInput
                    val velocityTracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            velocityTracker.resetTracking()
                            dragOffsetX = animatableOffsetX.value
                            coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                animatableOffsetX.stop()
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val raw = currentSwipeOffset() + dragAmount
                            val minOffset = if (latestIsRtl) {
                                if (latestHasPrevious) -swipeWidth else 0f
                            } else {
                                if (latestHasNext) -swipeWidth else 0f
                            }
                            val maxOffset = if (latestIsRtl) {
                                if (latestHasNext) swipeWidth else 0f
                            } else {
                                if (latestHasPrevious) swipeWidth else 0f
                            }
                            dragOffsetX = raw.coerceIn(minOffset, maxOffset)
                        },
                        onDragEnd = {
                            val dragVal = currentSwipeOffset()
                            val velocityX = velocityTracker.calculateVelocity().x
                            val effectiveDrag = if (latestIsRtl) -dragVal else dragVal
                            val effectiveVelocity = if (latestIsRtl) -velocityX else velocityX
                            val threshold = swipeWidth * 0.25f

                            // +1 next, -1 previous, 0 settle back to center.
                            val direction = when {
                                (effectiveDrag < -threshold ||
                                    (effectiveDrag < 0f && effectiveVelocity < -IMMERSIVE_SWIPE_FLING_VELOCITY_PX)) &&
                                    latestHasNext -> 1
                                (effectiveDrag > threshold ||
                                    (effectiveDrag > 0f && effectiveVelocity > IMMERSIVE_SWIPE_FLING_VELOCITY_PX)) &&
                                    latestHasPrevious -> -1
                                else -> 0
                            }

                            if (direction == 0) {
                                coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    animatableOffsetX.snapTo(dragVal)
                                    dragOffsetX = Float.NaN
                                    animatableOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = settleSpec,
                                        initialVelocity = velocityX,
                                    )
                                }
                            } else {
                                val signedDir = if (latestIsRtl) -direction else direction
                                swipeHandoffItemId = latestItemId
                                swipeOutgoingBitmap = latestCoverBitmap
                                swipeCoverOverride = if (direction > 0) latestNextBitmap else latestPrevBitmap
                                coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    animatableOffsetX.snapTo(dragVal + signedDir * viewportWidth)
                                    dragOffsetX = Float.NaN
                                    if (direction > 0) latestOnSkipNext() else latestOnSkipPrevious()
                                    animatableOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = settleSpec,
                                        initialVelocity = velocityX,
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            val dragVal = currentSwipeOffset()
                            coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                animatableOffsetX.snapTo(dragVal)
                                dragOffsetX = Float.NaN
                                animatableOffsetX.animateTo(0f, settleSpec)
                            }
                        },
                    )
                }
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val artworkMask = if (isLandscape) {
                        val rtl = layoutDirection == LayoutDirection.Rtl
                        Brush.horizontalGradient(
                            0f to Color.White,
                            0.24f to Color.White,
                            0.50f to Color.White.copy(alpha = 0.14f),
                            0.72f to Color.Transparent,
                            1f to Color.Transparent,
                            startX = if (rtl) size.width else 0f,
                            endX = if (rtl) 0f else size.width,
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color.White,
                            0.48f to Color.White,
                            1f to Color.Transparent,
                        )
                    }
                    onDrawWithContent {
                        drawContent()
                        drawRect(brush = artworkMask, blendMode = BlendMode.DstIn)
                    }
                },
        ) {
            val rtlSign = if (isRtl) -1f else 1f

            if (hasPrevious) {
                val prevOffset = { -viewportWidth * rtlSign + currentSwipeOffset() }
                val isPrevVisible = {
                    if (isRtl) currentSwipeOffset() < 0f else currentSwipeOffset() > 0f
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .artworkParallaxFrame(
                            cardOffset = prevOffset,
                            visible = isPrevVisible,
                        )
                        .clipToBounds(),
                ) {
                    ImmersiveCoverLayer(
                        bitmap = previousBitmap,
                        title = item.title,
                        modifier = Modifier.artworkParallaxContent(
                            cardOffset = prevOffset,
                            viewportWidth = viewportWidth,
                            reducedMotion = reducedMotion,
                        ),
                    )
                }
            }

            if (hasNext) {
                val nextOffset = { viewportWidth * rtlSign + currentSwipeOffset() }
                val isNextVisible = {
                    if (isRtl) currentSwipeOffset() > 0f else currentSwipeOffset() < 0f
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .artworkParallaxFrame(
                            cardOffset = nextOffset,
                            visible = isNextVisible,
                        )
                        .clipToBounds(),
                ) {
                    ImmersiveCoverLayer(
                        bitmap = nextBitmap,
                        title = item.title,
                        modifier = Modifier.artworkParallaxContent(
                            cardOffset = nextOffset,
                            viewportWidth = viewportWidth,
                            reducedMotion = reducedMotion,
                        ),
                    )
                }
            }

            val currentOffset = {
                val minOffset = if (isRtl) {
                    if (hasPrevious) -viewportWidth else 0f
                } else {
                    if (hasNext) -viewportWidth else 0f
                }
                val maxOffset = if (isRtl) {
                    if (hasNext) viewportWidth else 0f
                } else {
                    if (hasPrevious) viewportWidth else 0f
                }
                currentSwipeOffset().coerceIn(minOffset, maxOffset)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .artworkParallaxFrame(cardOffset = currentOffset)
                    .graphicsLayer {
                        scaleX = livingScale
                        scaleY = livingScale
                        translationX = livingDriftPx
                    }
                    .clipToBounds(),
            ) {
                val isHoldingSwipeOverride = swipeHandoffItemId != null &&
                    (swipeHandoffItemId == item.id || coverBitmap === swipeOutgoingBitmap)
                val displayBitmap = if (isHoldingSwipeOverride) {
                    swipeCoverOverride
                } else {
                    coverBitmap
                }
                AnimatedContent(
                    targetState = item.id to displayBitmap,
                    transitionSpec = {
                        val fadeMs = if (reducedMotion || swipeHandoffItemId != null) 0 else MpxMotionStandard
                        fadeIn(tween(fadeMs, easing = MpxEasingStandard)) togetherWith
                            fadeOut(tween(if (reducedMotion || swipeHandoffItemId != null) 0 else MpxMotionFast))
                    },
                    label = "immersiveArtworkCrossfade",
                ) { (_, targetBitmap) ->
                    ImmersiveCoverLayer(
                        bitmap = targetBitmap,
                        title = item.title,
                        modifier = Modifier.artworkParallaxContent(
                            cardOffset = currentOffset,
                            viewportWidth = viewportWidth,
                            reducedMotion = reducedMotion,
                        ),
                    )
                }
            }

            // Top header vignette ensures the back, info, and overflow buttons stay legible over bright art.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape) 0.30f else 0.36f)
                    .align(Alignment.TopCenter)
                    .drawWithCache {
                        val vignette = Brush.verticalGradient(
                            0f to headerShadeColor.copy(alpha = 0.72f),
                            0.35f to headerShadeColor.copy(alpha = 0.44f),
                            0.72f to headerShadeColor.copy(alpha = 0.12f),
                            1f to Color.Transparent,
                            endY = size.height,
                        )
                        onDrawBehind {
                            drawRect(vignette)
                        }
                    },
            )
        }
    }
}

@Composable
private fun ImmersiveCoverLayer(
    bitmap: Bitmap?,
    title: String,
    modifier: Modifier = Modifier,
) {
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize(),
        )
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MpxTheme.colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = title,
                tint = MpxTheme.colors.primary,
                modifier = Modifier.size(84.dp),
            )
        }
    }
}

private fun Modifier.artworkParallaxFrame(
    cardOffset: () -> Float,
    visible: () -> Boolean = { true },
): Modifier = graphicsLayer {
    if (!visible()) {
        alpha = 0f
        return@graphicsLayer
    }
    alpha = 1f
    translationX = cardOffset()
}

private fun Modifier.artworkParallaxContent(
    cardOffset: () -> Float,
    viewportWidth: Float,
    reducedMotion: Boolean,
): Modifier = graphicsLayer {
    if (!reducedMotion && viewportWidth > 0f) {
        val offset = cardOffset()
        val progress = (abs(offset) / viewportWidth).coerceIn(0f, 1f)
        val scale = 1f + IMMERSIVE_PARALLAX_FACTOR * 2f * progress
        scaleX = scale
        scaleY = scale
        translationX = -offset * IMMERSIVE_PARALLAX_FACTOR
    }
}
