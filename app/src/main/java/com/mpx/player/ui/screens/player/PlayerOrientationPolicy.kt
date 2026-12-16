package com.mpx.player.ui.screens.player

import android.content.pm.ActivityInfo
import android.view.Surface
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.MusicAudioOrientation

/** Coarse physical device orientation derived from accelerometer/orientation sensor degrees. */
enum class PhysicalDeviceOrientation {
    PORTRAIT,
    LANDSCAPE,
}

/**
 * Tracks physical device rotation transitions for Adaptive Rotation (`autoScreenRotation = true`).
 *
 * While physical orientation is genuinely unknown (`lastPhysical == null`),
 * [followedOrientation] remains `null` so callers keep the current orientation instead of
 * guessing. Once physical orientation is known (from initial display-rotation seeding or a
 * sensor reading), any [PhysicalDeviceOrientation.PORTRAIT] or
 * [PhysicalDeviceOrientation.LANDSCAPE] reading is followed immediately on wide videos without
 * requiring a landscape detour. Portrait videos stay portrait unless manually toggled via the
 * rotation button.
 */
internal class AdaptiveOrientationTracker {
    var hasObservedLandscape: Boolean = false
        private set

    var followedOrientation: PhysicalDeviceOrientation? = null
        private set

    private var currentVideoIsLandscape: Boolean? = null
    private var lastPhysical: PhysicalDeviceOrientation? = null

    val hasKnownPhysical: Boolean
        get() = lastPhysical != null

    fun reset() {
        hasObservedLandscape = false
        followedOrientation = null
        currentVideoIsLandscape = null
        lastPhysical = null
    }

    /**
     * Updates the tracker when the active video's natural aspect becomes known or changes
     * between portrait and landscape (e.g., playlist item change).
     */
    fun onVideoAspectChanged(videoAspect: Double?) {
        if (videoAspect == null || !videoAspect.isFinite() || videoAspect <= 0.0) return
        val isLandscapeVideo = videoAspect > 1.0
        if (currentVideoIsLandscape != isLandscapeVideo) {
            currentVideoIsLandscape = isLandscapeVideo
            val physical = lastPhysical
            if (physical != null) {
                if (isLandscapeVideo && physical == PhysicalDeviceOrientation.LANDSCAPE) {
                    hasObservedLandscape = true
                }
                followedOrientation = physical
            } else {
                hasObservedLandscape = false
                followedOrientation = null
            }
        }
    }

    /**
     * Ensures [followedOrientation] reflects [lastPhysical] if physical orientation was
     * observed while Adaptive Rotation was off and Adaptive Rotation is later enabled.
     */
    fun syncFollowedOrientationIfKnown() {
        if (followedOrientation == null && lastPhysical != null) {
            followedOrientation = lastPhysical
        }
    }

    /**
     * Records a stable physical orientation reading.
     *
     * Returns `true` when an active manual rotation-button override should be cleared
     * because the user physically rotated the device into a different orientation under
     * Adaptive Rotation, or because the stable reading contradicts the manual override.
     */
    fun onPhysicalOrientation(
        physical: PhysicalDeviceOrientation,
        autoScreenRotation: Boolean,
        videoIsLandscape: Boolean,
        hasManualOverride: Boolean,
        manualOrientation: Int? = null,
        systemAutoRotateEnabled: Boolean = true,
    ): Boolean {
        if (!systemAutoRotateEnabled) {
            return false
        }
        val previousPhysical = lastPhysical
        lastPhysical = physical
        if (!autoScreenRotation) {
            return false
        }
        val transitioned = previousPhysical != null && previousPhysical != physical
        val manualPhysical = manualOrientation?.let {
            when {
                PlayerOrientationPolicy.isLandscapeConstant(it) -> PhysicalDeviceOrientation.LANDSCAPE
                PlayerOrientationPolicy.isPortraitConstant(it) -> PhysicalDeviceOrientation.PORTRAIT
                else -> null
            }
        }
        val contradictsManual = manualPhysical != null && manualPhysical != physical

        if (physical == PhysicalDeviceOrientation.LANDSCAPE) {
            hasObservedLandscape = true
        }

        if (hasManualOverride) {
            if (transitioned || contradictsManual) {
                followedOrientation = physical
                return true
            }
            if (followedOrientation == null) {
                followedOrientation = physical
            }
            return false
        }

        followedOrientation = physical
        return false
    }
}

/**
 * Single source of truth for player `requestedOrientation` decisions.
 *
 * Orientation is resolved once from this policy and applied only when the target
 * differs from the Activity's current `requestedOrientation` (redundant writes
 * trigger extra window relayouts). When video geometry is not yet known in Video
 * (Adaptive Rotation) mode, this policy returns `null` so the caller preserves the
 * current orientation instead of guessing.
 */
object PlayerOrientationPolicy {
    private const val FIXED_LANDSCAPE = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    private const val FIXED_PORTRAIT = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    private const val SENSOR_LANDSCAPE = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    private const val SENSOR_PORTRAIT = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT

