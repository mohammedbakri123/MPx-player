package com.mpx.player.ui.screens.player

import android.content.pm.ActivityInfo
import com.mpx.player.domain.settings.AppSettings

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
    private const val SENSOR_LANDSCAPE = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    private const val SENSOR_PORTRAIT = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT

    /**
     * Temporary orientation chosen via the player's rotation button.
     * Overrides preference/aspect for the remainder of the session (including
     * queue changes and MiniPlayer/notification re-entry) until the next fresh
     * media launch, without modifying persisted [AppSettings].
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
     * Maps display aspect ratio to `SENSOR_LANDSCAPE` (aspect > 1.0) or
     * `SENSOR_PORTRAIT` (aspect <= 1.0). Returns `null` when aspect is unknown.
     */
    fun orientationForAspect(aspect: Double?): Int? {
        if (aspect == null || !aspect.isFinite() || aspect <= 0.0) return null
        return if (aspect > 1.0) SENSOR_LANDSCAPE else SENSOR_PORTRAIT
    }

    fun forSourceGeometry(
        width: Int,
        height: Int,
        rotationDegrees: Int = 0,
    ): Int? = orientationForAspect(aspectFromSourceGeometry(width, height, rotationDegrees))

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
        aspectProvider: () -> Double?,
    ): Int? = when {
        isTv || isInMultiWindow || isAudio -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        manualOverride != null -> manualOverride
        settings.autoScreenRotation -> orientationForAspect(aspectProvider())
        else -> fixedPreferenceOrientation(settings.screenOrientation)
    }

    private fun fixedPreferenceOrientation(rawPreference: String): Int =
        when (rawPreference.lowercase()) {
            "free", "sensor" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
            "sensor_landscape" -> SENSOR_LANDSCAPE
            "sensor_portrait" -> SENSOR_PORTRAIT
            "reverse_landscape" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            "reverse_portrait" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
            "landscape" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

    fun resolveIsLandscape(
        manualOverride: Int? = manualOrientation,
        settings: AppSettings,
        isTv: Boolean,
        knownVideoAspect: Double?,
        currentWindowIsLandscape: Boolean = false,
    ): Boolean = when {
        isTv -> true
        manualOverride != null -> isLandscapeConstant(manualOverride)
        settings.autoScreenRotation -> {
            if (knownVideoAspect != null && knownVideoAspect.isFinite() && knownVideoAspect > 0.0) {
                knownVideoAspect > 1.0
            } else {
                currentWindowIsLandscape
            }
        }
        settings.screenOrientation.equals("free", ignoreCase = true) -> currentWindowIsLandscape
        else -> settings.screenOrientation.contains("landscape", ignoreCase = true)
    }

    fun toggledOrientationFrom(currentIsLandscape: Boolean): Int =
        if (currentIsLandscape) SENSOR_PORTRAIT else SENSOR_LANDSCAPE

    fun isLandscapeConstant(orientation: Int): Boolean =
        orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE ||
            orientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE ||
            orientation == ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE ||
            orientation == ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
}
