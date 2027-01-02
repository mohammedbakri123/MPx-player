package com.mpx.player.util

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import java.io.File
import kotlin.math.roundToInt

private const val BLACK_FRAME_MAX_AVG_LUMA = 24.0
private const val BLACK_FRAME_MAX_BRIGHT_FRACTION = 0.04
private const val BLACK_FRAME_BRIGHT_PIXEL_LUMA = 32.0
private const val BLANK_FRAME_MAX_AVG_LUMA = 36.0
private const val BLANK_FRAME_MAX_LUMA_RANGE = 10.0

/**
 * Returns true when sampled ARGB pixels represent a black/near-black or uniform dark-blank frame.
 */
internal fun isBlackFrameSamples(argbPixels: IntArray): Boolean {
    if (argbPixels.isEmpty()) return false
    var sumLuma = 0.0
    var minLuma = 255.0
    var maxLuma = 0.0
    var brightPixels = 0
    for (pixel in argbPixels) {
        val r = (pixel ushr 16) and 0xFF
        val g = (pixel ushr 8) and 0xFF
        val b = pixel and 0xFF
        val luma = 0.299 * r + 0.587 * g + 0.114 * b
        sumLuma += luma
        if (luma < minLuma) minLuma = luma
        if (luma > maxLuma) maxLuma = luma
        if (luma >= BLACK_FRAME_BRIGHT_PIXEL_LUMA) brightPixels++
    }
    val count = argbPixels.size
    val avgLuma = sumLuma / count
    val brightFraction = brightPixels.toDouble() / count
    if (avgLuma < BLACK_FRAME_MAX_AVG_LUMA && brightFraction <= BLACK_FRAME_MAX_BRIGHT_FRACTION) {
        return true
    }
    return avgLuma < BLANK_FRAME_MAX_AVG_LUMA && (maxLuma - minLuma) <= BLANK_FRAME_MAX_LUMA_RANGE
}

/**
 * Picks candidate keyframe probe timestamps (microseconds) spread across the video so dark
 * opening intros/fade-ins are skipped cleanly without scanning the whole file.
 */
internal fun candidateThumbnailTimestampsUs(durationMs: Long): List<Long> {
    if (durationMs <= 0L) {
        return listOf(3_000_000L, 10_000_000L, 30_000_000L)
    }
    val durationUs = durationMs * 1_000L
    val percentages = if (durationMs < 5_000L) {
        listOf(25, 50, 75)
    } else {
        listOf(10, 20, 35, 50, 70)
    }
    val minOffsetUs = if (durationMs >= 5_000L) 1_500_000L else 0L
    val maxOffsetUs = (durationUs - 100_000L).coerceAtLeast(0L)
    return percentages
        .map { pct ->
            ((durationUs * pct) / 100L)
                .coerceIn(minOffsetUs.coerceAtMost(maxOffsetUs), maxOffsetUs)
        }
        .distinct()
        .filter { it >= 0L }
}

/**
 * Picks a non-black representative frame, skipping probing completely when [initialFrame] is
 * already non-black, discarding intermediate black candidates via [onDiscard], and falling back
 * to [initialFrame] when no non-black candidate exists.
 */
internal fun <T> selectNonBlackFrame(
    initialFrame: T?,
    isBlack: (T) -> Boolean,
    probeTimestampsUs: List<Long>,
    decodeFrameAt: (Long) -> T?,
    onDiscard: (T) -> Unit = {},
): T? {
    if (initialFrame != null && !isBlack(initialFrame)) {
        return initialFrame
    }
    for (timeUs in probeTimestampsUs) {
        val candidate = decodeFrameAt(timeUs) ?: continue
        if (!isBlack(candidate)) {
            return candidate
        }
        onDiscard(candidate)
    }
    return initialFrame
}

/**
 * Probes video keyframes via [MediaMetadataRetriever] to select a non-black scaled thumbnail.
 */
internal object VideoFrameProber {

    fun isBlackFrameBitmap(bitmap: Bitmap): Boolean =
        isBlackFrameSamples(sampleCenterBitmapPixels(bitmap))