    /**
     * Temporary orientation chosen via the player's rotation button.
     * Overrides preference/aspect until fresh media launch or physical device rotation
     * in Adaptive Rotation mode, without modifying persisted [AppSettings].
     */
    @Volatile
    var manualOrientation: Int? = null

    /**
     * Remembers the live session's display aspect so re-entering from MiniPlayer
     * or the notification can open directly in the matching orientation before
     * `super.onCreate()`.
     */
    @Volatile
    private var lastVideoAspect: Pair<String, Double>? = null

    fun clearManualOverrideForFreshLaunch() {
        manualOrientation = null
    }

    fun rememberVideoAspect(mediaId: String?, aspect: Double?) {
        if (mediaId.isNullOrBlank() || aspect == null || !aspect.isFinite() || aspect <= 0.0) return
        lastVideoAspect = mediaId to aspect
    }

    fun rememberedVideoAspect(mediaId: String?): Double? =
        lastVideoAspect?.takeIf { !mediaId.isNullOrBlank() && it.first == mediaId }?.second

    fun clearSessionState() {
        manualOrientation = null
        lastVideoAspect = null
    }

    /**
     * Maps sensor rotation [degrees] (0..359, or -1 for unknown/flat) into a
     * [PhysicalDeviceOrientation] using a 30-degree deadzone around 45-degree
     * diagonals to avoid flicker.
     */
    fun physicalOrientationFromDegrees(degrees: Int): PhysicalDeviceOrientation? {
        if (degrees < 0) return null
        val normalized = degrees % 360
        return when {
            normalized <= 35 || normalized >= 325 -> PhysicalDeviceOrientation.PORTRAIT
            normalized in 55..125 || normalized in 235..305 -> PhysicalDeviceOrientation.LANDSCAPE
            else -> null
        }
    }

    /**
     * Maps a `Surface.ROTATION_*` display rotation constant into a coarse
     * [PhysicalDeviceOrientation] for natural-portrait devices (`ROTATION_0`/`180` = portrait,
     * `ROTATION_90`/`270` = landscape), or `null` when unrecognized.
     */
    fun physicalOrientationFromDisplayRotation(rotation: Int): PhysicalDeviceOrientation? =
        when (rotation) {
            Surface.ROTATION_0, Surface.ROTATION_180 -> PhysicalDeviceOrientation.PORTRAIT
            Surface.ROTATION_90, Surface.ROTATION_270 -> PhysicalDeviceOrientation.LANDSCAPE
            else -> null
        }

    /**
     * Computes display aspect ratio from raw coded [width]/[height] and container
     * [rotationDegrees] (0/90/180/270), or `null` when dimensions are unusable.
     */
    fun aspectFromSourceGeometry(
        width: Int,
        height: Int,
        rotationDegrees: Int = 0,
    ): Double? {
        if (width <= 0 || height <= 0) return null
        val normalized = ((rotationDegrees % 360) + 360) % 360
        val quarterTurned = normalized == 90 || normalized == 270
        return if (quarterTurned) {
            height.toDouble() / width.toDouble()
        } else {
            width.toDouble() / height.toDouble()
        }
    }

    /**
     * Maps display aspect ratio to the target `ActivityInfo.SCREEN_ORIENTATION_*` constant.
     *
     * When [systemAutoRotateEnabled] is `true`, wide videos (`aspect > 1.0`) are explicitly
     * driven by [sensorOrientation] (`SENSOR_PORTRAIT` / `SENSOR_LANDSCAPE`) so returning to
     * upright always issues a portrait request rather than relying on `SCREEN_ORIENTATION_SENSOR`,
     * and portrait/square videos (`aspect <= 1.0`) stay in `SENSOR_PORTRAIT`.
     * When [systemAutoRotateEnabled] is `false` (system rotation lock is on), fixed `PORTRAIT` /
     * `LANDSCAPE` constants are returned so physical device rotation never rotates the window.
     */
    fun orientationForAspect(
        aspect: Double?,
        sensorOrientation: PhysicalDeviceOrientation? = null,
        systemAutoRotateEnabled: Boolean = true,
    ): Int? {
        if (aspect == null || !aspect.isFinite() || aspect <= 0.0) return null
        if (!systemAutoRotateEnabled) {
            return if (aspect > 1.0) {
                when (sensorOrientation) {
                    PhysicalDeviceOrientation.PORTRAIT -> FIXED_PORTRAIT
                    PhysicalDeviceOrientation.LANDSCAPE -> FIXED_LANDSCAPE
                    null -> null
                }
            } else {
                FIXED_PORTRAIT
            }
        }
        return if (aspect > 1.0) {
            when (sensorOrientation) {
                PhysicalDeviceOrientation.PORTRAIT -> SENSOR_PORTRAIT
                PhysicalDeviceOrientation.LANDSCAPE -> SENSOR_LANDSCAPE
                null -> null
            }
        } else {
            SENSOR_PORTRAIT
        }
    }

