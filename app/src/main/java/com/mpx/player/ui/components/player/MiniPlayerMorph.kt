package com.mpx.player.ui.components.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mpx.player.domain.settings.BottomDockStyle

/**
 * Critically damped spring parameters for the mini-player <-> full audio player morph.
 *
 * With dampingRatio = 1.0 (NoBouncy) and stiffness = 700, omega_n = sqrt(700) ~= 26.46 rad/s.
 * A critically damped response (1 + omega_n * t) * exp(-omega_n * t) reaches 99% settled
 * at t = 0.25 s (~250 ms), matching MPx's standard motion duration with zero bounce.
 */
const val MiniPlayerMorphDampingRatio = Spring.DampingRatioNoBouncy
const val MiniPlayerMorphStiffness = 700f

/** Projection lookahead (seconds) when deciding whether a released drag opens or closes. */
const val MiniPlayerMorphVelocityProjectionSeconds = 0.18f

/** Expansion fraction at which full-player content starts fading and settling in. */
const val MiniPlayerMorphFullContentStartFraction = 0.25f

/** Vertical rise distance as full-player content fades into place. */
val MiniPlayerMorphFullContentSettleDp = 24.dp

/**
 * Container geometry for [MiniPlayer] and [com.mpx.player.ui.app.AudioMiniPlayerMorphOverlay],
 * mirroring [com.mpx.player.ui.components.MpxBottomBar] for each [BottomDockStyle].
 */
internal data class MiniPlayerDockSpec(
    val dockStyle: BottomDockStyle,
    val isFloating: Boolean,
    val horizontalMargin: Dp,
    val topPadding: Dp,
    val height: Dp?,
    val cornerRadius: Dp,
    val shape: Shape,
)

internal fun resolveMiniPlayerDockSpec(
    dockStyle: BottomDockStyle,
    isTv: Boolean = false,
): MiniPlayerDockSpec {
    if (isTv || dockStyle == BottomDockStyle.DOCKED) {
        return MiniPlayerDockSpec(
            dockStyle = BottomDockStyle.DOCKED,
            isFloating = false,
            horizontalMargin = 0.dp,
            topPadding = 0.dp,
            height = null,
            cornerRadius = 0.dp,
            shape = RectangleShape,
        )
    }
    return when (dockStyle) {
        BottomDockStyle.FLOATING -> MiniPlayerDockSpec(
            dockStyle = BottomDockStyle.FLOATING,
            isFloating = true,
            horizontalMargin = 16.dp,
            topPadding = 4.dp,
            height = 60.dp,
            cornerRadius = 30.dp,
            shape = CircleShape,
        )
        BottomDockStyle.COMPACT -> MiniPlayerDockSpec(
            dockStyle = BottomDockStyle.COMPACT,
            isFloating = true,
            horizontalMargin = 24.dp,
            topPadding = 4.dp,
            height = 52.dp,
            cornerRadius = 26.dp,
            shape = CircleShape,
        )
        BottomDockStyle.DOCKED -> MiniPlayerDockSpec(
            dockStyle = BottomDockStyle.DOCKED,
            isFloating = false,
            horizontalMargin = 0.dp,
            topPadding = 0.dp,
            height = null,
            cornerRadius = 0.dp,
            shape = RectangleShape,
        )
    }
}

/** Non-morph (video) predictive-back visual preview parameters. */
const val VideoPredictiveBackMinScale = 0.955f
const val VideoPredictiveBackShiftFraction = 0.04f
const val VideoPredictiveBackMaxControlsFade = 0.20f

/**
 * Whether [com.mpx.player.ui.app.AudioMiniPlayerMorphOverlay] should render.
 *
 * On routes without a bottom dock (e.g. Settings), the collapsed mini player must hide
 * while an already-expanded full audio player stays visible.
 */
internal fun shouldShowAudioMorphOverlay(
    isVisible: Boolean,
    isExpandedOrExpanding: Boolean,
    hasDock: Boolean,
): Boolean = isVisible && (hasDock || isExpandedOrExpanding)

/** Mini content fades out quickly across [0f, 0.5f]. */
fun miniContentAlpha(fraction: Float): Float =
    (1f - fraction.coerceIn(0f, 1f) * 2f).coerceIn(0f, 1f)

/** Full content fades in late across [0.25f, 1f]. */
fun fullContentAlpha(fraction: Float): Float {
    val span = 1f - MiniPlayerMorphFullContentStartFraction
    return ((fraction.coerceIn(0f, 1f) - MiniPlayerMorphFullContentStartFraction) / span).coerceIn(0f, 1f)
}

/** Full content starts [settleDistancePx] below its resting position and rises to 0 as alpha -> 1. */
fun fullContentTranslationY(fullAlpha: Float, settleDistancePx: Float): Float =
    settleDistancePx * (1f - fullAlpha.coerceIn(0f, 1f))

