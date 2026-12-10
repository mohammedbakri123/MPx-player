package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared layout metrics and visibility transitions for the player chrome and
 * floating overlays so top chrome, bottom transport, and HUD clearances stay
 * aligned from a single source of truth.
 */
internal object PlayerChromeLayoutMetrics {
    val LandscapeEdgeInset: Dp = 24.dp
    val PortraitEdgeInset: Dp = 16.dp
    val LandscapeTransportMaxWidth: Dp = 580.dp
    val ChromeSlideDistance: Dp = 30.dp

    val AbLoopTopOffsetControlsVisible: Dp = 84.dp
    val AbLoopTopOffsetControlsHidden: Dp = 18.dp

    val SpeedHudTopOffsetControlsVisible: Dp = 72.dp
    val SpeedHudTopOffsetControlsHidden: Dp = 16.dp

    val NotificationBottomOffsetControlsVisible: Dp = 108.dp
    val NotificationBottomOffsetControlsHidden: Dp = 24.dp

    fun edgeInset(isLandscape: Boolean): Dp =
        if (isLandscape) LandscapeEdgeInset else PortraitEdgeInset

    fun abLoopTopOffset(controlsVisible: Boolean): Dp =
        if (controlsVisible) AbLoopTopOffsetControlsVisible else AbLoopTopOffsetControlsHidden

    fun speedHudTopOffset(controlsVisible: Boolean): Dp =
        if (controlsVisible) SpeedHudTopOffsetControlsVisible else SpeedHudTopOffsetControlsHidden

    fun notificationBottomOffset(controlsVisible: Boolean): Dp =
        if (controlsVisible) NotificationBottomOffsetControlsVisible else NotificationBottomOffsetControlsHidden
}

internal fun playerChromeEnterTransition(slideOffsetPx: Int): EnterTransition =
    slideInVertically(
        initialOffsetY = { slideOffsetPx },
        animationSpec = tween(durationMillis = 180, easing = LinearOutSlowInEasing),
    ) + fadeIn(
        animationSpec = tween(durationMillis = 180, easing = LinearOutSlowInEasing),
    ) + scaleIn(
        initialScale = 0.96f,
        animationSpec = tween(durationMillis = 180, easing = LinearOutSlowInEasing),
    )

internal fun playerChromeExitTransition(slideOffsetPx: Int): ExitTransition =
    slideOutVertically(
        targetOffsetY = { slideOffsetPx },
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
    ) + fadeOut(
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
    ) + scaleOut(
        targetScale = 0.96f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
    )
