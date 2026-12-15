package com.mpx.player.ui.screens.player.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mpx.player.domain.settings.PlayerPillStyle
import com.mpx.player.ui.theme.LocalMpxHazeState
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.hazeEffect

/**
 * Consumes remaining pointer downs on the [PointerEventPass.Main] pass after
 * child controls (sliders, buttons) run, preventing missed taps or drags on
 * floating chrome pills from leaking through to the root video gesture detector.
 *
 * Only tracks pointers whose initial `DOWN` was not claimed by a child control:
 * consuming pre-slop `MOVE` events belonging to a child `Slider` would abort
 * its drag-slop detector on [PointerEventPass.Final].
 */
internal fun Modifier.consumeUnconsumedPointerEvents(): Modifier = this.pointerInput(Unit) {
    val claimedEmptyIds = HashSet<PointerId>()
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            event.changes.forEach { change ->
                if (change.changedToDown() && !change.isConsumed) {
                    claimedEmptyIds.add(change.id)
                    change.consume()
                } else if (change.id in claimedEmptyIds) {
                    if (!change.isConsumed) {
                        change.consume()
                    }
                    if (!change.pressed) {
                        claimedEmptyIds.remove(change.id)
                    }
                }
            }
        }
    }
}

/**
 * Returns the vertical gradient stops for the top or bottom player controls scrim, or `null` when
 * [hideBackground] is enabled so player buttons and seekbar render cleanly without the black bar.
 */
internal fun playerControlsScrimColors(
    hideBackground: Boolean,
    isTop: Boolean,
): List<Color>? {
    if (hideBackground) return null
    return if (isTop) {
        listOf(
            Color.Black.copy(alpha = 0.72f),
            Color.Black.copy(alpha = 0.36f),
            Color.Transparent,
        )
    } else {
        listOf(
            Color.Transparent,
            Color.Black.copy(alpha = 0.52f),
            Color.Black.copy(alpha = 0.82f),
        )
    }
}

internal fun Modifier.playerControlsScrim(
    hideBackground: Boolean,
    isTop: Boolean,
): Modifier {
    val stops = playerControlsScrimColors(hideBackground = hideBackground, isTop = isTop)
        ?: return this
    return this.background(Brush.verticalGradient(colors = stops))
}

internal const val PLAYER_PILL_SURFACE_ALPHA = 0.84f
internal const val PLAYER_PILL_BORDER_ALPHA = 0.55f
internal val PLAYER_PILL_FROST_BLUR_RADIUS = 22.dp
internal const val PLAYER_PILL_FROST_TINT_ALPHA = 0.58f
internal const val PLAYER_PILL_FROST_FALLBACK_ALPHA = 0.80f
internal const val PLAYER_PILL_FROST_BORDER_ALPHA = 0.24f

internal enum class PlayerPillRenderMode {
    HIDDEN,
    MINIMAL,
    FROSTED_BLUR,
    FROSTED_FALLBACK_SCRIM,
    SOLID,
}

internal fun resolvePlayerPillRenderMode(
    hideBackground: Boolean,
    pillStyle: PlayerPillStyle,
    hasHazeState: Boolean,
): PlayerPillRenderMode {
    if (hideBackground) return PlayerPillRenderMode.HIDDEN
    return when (pillStyle) {
        PlayerPillStyle.MINIMAL -> PlayerPillRenderMode.MINIMAL
        PlayerPillStyle.FROSTED -> if (hasHazeState) {
            PlayerPillRenderMode.FROSTED_BLUR
        } else {
            PlayerPillRenderMode.FROSTED_FALLBACK_SCRIM
        }
        PlayerPillStyle.SOLID -> PlayerPillRenderMode.SOLID
    }
}

internal fun resolvePlayerSheetRenderMode(
    hasHazeState: Boolean,
): PlayerPillRenderMode = if (hasHazeState) {
    PlayerPillRenderMode.FROSTED_BLUR
} else {
    PlayerPillRenderMode.FROSTED_FALLBACK_SCRIM
}

internal fun shouldDisablePillShadow(
    hideBackground: Boolean,
    useThemePillStyle: Boolean,
    pillStyle: PlayerPillStyle,
): Boolean = hideBackground || (useThemePillStyle && pillStyle == PlayerPillStyle.FROSTED)

/**
 * Unified player pill material shared across top header pills (clock/battery,
 * decoder, PILLS-mode icon buttons), the quick-action strip, and the bottom transport pill.
 * Adapts to [PlayerPillStyle] (`Minimal`, `Frosted`, `Solid`).
 */
