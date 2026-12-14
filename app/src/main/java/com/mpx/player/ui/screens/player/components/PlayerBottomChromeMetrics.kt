package com.mpx.player.ui.screens.player.components

import com.mpx.player.domain.settings.TransportClusterAlignment
import com.mpx.player.ui.components.player.formatTimeMs

/**
 * Formats the right-side seekbar counter as either total duration (`42:22`)
 * or remaining time (`-42:14`) when [showRemaining] is toggled on.
 */
internal fun formatDurationOrRemaining(
    positionMs: Long,
    durationMs: Long,
    showRemaining: Boolean,
): String {
    val safeDuration = durationMs.coerceAtLeast(0L)
    if (!showRemaining || safeDuration <= 0L) {
        return formatTimeMs(safeDuration)
    }
    val remainingMs = (safeDuration - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    return "-${formatTimeMs(remainingMs)}"
}

internal data class TransportBarMetrics(
    val utilityButtonDp: Float,
    val slotSpacingDp: Float,
    val clusterSpacingDp: Float,
    val pillHorizontalPaddingDp: Float,
    val prevNextSizeDp: Float,
    val playPauseSizeDp: Float,
    val minGroupGapDp: Float,
)

/**
 * Computes responsive spacing and button metrics for the bottom transport bar so
 * left slots, the core transport cluster, and right slots never overlap in any
 * alignment or cluster style. With 0 or 1 slot per side (or generous width),
 * returns the exact default sizes unchanged.
 */
internal fun computeTransportBarMetrics(
    availableWidthDp: Float,
    isPill: Boolean,
    leftSlotCount: Int,
    rightSlotCount: Int,
    coreCount: Int,
    alignment: TransportClusterAlignment,
): TransportBarMetrics {
    val defaultUtility = 44f
    val defaultSlotSpacing = 4f
    val defaultClusterSpacing = if (isPill) 4f else 18f
    val defaultPillPad = if (isPill) 6f else 0f
    val defaultPrevNext = if (isPill) 42f else 48f
    val defaultPlayPause = if (isPill) 44f else 56f
    val minGap = 4f

    fun totalRequiredWidth(
        utility: Float,
        slotSpacing: Float,
        clusterSpacing: Float,
        pillPad: Float,
        prevNext: Float,
        playPause: Float,
    ): Float {
        val clusterWidth = if (coreCount <= 0) {
            0f
        } else {
            val buttonsWidth = when (coreCount) {
                1 -> playPause
                2 -> prevNext + playPause
                else -> prevNext * 2f + playPause
            }
            buttonsWidth + clusterSpacing * (coreCount - 1) + pillPad * 2f
        }
        return when (alignment) {
            TransportClusterAlignment.CENTER -> {
                val leftW = if (leftSlotCount > 0) leftSlotCount * utility + (leftSlotCount - 1) * slotSpacing else 0f
                val rightW = if (rightSlotCount > 0) rightSlotCount * utility + (rightSlotCount - 1) * slotSpacing else 0f
                val gaps = (if (leftSlotCount > 0 && coreCount > 0) minGap else 0f) +
                    (if (rightSlotCount > 0 && coreCount > 0) minGap else 0f)
                leftW + clusterWidth + rightW + gaps
            }
            TransportClusterAlignment.LEFT, TransportClusterAlignment.RIGHT -> {
                val combinedCount = (leftSlotCount + rightSlotCount).coerceAtMost(4)
                val slotsW = if (combinedCount > 0) combinedCount * utility + (combinedCount - 1) * slotSpacing else 0f
                val gap = if (combinedCount > 0 && coreCount > 0) minGap else 0f
                clusterWidth + slotsW + gap
            }
        }
    }

    if (availableWidthDp <= 0f ||
        totalRequiredWidth(defaultUtility, defaultSlotSpacing, defaultClusterSpacing, defaultPillPad, defaultPrevNext, defaultPlayPause) <= availableWidthDp
    ) {
        return TransportBarMetrics(
            utilityButtonDp = defaultUtility,
            slotSpacingDp = defaultSlotSpacing,
            clusterSpacingDp = defaultClusterSpacing,
            pillHorizontalPaddingDp = defaultPillPad,
            prevNextSizeDp = defaultPrevNext,
            playPauseSizeDp = defaultPlayPause,
            minGroupGapDp = minGap,
        )
    }

    val tightSlotSpacing = 0f
    val tightClusterSpacing = if (isPill) 0f else 4f
    val tightPillPad = if (isPill) 2f else 0f
    if (totalRequiredWidth(defaultUtility, tightSlotSpacing, tightClusterSpacing, tightPillPad, defaultPrevNext, defaultPlayPause) <= availableWidthDp) {
        return TransportBarMetrics(
            utilityButtonDp = defaultUtility,
            slotSpacingDp = tightSlotSpacing,
            clusterSpacingDp = tightClusterSpacing,
            pillHorizontalPaddingDp = tightPillPad,
            prevNextSizeDp = defaultPrevNext,
            playPauseSizeDp = defaultPlayPause,
            minGroupGapDp = minGap,
        )
    }

    val compactUtility = 40f
    val compactClusterSpacing = if (isPill) 0f else 2f
    val compactPrevNext = 40f
    val compactPlayPause = if (isPill) 42f else 48f
    return TransportBarMetrics(
        utilityButtonDp = compactUtility,
        slotSpacingDp = 0f,
        clusterSpacingDp = compactClusterSpacing,
        pillHorizontalPaddingDp = tightPillPad,
        prevNextSizeDp = compactPrevNext,
        playPauseSizeDp = compactPlayPause,
        minGroupGapDp = minGap,
    )
}

/**
 * Places the transport cluster dead-center when room permits, shifting it only
 * as far as needed to stay clear of [leftWidthPx] and [rightWidthPx] by at least
 * [minGapPx]. Never overlaps either side.
 */
internal fun computeCenteredClusterX(
    totalWidthPx: Int,
    leftWidthPx: Int,
    clusterWidthPx: Int,
    rightWidthPx: Int,
    minGapPx: Int,
): Int {
    val minX = if (leftWidthPx > 0) leftWidthPx + minGapPx else 0
    val maxX = (if (rightWidthPx > 0) totalWidthPx - rightWidthPx - minGapPx else totalWidthPx) - clusterWidthPx
    val idealX = (totalWidthPx - clusterWidthPx) / 2
    return if (minX <= maxX) {
        idealX.coerceIn(minX, maxX)
    } else {
        val availableStart = leftWidthPx
        val availableEnd = (totalWidthPx - rightWidthPx).coerceAtLeast(availableStart)
        ((availableStart + availableEnd - clusterWidthPx) / 2).coerceAtLeast(availableStart)
    }
}
