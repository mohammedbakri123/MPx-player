package com.mpx.player.util

import android.app.Activity
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Matches the display refresh rate to the playing video's frame rate on supported
 * Android displays (e.g. 24fps -> 120Hz/48Hz/24Hz, 30fps -> 60Hz/120Hz, 60fps -> 60Hz/120Hz)
 * and cleanly restores the default display mode on exit.
 */
object DisplayRefreshRateHelper {
    private const val TAG = "DisplayRefreshRate"

    fun applyForVideoFps(activity: Activity?, videoFps: Double?) {
        if (activity == null || videoFps == null || videoFps <= 0.0 || !videoFps.isFinite()) return
        val window = activity.window ?: return
        try {
            val display: Display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display ?: return
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay ?: return
            }
            val currentMode = display.mode ?: return
            val sameResModes = display.supportedModes.filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            if (sameResModes.size <= 1) return

            val bestMode = pickBestMode(sameResModes, videoFps.toFloat()) ?: return
            val lp = window.attributes
            if (lp.preferredDisplayModeId != bestMode.modeId) {
                lp.preferredDisplayModeId = bestMode.modeId
                window.attributes = lp
                Log.i(TAG, "Matched refresh rate: video=${"%.2f".format(videoFps)}fps -> ${bestMode.refreshRate}Hz (mode ${bestMode.modeId})")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed applying display refresh rate for $videoFps fps", e)
        }
    }

    fun restoreDefault(activity: Activity?) {
        val window = activity?.window ?: return
        try {
            val lp: WindowManager.LayoutParams = window.attributes
            if (lp.preferredDisplayModeId != 0) {
                lp.preferredDisplayModeId = 0
                window.attributes = lp
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed restoring default display mode", e)
        }
    }

    internal fun pickBestMode(modes: List<Display.Mode>, fps: Float): Display.Mode? {
        if (modes.isEmpty() || fps <= 0f) return null
        // Prefer exact integer multiples (1x, 2x, 3x, 4x, 5x) with smallest error,
        // breaking ties toward smoother higher multiples (e.g. 120Hz for 24fps).
        return modes.minWithOrNull(
            compareBy<Display.Mode> { mode ->
                val ratio = mode.refreshRate / fps
                val nearestInt = ratio.roundToInt().coerceAtLeast(1)
                val relError = abs(ratio - nearestInt) / nearestInt.toFloat()
                if (relError < 0.02f) 0 else 1
            }.thenBy { mode ->
                val ratio = mode.refreshRate / fps
                val nearestInt = ratio.roundToInt().coerceAtLeast(1)
                abs(mode.refreshRate - fps * nearestInt)
            }.thenByDescending { it.refreshRate },
        )
    }
}