@Composable
internal fun Modifier.playerPillSurface(
    hideBackground: Boolean,
    shape: Shape = CircleShape,
): Modifier {
    val hazeState = LocalMpxHazeState.current
    val baseColor = MpxTheme.colors.surfaceElevated
    return when (resolvePlayerPillRenderMode(hideBackground, MpxTheme.appearance.playerPillStyle, hazeState != null)) {
        PlayerPillRenderMode.HIDDEN -> this.clip(shape)

        PlayerPillRenderMode.MINIMAL -> this
            .clip(shape)
            .background(baseColor.copy(alpha = PLAYER_PILL_SURFACE_ALPHA), shape)
            .border(MpxHairline, MpxTheme.colors.border.copy(alpha = PLAYER_PILL_BORDER_ALPHA), shape)

        PlayerPillRenderMode.FROSTED_BLUR -> this
            .clip(shape)
            .hazeEffect(
                state = checkNotNull(hazeState),
                style = HazeDefaults.style(
                    blurRadius = PLAYER_PILL_FROST_BLUR_RADIUS,
                    backgroundColor = baseColor,
                    tint = HazeDefaults.tint(baseColor.copy(alpha = PLAYER_PILL_FROST_TINT_ALPHA)),
                ),
            )
            .border(MpxHairline, Color.White.copy(alpha = PLAYER_PILL_FROST_BORDER_ALPHA), shape)

        PlayerPillRenderMode.FROSTED_FALLBACK_SCRIM -> this
            .clip(shape)
            .background(baseColor.copy(alpha = PLAYER_PILL_FROST_FALLBACK_ALPHA), shape)
            .border(MpxHairline, Color.White.copy(alpha = PLAYER_PILL_FROST_BORDER_ALPHA), shape)

        PlayerPillRenderMode.SOLID -> this
            .clip(shape)
            .background(baseColor.copy(alpha = 0.98f), shape)
            .border(MpxHairline, MpxTheme.colors.border.copy(alpha = 0.85f), shape)
    }
}

/**
 * Shared frosted glass surface for all player sheets, popovers, and overlays.
 * Uses live Haze blur (`22.dp`, dark-theme frost tint `0.58f`, `0.24f` white border)
 * matching [playerPillSurface] when [LocalMpxHazeState] is available, and falls back
 * honestly to the matching translucent frost scrim (`0.80f`) when no live Haze source
 * is present (e.g., `Minimal` or `Solid` pill `SurfaceView` playback).
 */
@Composable
internal fun Modifier.playerSheetFrostSurface(
    shape: Shape = RoundedCornerShape(20.dp),
): Modifier {
    val hazeState = LocalMpxHazeState.current
    val baseColor = MpxTheme.colors.surfaceElevated
    return when (resolvePlayerSheetRenderMode(hasHazeState = hazeState != null)) {
        PlayerPillRenderMode.FROSTED_BLUR -> this
            .clip(shape)
            .hazeEffect(
                state = checkNotNull(hazeState),
                style = HazeDefaults.style(
                    blurRadius = PLAYER_PILL_FROST_BLUR_RADIUS,
                    backgroundColor = baseColor,
                    tint = HazeDefaults.tint(baseColor.copy(alpha = PLAYER_PILL_FROST_TINT_ALPHA)),
                ),
            )
            .border(MpxHairline, Color.White.copy(alpha = PLAYER_PILL_FROST_BORDER_ALPHA), shape)

        else -> this
            .clip(shape)
            .background(baseColor.copy(alpha = PLAYER_PILL_FROST_FALLBACK_ALPHA), shape)
            .border(MpxHairline, Color.White.copy(alpha = PLAYER_PILL_FROST_BORDER_ALPHA), shape)
    }
}

/**
 * Shared island material for floating pills/islands in PlayerScreen.
 * Uses [MpxTheme.appearance.playerPillStyle] when [backgroundColor] is [Color.Unspecified].
 */
@Composable
fun FloatingIsland(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    backgroundColor: Color = Color.Unspecified,
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = MpxHairline,
    elevation: Dp = 8.dp,
    hideBackground: Boolean = false,
    contentAlignment: Alignment = Alignment.Center,
    consumeTouches: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val useThemePillStyle = backgroundColor == Color.Unspecified && borderColor == Color.Unspecified
    val disableShadow = shouldDisablePillShadow(
        hideBackground = hideBackground,
        useThemePillStyle = useThemePillStyle,
        pillStyle = MpxTheme.appearance.playerPillStyle,
    )
    val resolvedBg = if (backgroundColor == Color.Unspecified) {
        MpxTheme.colors.surfaceElevated.copy(alpha = PLAYER_PILL_SURFACE_ALPHA)
    } else {
        backgroundColor
    }
    val resolvedBorder = if (borderColor == Color.Unspecified) {
        MpxTheme.colors.border.copy(alpha = PLAYER_PILL_BORDER_ALPHA)
    } else {
        borderColor
    }

    Box(
        modifier = (if (consumeTouches) Modifier.consumeUnconsumedPointerEvents() else Modifier)
            .then(modifier)
            .shadow(elevation = if (disableShadow) 0.dp else elevation, shape = shape, clip = false)
            .then(
                if (useThemePillStyle) {
                    Modifier.playerPillSurface(hideBackground = hideBackground, shape = shape)
                } else {
                    Modifier
                        .then(
                            if (borderWidth > 0.dp && resolvedBorder.alpha > 0f) {
                                Modifier.border(width = borderWidth, color = resolvedBorder, shape = shape)
                            } else {
                                Modifier
                            },
                        )
                        .clip(shape)
                },
            ),
        contentAlignment = contentAlignment,
    ) {
        if (!useThemePillStyle && resolvedBg.alpha > 0f) {
            // Explicit caller backdrop layer
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(resolvedBg),
            )
        }

        // Island content on top (sharp and responsive)
        content()
    }
}
