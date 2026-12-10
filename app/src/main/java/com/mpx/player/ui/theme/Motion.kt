package com.mpx.player.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/**
 * M2.5 motion tokens (#105). Subtle and standard only — quick, physical
 * motion. No bouncy, springy, or showy flourishes (UX law).
 */
val MpxMotionFast = 150
val MpxMotionStandard = 250
val MpxMotionSlow = 350

val MpxEasingStandard: Easing = FastOutSlowInEasing
val MpxEasingDecelerate: Easing = LinearOutSlowInEasing
val MpxEasingEmphasized: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

// Dock-tab switches are TAP-driven, never swipe-driven (UX law), so
// there is deliberately no swipe/slide distance token here.

/** Fast tween spec using [MpxMotionFast] and [MpxEasingStandard]. */
fun <T> mpxFastTween(): FiniteAnimationSpec<T> =
    tween(durationMillis = MpxMotionFast, easing = MpxEasingStandard)

/**
 * Fast cross-fade transform (150ms) for mode switches, search toggles,
 * and top/bottom bar swaps.
 */
fun mpxFastFadeTransform(): ContentTransform =
    fadeIn(animationSpec = tween(MpxMotionFast, easing = MpxEasingStandard)) togetherWith
        fadeOut(animationSpec = tween(MpxMotionFast, easing = MpxEasingStandard))

/**
 * Fast horizontal drill-in / drill-out transform using [MpxMotionStandard]
 * (250ms) enter and [MpxMotionFast] (150ms) exit with a short physical slide.
 */
fun mpxDrillTransform(
    forward: Boolean,
    slidePx: Int,
    isRtl: Boolean = false,
): ContentTransform {
    val direction = (if (forward) 1 else -1) * (if (isRtl) -1 else 1)
    val offsetPx = slidePx * direction
    return (slideInHorizontally(
        animationSpec = tween(MpxMotionStandard, easing = MpxEasingDecelerate),
    ) { offsetPx } + fadeIn(
        animationSpec = tween(MpxMotionStandard, easing = MpxEasingStandard),
    )) togetherWith (slideOutHorizontally(
        animationSpec = tween(MpxMotionFast, easing = MpxEasingStandard),
    ) { -offsetPx / 2 } + fadeOut(
        animationSpec = tween(MpxMotionFast, easing = MpxEasingStandard),
    ))
}
