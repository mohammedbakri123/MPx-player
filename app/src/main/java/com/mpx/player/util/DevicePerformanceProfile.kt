package com.mpx.player.util

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable

/**
 * Coarse hardware capability tier used to tune memory budgets, thumbnail decoding,
 * live blur effects, visualizer frame pacing, and mpv cache limits on older or
 * low-RAM Android devices without altering look or behavior on modern phones.
 */
enum class DevicePerformanceTier {
    STANDARD,
    LOW_END,
}

/**
 * Immutable device-tuned performance budgets derived once per process from
 * hardware RAM, Dalvik/ART heap class, API level, and CPU core count.
 */
@Immutable
data class DevicePerformanceProfile(
    val tier: DevicePerformanceTier,
    val supportsLiveBlur: Boolean,
    val thumbnailCacheSizeKb: Int,
    val thumbnailDecodeConcurrency: Int,
    val useRgb565Thumbnails: Boolean,
    val maxBlackFrameProbes: Int,
    val musicCoverMaxPx: Int,
    val seekPreviewCacheEntries: Int,
    val seekPreviewMaxWidthPx: Int,
    val seekPreviewMaxHeightPx: Int,
    val seekPreviewDebounceMs: Long,
    val prewarmSeekPreview: Boolean,
    val visualizerBlobSubdivisions: Int,
    val visualizerMinFrameIntervalNs: Long,
    val visualizerPollIntervalNs: Long,
    val mpvDemuxerMaxBytes: String?,
    val mpvDemuxerMaxBackBytes: String?,
    val mpvCacheSecs: String?,
    val mpvReadaheadSecs: String?,
) {
    val isLowEnd: Boolean
        get() = tier == DevicePerformanceTier.LOW_END

    companion object {
        internal const val LOW_END_MAX_TOTAL_RAM_MB = 3072L
        internal const val LOW_END_MAX_MEMORY_CLASS_MB = 192
        internal const val LOW_END_MAX_CORES_LEGACY_API = 4

        internal const val STANDARD_THUMBNAIL_CONCURRENCY = 4
        internal const val LOW_END_THUMBNAIL_CONCURRENCY = 2

        internal const val STANDARD_MUSIC_COVER_PX = 1080
        internal const val LOW_END_MUSIC_COVER_PX = 512

        internal const val STANDARD_SEEK_CACHE_ENTRIES = 48
        internal const val LOW_END_SEEK_CACHE_ENTRIES = 12
        internal const val STANDARD_SEEK_MAX_WIDTH_PX = 320
        internal const val STANDARD_SEEK_MAX_HEIGHT_PX = 180
        internal const val LOW_END_SEEK_MAX_WIDTH_PX = 240
        internal const val LOW_END_SEEK_MAX_HEIGHT_PX = 135
        internal const val STANDARD_SEEK_DEBOUNCE_MS = 35L
        internal const val LOW_END_SEEK_DEBOUNCE_MS = 75L

        internal const val STANDARD_VISUALIZER_POLL_NS = 33_000_000L // ~30 Hz
        internal const val LOW_END_VISUALIZER_POLL_NS = 66_000_000L // ~15 Hz
        internal const val LOW_END_VISUALIZER_FRAME_NS = 33_000_000L // ~30 fps
        internal const val POWER_SAVE_VISUALIZER_POLL_NS = 100_000_000L // ~10 Hz
        internal const val POWER_SAVE_VISUALIZER_FRAME_NS = 50_000_000L // ~20 fps

        internal const val LOW_END_MPV_DEMUXER_MAX_BYTES = "24MiB"
        internal const val LOW_END_MPV_DEMUXER_MAX_BACK_BYTES = "8MiB"
        internal const val LOW_END_MPV_CACHE_SECS = "30"
        internal const val LOW_END_MPV_READAHEAD_SECS = "10"

        val STANDARD: DevicePerformanceProfile = fromMetrics(
            isLowRamDevice = false,
            totalRamMb = 6144L,
            memoryClassMb = 256,
            maxHeapKb = 256 * 1024,
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            cpuCores = 8,
        )

        @Volatile
        private var cachedProfile: DevicePerformanceProfile? = null

        /**
         * Classifies the device into [DevicePerformanceTier.LOW_END] or
         * [DevicePerformanceTier.STANDARD] using pure hardware signals.
         */
        internal fun classifyDeviceTier(
            isLowRamDevice: Boolean,
            totalRamMb: Long,
            memoryClassMb: Int,
            sdkInt: Int,
            cpuCores: Int,
        ): DevicePerformanceTier {
            if (isLowRamDevice) return DevicePerformanceTier.LOW_END
            if (totalRamMb in 1L..LOW_END_MAX_TOTAL_RAM_MB) return DevicePerformanceTier.LOW_END
            if (memoryClassMb in 1..LOW_END_MAX_MEMORY_CLASS_MB) return DevicePerformanceTier.LOW_END
            if (sdkInt in 1 until Build.VERSION_CODES.Q && cpuCores in 1..LOW_END_MAX_CORES_LEGACY_API) {
                return DevicePerformanceTier.LOW_END
            }
            return DevicePerformanceTier.STANDARD
        }

        /**
         * Live Haze blur relies on hardware RenderEffect (Android 12 / API 31+) and
         * enough GPU/RAM headroom. Older OS versions and low-end devices fall back
         * cleanly to MPx's translucent frosted scrims and zero-copy SurfaceView playback.
         */
        internal fun supportsLiveBlur(
            tier: DevicePerformanceTier,
            sdkInt: Int,
        ): Boolean = tier == DevicePerformanceTier.STANDARD &&
            (sdkInt <= 0 || sdkInt >= Build.VERSION_CODES.S)

        internal fun thumbnailCacheSizeKb(
            maxHeapKb: Int,
            tier: DevicePerformanceTier,
        ): Int {
            val safeHeapKb = maxHeapKb.coerceAtLeast(32 * 1024)
            return when (tier) {
                DevicePerformanceTier.STANDARD -> (safeHeapKb / 8).coerceIn(16 * 1024, 64 * 1024)
                DevicePerformanceTier.LOW_END -> (safeHeapKb / 16).coerceIn(4 * 1024, 16 * 1024)
            }
        }

        internal fun fromMetrics(
            isLowRamDevice: Boolean,
            totalRamMb: Long,
            memoryClassMb: Int,
            maxHeapKb: Int,
            sdkInt: Int,
            cpuCores: Int,
        ): DevicePerformanceProfile {
            val tier = classifyDeviceTier(
                isLowRamDevice = isLowRamDevice,
                totalRamMb = totalRamMb,
                memoryClassMb = memoryClassMb,
                sdkInt = sdkInt,
                cpuCores = cpuCores,
            )
            val lowEnd = tier == DevicePerformanceTier.LOW_END
            return DevicePerformanceProfile(
                tier = tier,
                supportsLiveBlur = supportsLiveBlur(tier, sdkInt),
                thumbnailCacheSizeKb = thumbnailCacheSizeKb(maxHeapKb, tier),
                thumbnailDecodeConcurrency = if (lowEnd) LOW_END_THUMBNAIL_CONCURRENCY else STANDARD_THUMBNAIL_CONCURRENCY,
                useRgb565Thumbnails = lowEnd,
                maxBlackFrameProbes = if (lowEnd) 2 else 5,
                musicCoverMaxPx = if (lowEnd) LOW_END_MUSIC_COVER_PX else STANDARD_MUSIC_COVER_PX,
                seekPreviewCacheEntries = if (lowEnd) LOW_END_SEEK_CACHE_ENTRIES else STANDARD_SEEK_CACHE_ENTRIES,
                seekPreviewMaxWidthPx = if (lowEnd) LOW_END_SEEK_MAX_WIDTH_PX else STANDARD_SEEK_MAX_WIDTH_PX,
                seekPreviewMaxHeightPx = if (lowEnd) LOW_END_SEEK_MAX_HEIGHT_PX else STANDARD_SEEK_MAX_HEIGHT_PX,
                seekPreviewDebounceMs = if (lowEnd) LOW_END_SEEK_DEBOUNCE_MS else STANDARD_SEEK_DEBOUNCE_MS,
                prewarmSeekPreview = !lowEnd,
                visualizerBlobSubdivisions = if (lowEnd) 1 else 2,
                visualizerMinFrameIntervalNs = if (lowEnd) LOW_END_VISUALIZER_FRAME_NS else 0L,
                visualizerPollIntervalNs = if (lowEnd) LOW_END_VISUALIZER_POLL_NS else STANDARD_VISUALIZER_POLL_NS,
                mpvDemuxerMaxBytes = if (lowEnd) LOW_END_MPV_DEMUXER_MAX_BYTES else null,
                mpvDemuxerMaxBackBytes = if (lowEnd) LOW_END_MPV_DEMUXER_MAX_BACK_BYTES else null,
                mpvCacheSecs = if (lowEnd) LOW_END_MPV_CACHE_SECS else null,
                mpvReadaheadSecs = if (lowEnd) LOW_END_MPV_READAHEAD_SECS else null,
            )
        }

        fun current(context: Context): DevicePerformanceProfile {
            cachedProfile?.let { return it }
            val resolved = resolveFromContext(context.applicationContext ?: context)
            cachedProfile = resolved
            return resolved
        }

        private fun resolveFromContext(context: Context): DevicePerformanceProfile {
            val am = try {
                context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            } catch (_: Exception) {
                null
            }
            val isLowRam = try {
                am?.isLowRamDevice == true
            } catch (_: Exception) {
                false
            }
            val totalRamMb = try {
                if (am != null) {
                    val info = ActivityManager.MemoryInfo()
                    am.getMemoryInfo(info)
                    if (info.totalMem > 0L) info.totalMem / (1024L * 1024L) else 0L
                } else {
                    0L
                }
            } catch (_: Exception) {
                0L
            }
            val memoryClassMb = try {
                am?.memoryClass ?: 0
            } catch (_: Exception) {
                0
            }
            val maxHeapKb = (Runtime.getRuntime().maxMemory() / 1024L)
                .coerceIn(32L * 1024L, Int.MAX_VALUE.toLong())
                .toInt()
            val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            return fromMetrics(
                isLowRamDevice = isLowRam,
                totalRamMb = totalRamMb,
                memoryClassMb = memoryClassMb,
                maxHeapKb = maxHeapKb,
                sdkInt = Build.VERSION.SDK_INT,
                cpuCores = cpuCores,
            )
        }
    }
}
