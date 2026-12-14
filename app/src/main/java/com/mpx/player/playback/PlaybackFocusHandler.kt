package com.mpx.player.playback

import com.mpx.player.playback.engine.PlayerEngine

/**
 * Coordinates [AudioFocusManager] focus loss/regain, transient ducking,
 * transient pause/resume, and noisy-output pausing for [PlaybackCoordinator].
 */
internal class PlaybackFocusHandler(
    private val audioFocusManager: AudioFocusManager,
    private val engine: PlayerEngine,
    private val stateProvider: () -> PlaybackState,
    private val onPermanentPause: () -> Unit,
) : AudioFocusManager.Listener {

    companion object {
        private const val DUCK_VOLUME_PERCENT = 25
        private const val FULL_VOLUME_PERCENT = 100
    }

    private var pausedForTransientFocus: Boolean = false
    private var duckedForFocus: Boolean = false

    fun requestFocusForPlayback(): Boolean {
        val granted = audioFocusManager.requestAudioFocus()
        if (granted) {
            pausedForTransientFocus = false
        }
        return granted
    }

    fun clearTransientAndAbandon() {
        pausedForTransientFocus = false
        audioFocusManager.abandonAudioFocus()
    }

    fun clearTransientFocusOnly() {
        pausedForTransientFocus = false
    }

    fun release() {
        clearTransientAndAbandon()
        audioFocusManager.setListener(null)
    }

    override fun onAudioFocusLost(isTransient: Boolean, canDuck: Boolean) {
        if (isTransient && canDuck) {
            if (engine.isPlaying || stateProvider().isPreparing) {
                duckedForFocus = true
                engine.setVolume(DUCK_VOLUME_PERCENT)
            }
        } else if (isTransient) {
            if (engine.isPlaying || stateProvider().isPreparing) {
                pausedForTransientFocus = true
                engine.pause()
            }
        } else {
            restoreVolumeIfDucked()
            pausedForTransientFocus = false
            audioFocusManager.abandonAudioFocus()
            onPermanentPause()
        }
    }

    override fun onAudioFocusGained() {
        restoreVolumeIfDucked()
        if (pausedForTransientFocus) {
            pausedForTransientFocus = false
            if (stateProvider().playbackState != PlayerEngine.STATE_ENDED) {
                engine.play()
            }
        }
    }

    override fun onAudioBecomingNoisy() {
        onPermanentPause()
    }

    private fun restoreVolumeIfDucked() {
        if (duckedForFocus) {
            duckedForFocus = false
            engine.setVolume(FULL_VOLUME_PERCENT)
        }
    }
}
