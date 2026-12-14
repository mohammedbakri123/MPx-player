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
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme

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

/**
 * Unified dark minimal pill material shared across top header pills (clock/battery,
 * decoder, PILLS-mode icon buttons), the quick-action strip, and the bottom transport pill.
 */
@Composable
internal fun Modifier.playerPillSurface(
    hideBackground: Boolean,
    shape: Shape = CircleShape,
): Modifier {
    if (hideBackground) return this.clip(shape)
    return this
        .clip(shape)
        .background(MpxTheme.colors.surfaceElevated.copy(alpha = PLAYER_PILL_SURFACE_ALPHA))
        .border(MpxHairline, MpxTheme.colors.border.copy(alpha = PLAYER_PILL_BORDER_ALPHA), shape)
}

/**
 * Shared island material for floating pills/islands in PlayerScreen.
 */
@Composable
fun FloatingIsland(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    backgroundColor: Color = MpxTheme.colors.surfaceElevated.copy(alpha = PLAYER_PILL_SURFACE_ALPHA),
    borderColor: Color = MpxTheme.colors.border.copy(alpha = PLAYER_PILL_BORDER_ALPHA),
    borderWidth: Dp = MpxHairline,
    elevation: Dp = 8.dp,
    contentAlignment: Alignment = Alignment.Center,
    consumeTouches: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = (if (consumeTouches) Modifier.consumeUnconsumedPointerEvents() else Modifier)
            .then(modifier)
            .shadow(elevation = elevation, shape = shape, clip = false)
            .then(
                if (borderWidth > 0.dp && borderColor.alpha > 0f) {
                    Modifier.border(width = borderWidth, color = borderColor, shape = shape)
                } else {
                    Modifier
                },
            )
            .clip(shape),
        contentAlignment = contentAlignment,
    ) {
        if (backgroundColor.alpha > 0f) {
            // Translucent surface backdrop layer
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(backgroundColor),
            )
        }

        // Island content on top (sharp and responsive)
        content()
    }
}