/**
 * Decides whether a released drag should settle open (true) or collapsed (false)
 * using projected position: fraction + velocityFractionPerSec * 0.18 >= 0.5.
 */
fun shouldSettleExpanded(fraction: Float, velocityFractionPerSec: Float): Boolean =
    (fraction + velocityFractionPerSec * MiniPlayerMorphVelocityProjectionSeconds) >= 0.5f

data class VideoPredictiveBackTransform(
    val scale: Float,
    val translationX: Float,
    val pivotX: Float,
    val controlsAlpha: Float,
)

/**
 * Computes the predictive-back preview transform for the non-morph (video) player:
 * scales down to 0.955 anchored at the swipe edge, shifts 4% of screen width away
 * from the swipe edge, and fades player controls by up to 20%.
 */
fun computeVideoPredictiveBackTransform(
    progress: Float,
    isLeftEdge: Boolean,
    screenWidthPx: Float,
): VideoPredictiveBackTransform {
    val p = progress.coerceIn(0f, 1f)
    val scale = 1f + (VideoPredictiveBackMinScale - 1f) * p
    val shiftDirection = if (isLeftEdge) 1f else -1f
    val translationX = shiftDirection * screenWidthPx * VideoPredictiveBackShiftFraction * p
    val pivotX = if (isLeftEdge) 0f else 1f
    val controlsAlpha = (1f - VideoPredictiveBackMaxControlsFade * p).coerceIn(0f, 1f)
    return VideoPredictiveBackTransform(
        scale = scale,
        translationX = translationX,
        pivotX = pivotX,
        controlsAlpha = controlsAlpha,
    )
}

@Stable
class MiniPlayerMorphState {
    val fractionAnimatable = Animatable(0f)

    var isTargetExpanded by mutableStateOf(false)
        private set

    var miniBounds by mutableStateOf(Rect.Zero)

    val fraction: Float
        get() = fractionAnimatable.value

    val isVisible: Boolean
        get() = fraction > 0.001f || isTargetExpanded

    val isExpandedOrExpanding: Boolean
        get() = isTargetExpanded || fraction >= 0.5f

    private fun morphSpringSpec() = spring<Float>(
        dampingRatio = MiniPlayerMorphDampingRatio,
        stiffness = MiniPlayerMorphStiffness,
        visibilityThreshold = 0.001f,
    )

    suspend fun expand(
        reducedMotion: Boolean,
        initialVelocityFractionPerSec: Float = 0f,
    ) {
        isTargetExpanded = true
        if (reducedMotion) {
            fractionAnimatable.snapTo(1f)
        } else {
            fractionAnimatable.animateTo(
                targetValue = 1f,
                animationSpec = morphSpringSpec(),
                initialVelocity = initialVelocityFractionPerSec,
            )
        }
    }

    suspend fun collapse(
        reducedMotion: Boolean,
        initialVelocityFractionPerSec: Float = 0f,
    ) {
        isTargetExpanded = false
        if (reducedMotion) {
            fractionAnimatable.snapTo(0f)
        } else {
            fractionAnimatable.animateTo(
                targetValue = 0f,
                animationSpec = morphSpringSpec(),
                initialVelocity = initialVelocityFractionPerSec,
            )
        }
    }

    suspend fun snapFraction(targetFraction: Float) {
        val clamped = targetFraction.coerceIn(0f, 1f)
        if (clamped > 0f) {
            isTargetExpanded = true
        }
        fractionAnimatable.snapTo(clamped)
    }

    suspend fun dragByDeltaY(deltaY: Float, dragRangePx: Float) {
        if (dragRangePx <= 0f) return
        val next = (fractionAnimatable.value - deltaY / dragRangePx).coerceIn(0f, 1f)
        if (next > 0f) {
            isTargetExpanded = true
        }
        fractionAnimatable.snapTo(next)
    }

    suspend fun settleFromDrag(
        velocityYPxPerSec: Float,
        dragRangePx: Float,
        reducedMotion: Boolean,
    ) {
        val velocityFractionPerSec = if (dragRangePx > 0f) -velocityYPxPerSec / dragRangePx else 0f
        if (shouldSettleExpanded(fractionAnimatable.value, velocityFractionPerSec)) {
            expand(reducedMotion = reducedMotion, initialVelocityFractionPerSec = velocityFractionPerSec)
        } else {
            collapse(reducedMotion = reducedMotion, initialVelocityFractionPerSec = velocityFractionPerSec)
        }
    }
}

@Composable
fun rememberMiniPlayerMorphState(): MiniPlayerMorphState =
    remember { MiniPlayerMorphState() }