    fun forSourceGeometry(
        width: Int,
        height: Int,
        rotationDegrees: Int = 0,
        sensorOrientation: PhysicalDeviceOrientation? = null,
        systemAutoRotateEnabled: Boolean = true,
    ): Int? = orientationForAspect(
        aspect = aspectFromSourceGeometry(width, height, rotationDegrees),
        sensorOrientation = sensorOrientation,
        systemAutoRotateEnabled = systemAutoRotateEnabled,
    )

    /**
     * Resolves the target `ActivityInfo.SCREEN_ORIENTATION_*` constant, or `null`
     * when Video mode needs geometry that is not yet available (keep current).
     */
    fun resolveTargetOrientation(
        settings: AppSettings,
        isTv: Boolean,
        isInMultiWindow: Boolean = false,
        isAudio: Boolean = false,
        manualOverride: Int? = manualOrientation,
        sensorOrientation: PhysicalDeviceOrientation? = null,
        systemAutoRotateEnabled: Boolean = true,
        aspectProvider: () -> Double?,
    ): Int? = when {
        isTv || isInMultiWindow -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        isAudio -> when (MusicAudioOrientation.fromId(settings.musicAudioOrientation)) {
            MusicAudioOrientation.PORTRAIT -> FIXED_PORTRAIT
            MusicAudioOrientation.LANDSCAPE -> FIXED_LANDSCAPE
            MusicAudioOrientation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        manualOverride != null -> normalizeForLockState(
            orientation = manualOverride,
            allowSensor = settings.autoScreenRotation && systemAutoRotateEnabled,
        )
        settings.autoScreenRotation -> orientationForAspect(
            aspect = aspectProvider(),
            sensorOrientation = sensorOrientation,
            systemAutoRotateEnabled = systemAutoRotateEnabled,
        )
        else -> fixedPreferenceOrientation(
            rawPreference = settings.screenOrientation,
            systemAutoRotateEnabled = systemAutoRotateEnabled,
        )
    }

    private fun normalizeForLockState(orientation: Int, allowSensor: Boolean): Int {
        if (allowSensor) return orientation
        return when {
            isLandscapeConstant(orientation) -> FIXED_LANDSCAPE
            isPortraitConstant(orientation) -> FIXED_PORTRAIT
            orientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR -> FIXED_PORTRAIT
            else -> orientation
        }
    }

    private fun fixedPreferenceOrientation(
        rawPreference: String,
        systemAutoRotateEnabled: Boolean = true,
    ): Int =
        when (rawPreference.lowercase()) {
            "free", "sensor" -> if (systemAutoRotateEnabled) ActivityInfo.SCREEN_ORIENTATION_SENSOR else FIXED_PORTRAIT
            "sensor_landscape", "landscape" -> FIXED_LANDSCAPE
            "sensor_portrait", "portrait" -> FIXED_PORTRAIT
            "reverse_landscape" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            "reverse_portrait" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
            else -> FIXED_PORTRAIT
        }

    fun resolveIsLandscape(
        manualOverride: Int? = manualOrientation,
        settings: AppSettings,
        isTv: Boolean,
        knownVideoAspect: Double?,
        currentWindowIsLandscape: Boolean = false,
        sensorOrientation: PhysicalDeviceOrientation? = null,
    ): Boolean = when {
        isTv -> true
        manualOverride != null -> isLandscapeConstant(manualOverride)
        settings.autoScreenRotation -> {
            if (knownVideoAspect != null && knownVideoAspect.isFinite() && knownVideoAspect > 0.0) {
                when {
                    knownVideoAspect <= 1.0 -> false
                    sensorOrientation == PhysicalDeviceOrientation.LANDSCAPE -> true
                    sensorOrientation == PhysicalDeviceOrientation.PORTRAIT -> false
                    else -> currentWindowIsLandscape
                }
            } else {
                currentWindowIsLandscape
            }
        }
        settings.screenOrientation.equals("free", ignoreCase = true) -> currentWindowIsLandscape
        else -> settings.screenOrientation.contains("landscape", ignoreCase = true)
    }

    fun toggledOrientationFrom(
        currentIsLandscape: Boolean,
        allowSensor: Boolean = false,
    ): Int = if (allowSensor) {
        if (currentIsLandscape) SENSOR_PORTRAIT else SENSOR_LANDSCAPE
    } else {
        if (currentIsLandscape) FIXED_PORTRAIT else FIXED_LANDSCAPE
    }

    fun isLandscapeConstant(orientation: Int): Boolean =
        orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE ||
            orientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE ||
            orientation == ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE ||
            orientation == ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE

    fun isPortraitConstant(orientation: Int): Boolean =
        orientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT ||
            orientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT ||
            orientation == ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT ||
            orientation == ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
}
