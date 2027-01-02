package com.mpx.player.util

import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DevicePerformanceProfileTest {

    @Test
    fun `modern device is classified as STANDARD with full visual and cache budgets`() {
        val profile = DevicePerformanceProfile.fromMetrics(
            isLowRamDevice = false,
            totalRamMb = 6144L,
            memoryClassMb = 256,
            maxHeapKb = 256 * 1024,
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            cpuCores = 8,
        )

        assertEquals(DevicePerformanceTier.STANDARD, profile.tier)
        assertFalse(profile.isLowEnd)
        assertTrue(profile.supportsLiveBlur)
        assertEquals(32 * 1024, profile.thumbnailCacheSizeKb)
        assertEquals(4, profile.thumbnailDecodeConcurrency)
        assertFalse(profile.useRgb565Thumbnails)
        assertEquals(5, profile.maxBlackFrameProbes)
        assertEquals(1080, profile.musicCoverMaxPx)
        assertEquals(48, profile.seekPreviewCacheEntries)
        assertTrue(profile.prewarmSeekPreview)
        assertEquals(2, profile.visualizerBlobSubdivisions)
        assertEquals(0L, profile.visualizerMinFrameIntervalNs)
        assertNull(profile.mpvDemuxerMaxBytes)
        assertNull(profile.mpvDemuxerMaxBackBytes)
    }

    @Test
    fun `Android Go low-RAM flag classifies device as LOW_END with reduced budgets`() {
        val profile = DevicePerformanceProfile.fromMetrics(
            isLowRamDevice = true,
            totalRamMb = 2048L,
            memoryClassMb = 128,
            maxHeapKb = 128 * 1024,
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            cpuCores = 4,
        )

        assertEquals(DevicePerformanceTier.LOW_END, profile.tier)
        assertTrue(profile.isLowEnd)
        assertFalse(profile.supportsLiveBlur)
        assertEquals(8 * 1024, profile.thumbnailCacheSizeKb)
        assertEquals(2, profile.thumbnailDecodeConcurrency)
        assertTrue(profile.useRgb565Thumbnails)
        assertEquals(2, profile.maxBlackFrameProbes)
        assertEquals(512, profile.musicCoverMaxPx)
        assertEquals(12, profile.seekPreviewCacheEntries)
        assertFalse(profile.prewarmSeekPreview)
        assertEquals(1, profile.visualizerBlobSubdivisions)
        assertEquals(DevicePerformanceProfile.LOW_END_VISUALIZER_FRAME_NS, profile.visualizerMinFrameIntervalNs)
        assertEquals("24MiB", profile.mpvDemuxerMaxBytes)
        assertEquals("8MiB", profile.mpvDemuxerMaxBackBytes)
        assertEquals("30", profile.mpvCacheSecs)
        assertEquals("10", profile.mpvReadaheadSecs)
    }

    @Test
    fun `3GB RAM device or 192MB heap device is classified as LOW_END`() {
        assertEquals(
            DevicePerformanceTier.LOW_END,
            DevicePerformanceProfile.classifyDeviceTier(
                isLowRamDevice = false,
                totalRamMb = 3072L,
                memoryClassMb = 256,
                sdkInt = Build.VERSION_CODES.S,
                cpuCores = 8,
            ),
        )
        assertEquals(
            DevicePerformanceTier.LOW_END,
            DevicePerformanceProfile.classifyDeviceTier(
                isLowRamDevice = false,
                totalRamMb = 4096L,
                memoryClassMb = 192,
                sdkInt = Build.VERSION_CODES.S,
                cpuCores = 8,
            ),
        )
    }

    @Test
    fun `legacy API with quad-core CPU is classified as LOW_END`() {
        assertEquals(
            DevicePerformanceTier.LOW_END,
            DevicePerformanceProfile.classifyDeviceTier(
                isLowRamDevice = false,
                totalRamMb = 4096L,
                memoryClassMb = 256,
                sdkInt = Build.VERSION_CODES.O_MR1,
                cpuCores = 4,
            ),
        )
    }

    @Test
    fun `pre-Android 12 STANDARD device disables live blur while keeping standard cache budgets`() {
        val profile = DevicePerformanceProfile.fromMetrics(
            isLowRamDevice = false,
            totalRamMb = 6144L,
            memoryClassMb = 256,
            maxHeapKb = 256 * 1024,
            sdkInt = Build.VERSION_CODES.R,
            cpuCores = 8,
        )

        assertEquals(DevicePerformanceTier.STANDARD, profile.tier)
        assertFalse(profile.supportsLiveBlur)
        assertEquals(1080, profile.musicCoverMaxPx)
        assertNull(profile.mpvDemuxerMaxBytes)
    }

    @Test
    fun `JVM default stub metrics safely fall back to STANDARD`() {
        assertEquals(
            DevicePerformanceTier.STANDARD,
            DevicePerformanceProfile.classifyDeviceTier(
                isLowRamDevice = false,
                totalRamMb = 0L,
                memoryClassMb = 0,
                sdkInt = 0,
                cpuCores = 8,
            ),
        )
        assertTrue(DevicePerformanceProfile.supportsLiveBlur(DevicePerformanceTier.STANDARD, sdkInt = 0))
    }
}
