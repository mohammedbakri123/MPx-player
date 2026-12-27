package com.mpx.player.ui.app

import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.util.lerp
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.parseBottomDockStyle
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.components.player.MiniPlayerCardContent
import com.mpx.player.ui.components.player.resolveMiniPlayerDockSpec
import com.mpx.player.ui.components.player.MiniPlayerMorphFullContentSettleDp
import com.mpx.player.ui.components.player.MiniPlayerMorphState
import com.mpx.player.ui.components.player.fullContentAlpha
import com.mpx.player.ui.components.player.fullContentTranslationY
import com.mpx.player.ui.components.player.miniContentAlpha
import com.mpx.player.ui.components.player.shouldShowAudioMorphOverlay
import com.mpx.player.ui.screens.player.PlayerScreen
import com.mpx.player.ui.theme.MpxTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Single-window audio mini-player <-> full-player sheet morph overlay.
 */
@Composable
internal fun AudioMiniPlayerMorphOverlay(
    audioMorphState: MiniPlayerMorphState,
    activePlaybackItem: PlayableMedia?,
    playbackState: PlaybackState,
    playbackCoordinator: PlaybackCoordinator,
    appearanceSettings: AppSettings,
    subtitleLauncher: ActivityResultLauncher<Array<String>>,
    subtitleHandler: ActivityResultHandler<Uri?>,
    hasDock: Boolean,
    isTv: Boolean,
    reducedMotion: Boolean,
    morphScope: CoroutineScope,
    fullWidthDp: Dp,
    fullHeightDp: Dp,
    rootWidthPx: Float,
    rootHeightPx: Float,
    fallbackMiniHeightPx: Float,
    morphDragRangePx: Float,
) {
    val showOverlay = shouldShowAudioMorphOverlay(
        isVisible = audioMorphState.isVisible,
        isExpandedOrExpanding = audioMorphState.isExpandedOrExpanding,
        hasDock = hasDock,
    )
    if (!showOverlay || activePlaybackItem == null || activePlaybackItem.isVideoPlayback) {
        return
    }

    PredictiveBackHandler(enabled = audioMorphState.isVisible) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                if (!reducedMotion) {
                    audioMorphState.snapFraction(1f - backEvent.progress)
                }
            }
            audioMorphState.collapse(reducedMotion = reducedMotion)
        } catch (_: CancellationException) {
            audioMorphState.expand(reducedMotion = reducedMotion)
        }
    }

    val morphDensity = LocalDensity.current
    val f = audioMorphState.fraction.coerceIn(0f, 1f)
    val measured = audioMorphState.miniBounds
    val startRect = if (measured != Rect.Zero && measured.width > 0f && measured.height > 0f) {
        measured
    } else {
        Rect(0f, rootHeightPx - fallbackMiniHeightPx, rootWidthPx, rootHeightPx)
    }
    val leftPx = lerp(startRect.left, 0f, f)
    val topPx = lerp(startRect.top, 0f, f)
    val widthPx = lerp(startRect.width, rootWidthPx, f)
    val heightPx = lerp(startRect.height, rootHeightPx, f)
    val miniSpec = resolveMiniPlayerDockSpec(
        dockStyle = parseBottomDockStyle(appearanceSettings.bottomDockStyle),
        isTv = isTv,
    )
    val startCornerRadius = miniSpec.cornerRadius
    val startSurface = if (miniSpec.isFloating) MpxTheme.colors.surfaceElevated else MpxTheme.colors.surfaceRaised
    val cornerRadius = lerpDp(startCornerRadius, 0.dp, f)
    val sheetBg = lerpColor(startSurface, MpxTheme.colors.black, f)
    val miniAlpha = miniContentAlpha(f)
    val fullAlpha = fullContentAlpha(f)
    val settlePx = with(morphDensity) { MiniPlayerMorphFullContentSettleDp.toPx() }
    val fullOffsetY = fullContentTranslationY(fullAlpha, settlePx)
    val sheetWidthDp = with(morphDensity) { widthPx.toDp() }
    val sheetHeightDp = with(morphDensity) { heightPx.toDp() }

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
            .size(width = sheetWidthDp, height = sheetHeightDp)
            .clip(RoundedCornerShape(cornerRadius))
            .background(sheetBg),
    ) {
        if (f > 0.25f || fullAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .requiredSize(width = fullWidthDp, height = fullHeightDp)
                    .align(Alignment.TopStart)
                    .graphicsLayer {
                        alpha = fullAlpha
                        translationY = fullOffsetY
                    },
            ) {
                MpxTheme(
                    settings = appearanceSettings,
                    themeOverride = "Dark",
                ) {
                    PlayerScreen(
                        subtitleLauncher = subtitleLauncher,
                        subtitleResultHandler = subtitleHandler,
                        onClose = {
                            morphScope.launch {
                                audioMorphState.collapse(reducedMotion = reducedMotion)
                            }
                        },
                        isInPipMode = false,
                        onMorphDragDelta = { deltaY ->
                            morphScope.launch {
                                audioMorphState.dragByDeltaY(deltaY, morphDragRangePx)
                            }
                        },
                        onMorphDragEnd = { velocityY ->
                            morphScope.launch {
                                audioMorphState.settleFromDrag(velocityY, morphDragRangePx, reducedMotion)
                            }
                        },
                    )
                }
            }
        }

        if (hasDock && miniAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .graphicsLayer { alpha = miniAlpha },
            ) {
                MiniPlayerCardContent(
                    state = playbackState,
                    displayItem = activePlaybackItem,
                    playbackCoordinator = playbackCoordinator,
                    dockSpec = miniSpec,
                    showBorder = false,
                    onOpenPlayer = {
                        morphScope.launch {
                            audioMorphState.expand(reducedMotion = reducedMotion)
                        }
                    },
                    backgroundColor = Color.Transparent,
                )
            }
        }
    }
}
