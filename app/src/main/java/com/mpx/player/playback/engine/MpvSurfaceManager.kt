package com.mpx.player.playback.engine

import android.util.Log
import android.view.Surface

/**
 * Manages native surface attachment, surface sizing, surface loss detection,
 * and video output (VO) recovery (e.g. `vo=null` to `vo=gpu`) under libmpv.
 *
 * Collaborators:
 * - [MpvPort]: abstracted native interface used for surface attachment and property manipulation.
 * - [MpvCoreEngine]: coordinates engine lifecycle and playback events with surface changes.
 *
 * Encapsulates:
 * - [surfaceLock]: synchronization lock for all surface and VO state mutations across threads.
 * - [currentSurface]: the currently attached Android [Surface], null when detached.
 * - [voIsNull]: tracks whether libmpv's VO is currently set or reported as "null" (issue #161).
 *
 * Invariants & VO Restore Rules:
 * - On surface attach: if a load is actively preparing (`willLoad = true`) and `voIsNull = false`,
 *   setting "vo" is skipped because mpv's `loadfile` initializes VO against the attached surface.
 * - If `voIsNull = true`, "vo=gpu" is always restored even when `willLoad = true`, preventing black
 *   screens on surface reattachment.
 * - Surface changes, playback resumptions, and VO loss notifications restore "vo=gpu" whenever
 *   a valid surface is held.
 * - Detaching a surface sets `vo=null` to release native display resources.
 * - All surface and VO transitions are guarded by [surfaceLock] for thread safety between UI
 *   surface callbacks and engine event dispatch threads.
 */
