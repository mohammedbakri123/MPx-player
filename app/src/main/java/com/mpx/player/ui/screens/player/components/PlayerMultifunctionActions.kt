package com.mpx.player.ui.screens.player.components

import android.content.Context
import android.widget.Toast
import com.mpx.player.R
import com.mpx.player.playback.AudioTrackInfo
import com.mpx.player.playback.PlaybackController
import com.mpx.player.ui.screens.player.state.formatMultiplier
import kotlin.math.abs

/** Quick-cycle speed presets triggered by double-tapping the speed button (issue #666). */
internal val SPEED_QUICK_CYCLE_PRESETS = listOf(1.25f, 1.5f, 1.75f)

/** Speed value restored by long-pressing (holding) the speed button (issue #666). */
internal const val SPEED_QUICK_RESET_VALUE = 1.0f

private const val SPEED_MATCH_EPSILON = 0.01f

/**
 * Returns the next playback speed in [SPEED_QUICK_CYCLE_PRESETS]:
 * 1.25× → 1.5× → 1.75× → 1.25×. Any speed outside the cycle (such as 1.0× or
 * a custom slider value) enters at the first preset (1.25×).
 */
internal fun nextQuickSpeed(currentSpeed: Float): Float {
    val currentIndex = SPEED_QUICK_CYCLE_PRESETS.indexOfFirst {
        abs(currentSpeed - it) < SPEED_MATCH_EPSILON
    }
    return SPEED_QUICK_CYCLE_PRESETS[(currentIndex + 1) % SPEED_QUICK_CYCLE_PRESETS.size]
}

/**
 * Returns the next audio track when cycling via double-tap on the audio button,
 * wrapping around to the first track after the last. Returns null when no discrete
 * audio tracks are available.
 */
internal fun nextAudioTrack(audioTracks: List<AudioTrackInfo>): AudioTrackInfo? {
    if (audioTracks.isEmpty()) return null
    val selectedIndex = audioTracks.indexOfFirst { it.isSelected }
    val nextIndex = if (selectedIndex < 0) 0 else (selectedIndex + 1) % audioTracks.size
    return audioTracks[nextIndex]
}

/**
 * Returns the default audio track to restore on long-press (hold) of the audio button:
 * prefers the first track flagged [AudioTrackInfo.isDefault], falling back to the first
 * track in container order. Returns null when no discrete audio tracks are available.
 */
internal fun defaultAudioTrack(audioTracks: List<AudioTrackInfo>): AudioTrackInfo? {
    if (audioTracks.isEmpty()) return null
    return audioTracks.firstOrNull { it.isDefault } ?: audioTracks.first()
}

internal fun cycleQuickSpeed(
    context: Context,
    currentSpeed: Float,
    playbackController: PlaybackController,
) {
    val next = nextQuickSpeed(currentSpeed)
    playbackController.setSpeed(next)
    Toast.makeText(
        context,
        context.getString(R.string.player_menu_speed, formatMultiplier(next)),
        Toast.LENGTH_SHORT,
    ).show()
}

internal fun resetQuickSpeed(
    context: Context,
    playbackController: PlaybackController,
) {
    playbackController.setSpeed(SPEED_QUICK_RESET_VALUE)
    Toast.makeText(
        context,
        context.getString(R.string.player_menu_speed, formatMultiplier(SPEED_QUICK_RESET_VALUE)),
        Toast.LENGTH_SHORT,
    ).show()
}

internal fun cycleAudioTrack(
    context: Context,
    audioTracks: List<AudioTrackInfo>,
    playbackController: PlaybackController,
) {
    val next = nextAudioTrack(audioTracks)
    if (next == null) {
        Toast.makeText(
            context,
            context.getString(R.string.player_audio_no_tracks),
            Toast.LENGTH_SHORT,
        ).show()
        return
    }
    if (!next.isSelected) {
        playbackController.selectAudioTrack(next.groupIndex, next.trackIndex)
    }
    Toast.makeText(
        context,
        context.getString(R.string.player_toast_audio_track, next.label),
        Toast.LENGTH_SHORT,
    ).show()
}

internal fun resetAudioTrackToDefault(
    context: Context,
    audioTracks: List<AudioTrackInfo>,
    playbackController: PlaybackController,
) {
    val target = defaultAudioTrack(audioTracks)
    if (target == null) {
        Toast.makeText(
            context,
            context.getString(R.string.player_audio_no_tracks),
            Toast.LENGTH_SHORT,
        ).show()
        return
    }
    if (!target.isSelected) {
        playbackController.selectAudioTrack(target.groupIndex, target.trackIndex)
    }
    Toast.makeText(
        context,
        context.getString(R.string.player_toast_audio_track, target.label),
        Toast.LENGTH_SHORT,
    ).show()
}