    private fun sampleCenterBitmapPixels(bitmap: Bitmap): IntArray {
        if (bitmap.width <= 0 || bitmap.height <= 0) return IntArray(0)
        var tempCopy: Bitmap? = null
        val readable = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)?.also { tempCopy = it } ?: return IntArray(0)
            } else {
                bitmap
            }
        } catch (_: Exception) {
            return IntArray(0)
        }
        try {
            val w = readable.width
            val h = readable.height
            // Sample the center 80% region on a bounded <= 16x16 grid so letterbox/pillarbox
            // bars do not trigger false black-frame detection.
            val startX = (w * 0.1f).toInt().coerceIn(0, (w - 1).coerceAtLeast(0))
            val endX = (w * 0.9f).toInt().coerceIn(startX + 1, w)
            val startY = (h * 0.1f).toInt().coerceIn(0, (h - 1).coerceAtLeast(0))
            val endY = (h * 0.9f).toInt().coerceIn(startY + 1, h)
            val spanW = (endX - startX).coerceAtLeast(1)
            val spanH = (endY - startY).coerceAtLeast(1)
            val cols = minOf(16, spanW)
            val rows = minOf(16, spanH)
            val samples = IntArray(cols * rows)
            var idx = 0
            for (r in 0 until rows) {
                val y = startY + (r * spanH) / rows
                for (c in 0 until cols) {
                    val x = startX + (c * spanW) / cols
                    samples[idx++] = readable.getPixel(x, y)
                }
            }
            return samples
        } catch (_: Exception) {
            return IntArray(0)
        } finally {
            tempCopy?.recycle()
        }
    }

    fun findNonBlackVideoFrame(
        context: Context,
        filePath: String,
        contentUri: Uri?,
        width: Int,
        height: Int,
        maxProbes: Int = Int.MAX_VALUE,
    ): Bitmap? {
        val targetW = width.coerceAtLeast(160)
        val targetH = height.coerceAtLeast(160)
        val retriever = MediaMetadataRetriever()
        var assetFd: AssetFileDescriptor? = null
        try {
            val opened = when {
                filePath.isNotBlank() && File(filePath).exists() -> {
                    retriever.setDataSource(filePath)
                    true
                }
                filePath.startsWith("content://") -> {
                    retriever.setDataSource(context, Uri.parse(filePath))
                    true
                }
                contentUri != null -> {
                    retriever.setDataSource(context, contentUri)
                    true
                }
                filePath.startsWith("asset:///") -> {
                    val afd = context.assets.openFd(filePath.removePrefix("asset:///"))
                    assetFd = afd
                    retriever.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    true
                }
                else -> false
            }
            if (!opened) return null

            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            return selectNonBlackFrame(
                initialFrame = null,
                isBlack = ::isBlackFrameBitmap,
                probeTimestampsUs = candidateThumbnailTimestampsUs(durationMs).take(maxProbes.coerceAtLeast(1)),
                decodeFrameAt = { timeUs -> extractScaledFrame(retriever, timeUs, targetW, targetH) },
                onDiscard = { it.recycle() },
            )
        } catch (_: Exception) {
            return null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
            try {
                assetFd?.close()
            } catch (_: Exception) {
            }
        }
    }

    fun extractScaledFrame(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        targetW: Int,
        targetH: Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val scaled = try {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetW,
                    targetH,
                )
            } catch (_: Exception) {
                null
            }
            if (scaled != null) return scaled
        }
        return try {
            val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_PREVIOUS_SYNC)
                ?: return null
            if (raw.width > targetW || raw.height > targetH) {
                val scale = minOf(
                    targetW.toFloat() / raw.width.toFloat(),
                    targetH.toFloat() / raw.height.toFloat(),
                )
                val outW = (raw.width * scale).roundToInt().coerceAtLeast(1)
                val outH = (raw.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(raw, outW, outH, true)
                if (scaled !== raw) {
                    raw.recycle()
                }
                scaled
            } else {
                raw
            }
        } catch (_: Exception) {
            null
        }
    }
}
