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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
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
    val LandscapeNavBarClearance: Dp = 8.dp
    val HeaderIconButtonSize: Dp = 44.dp
    val HeaderIconGlyphSize: Dp = 24.dp
    val HeaderIconOpticalBleed: Dp = iconButtonOpticalBleed(
        buttonSize = HeaderIconButtonSize,
        iconSize = HeaderIconGlyphSize,
    )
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

    /**
     * Symmetric horizontal rail inset shared by every row in [PlayerTopChrome]
     * and [PlayerBottomChrome]. Uses the larger horizontal navigation bar inset
     * (e.g. 3-button nav in landscape) on both sides so left/right rails stay
     * equal and the centre transport cluster stays centred on the screen,
     * without stacking asymmetric punch-hole displayCutout insets on top of the
     * tight edge margin.
     */
    fun horizontalRailInset(
        isLandscape: Boolean,
        navBarLeft: Dp = 0.dp,
        navBarRight: Dp = 0.dp,
    ): Dp {
        val base = edgeInset(isLandscape)
        val maxNav = maxOf(navBarLeft, navBarRight)
        return if (maxNav > 0.dp) maxOf(base, maxNav + LandscapeNavBarClearance) else base
    }

    /**
     * Transparent horizontal touch padding on each side of a bare (un-pilled)
     * icon button of [buttonSize] centring an icon of [iconSize].
     */
    fun iconButtonOpticalBleed(
        buttonSize: Dp,
        iconSize: Dp,
    ): Dp = ((buttonSize - iconSize) / 2f).coerceAtLeast(0.dp)

    fun abLoopTopOffset(controlsVisible: Boolean): Dp =
        if (controlsVisible) AbLoopTopOffsetControlsVisible else AbLoopTopOffsetControlsHidden

    fun speedHudTopOffset(controlsVisible: Boolean): Dp =
        if (controlsVisible) SpeedHudTopOffsetControlsVisible else SpeedHudTopOffsetControlsHidden

    fun notificationBottomOffset(controlsVisible: Boolean): Dp =
        if (controlsVisible) NotificationBottomOffsetControlsVisible else NotificationBottomOffsetControlsHidden
}

@Composable
internal fun playerChromeHorizontalRailInset(isLandscape: Boolean): Dp {
    val layoutDirection = LocalLayoutDirection.current
    val navPadding = WindowInsets.navigationBars.asPaddingValues()
    return PlayerChromeLayoutMetrics.horizontalRailInset(
        isLandscape = isLandscape,
        navBarLeft = navPadding.calculateLeftPadding(layoutDirection),
        navBarRight = navPadding.calculateRightPadding(layoutDirection),
    )
}

/**
 * Pulls a bare (un-pilled) edge icon button's visual glyph onto the shared
 * horizontal chrome rail while preserving its full touch target by letting
 * the transparent touch padding bleed into the outer edge margin.
 */
internal fun Modifier.chromeEdgeOpticalBleed(
    start: Dp = 0.dp,
    end: Dp = 0.dp,
): Modifier {
    if (start == 0.dp && end == 0.dp) return this
    return layout { measurable, constraints ->
        val startPx = start.roundToPx()
        val endPx = end.roundToPx()
        val placeable = measurable.measure(constraints)
        val layoutWidth = (placeable.width - startPx - endPx).coerceAtLeast(0)
        layout(layoutWidth, placeable.height) {
            placeable.placeRelative(x = -startPx, y = 0)
        }
    }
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