internal class MpvSurfaceManager(
    private val port: MpvPort,
) {
    companion object {
        private const val TAG = "MpvSurfaceManager"
    }

    internal val surfaceLock = Any()

    internal var currentSurface: Surface? = null
        private set

    /**
     * Whether libmpv's "vo" is currently "null" (issue #161).
     * Synchronized under [surfaceLock].
     */
    @Volatile
    internal var voIsNull: Boolean = false

    /**
     * Set in `PlayerActivity.finish()` so late surface callbacks and VO
     * restoration become no-ops during teardown. Reset on the next launch.
     */
    @Volatile
    internal var isExiting: Boolean = false

    /** User-configured video output from mpv.conf (e.g. "gpu" or "gpu-next"). */
    @Volatile
    internal var preferredVo: String = "gpu"

    /** Saved video track ID when video decoding is disabled on surface detach (background power saving). */
    private var savedVidOnDetach: String? = null

    internal val hasSurface: Boolean
        get() = synchronized(surfaceLock) { currentSurface != null }

    /**
     * Attaches [surface] to mpv and ensures VO is restored to "gpu".
     *
     * Reference-pattern alignment (mpv-android's BaseMPVView.surfaceCreated):
     * - When [willLoad] is true and [voIsNull] is false, skips setting "vo" because
     *   loadfile itself initialises VO against the attached surface.
     * - When [voIsNull] is true, restores "vo=gpu" even if [willLoad] is true.
     */
    fun attachSurface(surface: Surface, willLoad: Boolean) {
        if (isExiting) return
        synchronized(surfaceLock) {
            if (isExiting) return
            currentSurface = surface
            try {
                port.attachSurface(surface)
                try {
                    port.setPropertyString("force-window", "yes")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed setting force-window=yes on attach", e)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error attaching surface", e)
            }

            val vidToRestore = savedVidOnDetach
            if (vidToRestore != null) {
                savedVidOnDetach = null
                try {
                    port.setPropertyString("vid", if (willLoad) "auto" else vidToRestore)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed restoring vid=$vidToRestore on attach", e)
                }
            } else if (willLoad) {
                val currentVid = try {
                    port.getPropertyString("vid")
                } catch (_: Exception) {
                    null
                }
                if (currentVid == "no" || currentVid == "false") {
                    try {
                        port.setPropertyString("vid", "auto")
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed restoring vid=auto on attach", e)
                    }
                }
            }

            if (voIsNull) {
                try {
                    port.setPropertyString("vo", preferredVo)
                    voIsNull = false
                } catch (e: Exception) {
                    Log.w(TAG, "Failed restoring vo=gpu on attach", e)
                }
            } else if (willLoad) {
                // A load is about to run: loadfile itself initialises
                // VO against the attached surface; do not touch "vo".
            } else {
                try {
                    port.setPropertyString("vo", preferredVo)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed setting vo=gpu on attach", e)
                }
            }
        }
    }

    /**
     * SYNCHRONOUS detach barrier:
     * Sets vo=null, force-window=no, and detaches the surface before returning so that
     * libmpv terminates its native rendering window handle before surfaceDestroyed returns.
     */
    fun detachSurface(surface: Surface? = null) {
        synchronized(surfaceLock) {
            if (surface != null && currentSurface != null && currentSurface !== surface) {
                return
            }
            currentSurface = null
            voIsNull = true
            try {
                // Stop decoding video frames while no surface is attached (e.g. screen off / background play)
                val activeVid = try {
                    port.getPropertyString("vid")
                } catch (_: Exception) {
                    null
                }
                if (!activeVid.isNullOrBlank() && activeVid != "no" && activeVid != "false") {
                    savedVidOnDetach = activeVid
                    port.setPropertyString("vid", "no")
                }
                port.setPropertyString("vo", "null")
                port.setPropertyString("force-window", "no")
                port.detachSurface()
            } catch (e: Exception) {
                Log.w(TAG, "Error in detachSurface barrier", e)
            }
        }
    }

    /**
     * Prepares audio-only background playback before issuing a surfaceless video `loadfile`
     * (e.g. Next/Previous/EOF auto-advance from MiniPlayer or system notification while
     * no video surface is attached). Ensures libmpv will not attempt VO init against a
     * missing ANativeWindow and arms [savedVidOnDetach] to `"auto"` so [attachSurface]
     * restores the new item's video track when PlayerScreen returns.
     */
    fun prepareBackgroundAudioOnlyForLoad() {
        synchronized(surfaceLock) {
            if (currentSurface != null) return
            voIsNull = true
            savedVidOnDetach = "auto"
            try {
                port.setPropertyString("vid", "no")
                port.setPropertyString("vo", "null")
                port.setPropertyString("force-window", "no")
            } catch (e: Exception) {
                Log.w(TAG, "Failed preparing audio-only background load", e)
            }
        }
    }

    /**
     * Prepares audio-only playback for a video file played inside the music player
     * (`PlayableMedia.playAsAudioOnly == true`). Disables video decoding (`vid=no`)
     * regardless of whether a surface is attached, and nulls VO when surfaceless so
     * libmpv never initializes video output against a missing window.
     */
    fun prepareAudioOnlyVideoForLoad() {
        synchronized(surfaceLock) {
            savedVidOnDetach = "auto"
            try {
                port.setPropertyString("vid", "no")
                if (currentSurface == null) {
                    voIsNull = true
                    port.setPropertyString("vo", "null")
                    port.setPropertyString("force-window", "no")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed preparing audio-only video load", e)
            }
        }
    }

    /**
     * Restores `vid=auto` before loading a normal video item when a previous
     * audio-only load disabled video decoding while a surface is attached.
     */
    fun restoreVidForVideoLoad() {
        synchronized(surfaceLock) {
            if (currentSurface == null) return
            val vidToRestore = savedVidOnDetach
            if (vidToRestore != null) {
                savedVidOnDetach = null
                try {
                    port.setPropertyString("vid", "auto")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed restoring vid=auto (was $vidToRestore) before video load", e)
                }
                return
            }
            val currentVid = try {
                port.getPropertyString("vid")
            } catch (_: Exception) {
                null
            }
            if (currentVid == "no" || currentVid == "false") {
                try {
                    port.setPropertyString("vid", "auto")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed restoring vid=auto (was $currentVid) before video load", e)
                }
            }
        }
    }

    /**
     * Reports surface dimensions to mpv via "android-surface-size" and restores "vo=gpu"
     * if VO was nulled while surface was alive.
     */
    fun onSurfaceChanged(width: Int, height: Int) {
        if (isExiting || width <= 0 || height <= 0) return
        synchronized(surfaceLock) {
            if (isExiting || currentSurface == null) return
            try {
                port.setPropertyString("android-surface-size", "${width}x${height}")
            } catch (e: Exception) {
                Log.w(TAG, "Failed reporting android-surface-size", e)
            }
        }
        restoreVoIfNull("surfaceChanged")
    }

    /**
     * Restores "vo=gpu" if a surface is attached and [voIsNull] is true.
     * Safe to call on time-pos, before loadfile, or during surface change.
     */
    fun restoreVoIfNull(reason: String = ""): Boolean {
        if (isExiting) return false
        synchronized(surfaceLock) {
            if (!isExiting && currentSurface != null && voIsNull) {
                return try {
                    port.setPropertyString("vo", preferredVo)
                    voIsNull = false
                    true
                } catch (e: Exception) {
                    Log.w(TAG, "Failed restoring vo=gpu on $reason", e)
                    false
                }
            }
        }
        return false
    }

    /**
     * Handles "vo" property changes reported by libmpv.
     * When mpv reports "null", sets [voIsNull] and attempts immediate restore if a surface is attached.
     * When mpv reports a live VO, clears [voIsNull].
     */
    fun onVoPropertyChanged() {
        if (isExiting) return
        synchronized(surfaceLock) {
            if (isExiting) return
            val vo = try {
                port.getPropertyString("vo")
            } catch (_: Exception) {
                null
            }
            if (vo == "null") {
                voIsNull = true
                if (currentSurface != null) {
                    try {
                        port.setPropertyString("vo", preferredVo)
                        voIsNull = false
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed restoring vo=gpu on vo change", e)
                    }
                }
            } else if (vo != null) {
                voIsNull = false
            }
        }
    }
}
