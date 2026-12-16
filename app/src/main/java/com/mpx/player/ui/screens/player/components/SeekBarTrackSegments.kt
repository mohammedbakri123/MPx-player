package com.mpx.player.ui.screens.player.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope

internal const val SEEKBAR_BUFFERED_ALPHA = 0.40f
internal const val SEEKBAR_UNPLAYED_ALPHA = 0.24f
internal val SEEKBAR_AB_LOOP_COLOR = Color(0xFFFFB300)

internal data class SeekBarTrackSegment(
    val start: Float,
    val end: Float,
)

/**
 * Splits a seekbar track `[trackStart, trackEnd]` around chapter boundaries and any
 * extra visual gaps (such as the split-pill thumb gap), sorting and merging overlapping
 * gaps so every seekbar style renders identical chapter geometry.
 */
internal fun computeSeekBarTrackSegments(
    chapterFractions: List<Float>,
    trackStart: Float,
    trackEnd: Float,
    chapterGapHalf: Float,
    extraGaps: List<Pair<Float, Float>> = emptyList(),
    isRtl: Boolean = false,
): List<SeekBarTrackSegment> {
    val trackWidth = trackEnd - trackStart
    if (trackWidth <= 0f) return emptyList()

    val gaps = buildList {
        chapterFractions.forEach { rawFrac ->
            if (!rawFrac.isFinite() || rawFrac <= 0f || rawFrac >= 1f) return@forEach
            val visualFrac = if (isRtl) 1f - rawFrac else rawFrac
            val center = trackStart + visualFrac * trackWidth
            if (center > trackStart + chapterGapHalf && center < trackEnd - chapterGapHalf) {
                add((center - chapterGapHalf) to (center + chapterGapHalf))
            }
        }
        extraGaps.forEach { (start, end) ->
            val safeStart = start.coerceIn(trackStart, trackEnd)
            val safeEnd = end.coerceIn(trackStart, trackEnd)
            if (safeEnd > safeStart) add(safeStart to safeEnd)
        }
    }.sortedBy { it.first }

    val segments = mutableListOf<SeekBarTrackSegment>()
    var cursor = trackStart
    gaps.forEach { (gapStart, gapEnd) ->
        if (gapStart > cursor) {
            segments += SeekBarTrackSegment(cursor, gapStart)
        }
        cursor = maxOf(cursor, gapEnd)
    }
    if (cursor < trackEnd) {
        segments += SeekBarTrackSegment(cursor, trackEnd)
    }
    return segments
}

private val seekBarSegmentPath = ThreadLocal.withInitial { Path() }

/**
 * Draws a linear seekbar as stacked layers (unplayed -> buffered -> played) across
 * chapter-segmented track pieces. Keeping the unplayed track underneath lets the
 * buffered layer terminate with a real rounded cap without leaving transparent wedges.
 */
internal fun DrawScope.drawLayeredSeekBarSegments(
    segments: List<SeekBarTrackSegment>,
    trackStart: Float,
    trackEnd: Float,
    playedPx: Float,
    bufferedPx: Float,
    centerY: Float,
    trackHeight: Float,
    playedColor: Color,
    bufferedColor: Color,
    unplayedColor: Color,
    innerCornerRadiusPx: Float,
    isRtl: Boolean = false,
) {
    if (trackHeight <= 0f || trackEnd <= trackStart || segments.isEmpty()) return

    val outerRadius = trackHeight / 2f
    val innerRadius = minOf(innerCornerRadiusPx, outerRadius)
    val cornerOuter = CornerRadius(outerRadius, outerRadius)
    val cornerInner = CornerRadius(innerRadius, innerRadius)
    val cornerZero = CornerRadius.Zero
    val reusablePath = seekBarSegmentPath.get() ?: Path().also { seekBarSegmentPath.set(it) }
    val edgeEpsilon = 0.5f

    fun cornerFor(radius: Float): CornerRadius = when {
        radius == outerRadius -> cornerOuter
        radius == innerRadius -> cornerInner
        radius == 0f -> cornerZero
        else -> CornerRadius(radius, radius)
    }

    fun drawPiece(
        startX: Float,
        endX: Float,
        color: Color,
        leftRadius: Float,
        rightRadius: Float,
    ) {
        if (endX - startX < edgeEpsilon) return
        val cLeft = cornerFor(leftRadius)
        val cRight = cornerFor(rightRadius)
        reusablePath.reset()
        reusablePath.addRoundRect(
            RoundRect(
                left = startX,
                top = centerY - outerRadius,
                right = endX,
                bottom = centerY + outerRadius,
                topLeftCornerRadius = cLeft,
                bottomLeftCornerRadius = cLeft,
                topRightCornerRadius = cRight,
                bottomRightCornerRadius = cRight,
            ),
        )
        drawPath(reusablePath, color)
    }

    fun segmentLeftRadius(segment: SeekBarTrackSegment): Float =
        if (segment.start <= trackStart + edgeEpsilon) outerRadius else innerRadius

    fun segmentRightRadius(segment: SeekBarTrackSegment): Float =
        if (segment.end >= trackEnd - edgeEpsilon) outerRadius else innerRadius

    fun drawRange(
        rangeStart: Float,
        rangeEnd: Float,
        color: Color,
        roundStartEdge: Boolean = false,
        roundEndEdge: Boolean = false,
    ) {
        val safeStart = rangeStart.takeIf { it.isFinite() }?.coerceIn(trackStart, trackEnd) ?: trackStart
        val safeEnd = rangeEnd.takeIf { it.isFinite() }?.coerceIn(safeStart, trackEnd) ?: safeStart
        if (safeEnd - safeStart < edgeEpsilon) return

        segments.forEach { segment ->
            val pieceStart = maxOf(segment.start, safeStart)
            val pieceEnd = minOf(segment.end, safeEnd)
            if (pieceEnd - pieceStart < edgeEpsilon) return@forEach

            val startsAtSegmentBoundary = pieceStart <= segment.start + edgeEpsilon
            val endsAtSegmentBoundary = pieceEnd >= segment.end - edgeEpsilon
            val leftRadius = when {
                startsAtSegmentBoundary -> segmentLeftRadius(segment)
                roundStartEdge && pieceStart <= safeStart + edgeEpsilon -> outerRadius
                else -> 0f
            }
            val rightRadius = when {
                endsAtSegmentBoundary -> segmentRightRadius(segment)
                roundEndEdge && pieceEnd >= safeEnd - edgeEpsilon -> outerRadius
                else -> 0f
            }
            drawPiece(pieceStart, pieceEnd, color, leftRadius, rightRadius)
        }
    }

    // 1. Unplayed base pill owns the true outer shape.
    drawRange(trackStart, trackEnd, unplayedColor)

    // 2. Buffered overlay terminates with a real rounded cap over the unplayed base.
    if (isRtl) {
        if (bufferedPx < playedPx) {
            drawRange(bufferedPx, playedPx, bufferedColor, roundStartEdge = true)
        }
        if (playedPx < trackEnd) {
            drawRange(playedPx, trackEnd, playedColor)
        }
    } else {
        if (bufferedPx > playedPx) {
            drawRange(playedPx, bufferedPx, bufferedColor, roundEndEdge = true)
        }
        if (playedPx > trackStart) {
            drawRange(trackStart, playedPx, playedColor)
        }
    }
}

private val LIVE_STREAM_SCHEMES = listOf("http://", "https://", "rtsp://", "rtmp://", "mms://", "udp://", "rtp://")

/**
 * Returns true when playback is an active live broadcast with no finite end duration,
 * so the right-hand duration timer swaps to a LIVE pill instead of showing 00:00.
 */
internal fun isLiveMediaStream(
    isPreparing: Boolean,
    durationMs: Long,
    isPlaying: Boolean,
    positionMs: Long,
    uri: String?,
): Boolean {
    if (isPreparing || durationMs > 0L) return false
    val lowerUri = uri?.lowercase().orEmpty()
    val isNetworkStream = LIVE_STREAM_SCHEMES.any { lowerUri.startsWith(it) }
    return isNetworkStream || (isPlaying && positionMs > 0L)
}
