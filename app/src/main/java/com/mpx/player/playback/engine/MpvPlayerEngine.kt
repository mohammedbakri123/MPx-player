package com.mpx.player.playback.engine

import android.content.Context
import android.util.Log
import android.view.Surface
import androidx.annotation.VisibleForTesting
import com.mpx.player.data.settings.SharedPrefsAppSettingsRepository
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.playback.AspectRatioMode
import com.mpx.player.playback.AudioSpectrumSnapshot
import com.mpx.player.playback.AudioTrackInfo
import com.mpx.player.playback.MPV_VISUALIZER_METADATA_PROPERTY
import com.mpx.player.playback.parseMpvAstatsMetadata
import com.mpx.player.playback.ChapterInfo
import com.mpx.player.playback.DecoderMode
import com.mpx.player.playback.EnginePlaybackMetrics
import com.mpx.player.playback.MediaInfo
import com.mpx.player.playback.MpvLoadStage
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.SubtitleTrackInfo

/**
 * Exception raised when libmpv encounters an unrecoverable decoding or playback error.
 */
class MpvPlaybackException(
    message: String,
    val codecName: String? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * Native mpv implementation of [PlayerEngine] backed by [MPV] from mpv-android-lib.
 *
 * Phase 4 step 1: this class is now a thin facade over [MpvCoreEngine],
 * which owns the mpv lifecycle, the load/play commands, position/state
 * observation and the decoder fallback chain. Phase 4 step 2 adds
 * [MpvTrackSelection], which owns track listing/switching. Phase 4
 * step 3 adds [MpvSubtitleRenderer], which owns subtitle rendering/
 * confirmation (including [replaceMediaItem], whose body is sub-add +
 * #332 confirmation). Phase 4 step 4 adds [MpvEngineConfig], which
 * owns settings-to-mpv configuration (playback tweaks, hwdec mode,
 * video-zoom conversion). What stays here is presentation:
 * [setAspectRatio]/[setVideoZoom] and the #226 ZOOM state they own
 * (the config class reaches that state only through its narrow
 * [MpvEngineConfig.ZoomState] interface). The [MpvCoreEngine.Host]
 * implementation below is the seam: the core calls back into it at
 * exactly the points the old monolith ran that code.
 *
 * Implements the contract defined in [PlayerEngine]:
 * - Synchronous surface detach barrier (vo=null and detachSurface before surfaceDestroyed returns)
 * - Background audio continuation when vo=null
 * - Progressive decoder fallback chain:
 *   mediacodec (HW) -> mediacodec-copy (HW+) -> hwdec=no (SW) -> hard failure reported as a real error
 * - Active decoder reporting via hwdec-current and video-codec properties
 * - Subtitle rendering with bundled subfont.ttf fallback font for libass and configurable styling overrides
 */
class MpvPlayerEngine internal constructor(
    context: Context,
    initialDecoderMode: DecoderMode = DecoderMode.HW,
    private val settingsRepository: AppSettingsRepository,
    port: MpvPort,
    mainHandler: EngineHandler,
) : PlayerEngine {

    constructor(
        context: Context,
        initialDecoderMode: DecoderMode = DecoderMode.HW,
        settingsRepository: AppSettingsRepository = SharedPrefsAppSettingsRepository(context),
    ) : this(
        context = context,
        initialDecoderMode = initialDecoderMode,
        settingsRepository = settingsRepository,
        port = RealMpvPort(),
        mainHandler = RealEngineHandler(),
    )


    companion object {
        private const val TAG = "MpvPlayerEngine"
    }


    /**
     * Issue #226: the aspect mode currently applied to mpv. The manager
     * owns the UI-facing mode in PlaybackState; the engine tracks it too
     * because ZOOM owns the video-zoom property while it is active (see
     * [setAspectRatio]): applyPlaybackTweaks must not silently overwrite
     * ZOOM's 2x magnification when an unrelated setting changes, and
     * leaving ZOOM must restore the zoom the user had before. Defaults
     * to FIT, matching PlaybackState's default.
     */
    private var currentAspectRatio: AspectRatioMode = AspectRatioMode.FIT


    /**
     * Issue #226: the live mpv video-zoom (log2 scale) that was active
     * when ZOOM was entered, to restore when leaving ZOOM. Captured from
     * the live property so it includes an in-progress pinch that has not
     * been saved to settings yet; updated by any slider/pinch zoom change
     * made while ZOOM is active, so leaving ZOOM restores the newest
     * manual zoom, not a stale pre-ZOOM value. Null while ZOOM is not
     * the active mode.
     */
    private var zoomBeforeAspectZoom: Double? = null


    /**
     * Issue #226: the persisted settings.videoZoom value at the moment
     * ZOOM was entered — the baseline applyPlaybackTweaks compares
     * against to tell a user-driven zoom change (sheet slider / pinch-end
     * save) apart from an unrelated settings change while ZOOM is active.
     * Null while ZOOM is not the active mode.
     */
    private var videoZoomAtAspectZoomEntry: Float? = null


    /**
     * Phase 4 step 4 seam: the narrow [MpvEngineConfig.ZoomState]
     * view of the #226 state above, so the config class can apply
     * playback tweaks without owning the aspect mode. Declared BEFORE
     * `core` on purpose: the core's init applies the saved settings
     * through the Host below, which passes this object to
     * [MpvEngineConfig.applyPlaybackTweaksTo] — it must already exist
     * while `core` is still being assigned. It only delegates to the
     * private vars above, so it is safe to read that early (they are
     * at their FIT / null defaults then).
     */
    private val zoomState: MpvEngineConfig.ZoomState = object : MpvEngineConfig.ZoomState {
        override val isZoomAspectActive: Boolean
            get() = currentAspectRatio == AspectRatioMode.ZOOM
        override var zoomBeforeAspectZoom: Double?
            get() = this@MpvPlayerEngine.zoomBeforeAspectZoom
            set(value) { this@MpvPlayerEngine.zoomBeforeAspectZoom = value }
        override var videoZoomAtAspectZoomEntry: Float?
            get() = this@MpvPlayerEngine.videoZoomAtAspectZoomEntry
            set(value) { this@MpvPlayerEngine.videoZoomAtAspectZoomEntry = value }
    }


    /**
     * Phase 4 step 1 seam: the core engine, with the host callbacks for
     * the concerns still owned here. The callbacks run at exactly the
     * points the old monolith ran the equivalent code.
     *
     * Init-time note: the core calls [MpvCoreEngine.Host.hwdecValueFor]
     * and [MpvCoreEngine.Host.applyPostInitSettings] from its own init
     * block, while this `core` property is still being assigned — so
     * those two callbacks must not read `core` (they use the core passed
     * as an argument, and the pure hwdec mapping). The other callbacks
     * only ever run after construction.
     */
    private val core: MpvCoreEngine = MpvCoreEngine(
        context,
        initialDecoderMode,
        host = object : MpvCoreEngine.Host {
            override fun hwdecValueFor(mode: DecoderMode): String =
                MpvEngineConfig.hwdecValueFor(mode)

            override fun hwdecValueForStage(stage: MpvCoreEngine.DecoderStage): String =
                MpvEngineConfig.hwdecValueForStage(stage)

            override fun applyHwdecForMode(mode: DecoderMode) {
                config.applyHwdecForMode(mode)
            }

            override fun applyPostInitSettings(core: MpvCoreEngine) {
                MpvSubtitleRenderer.applySubtitleSettingsTo(core, core.loadSavedSubtitleSettings())
                MpvEngineConfig.applyPlaybackTweaksTo(core, core.loadSavedSubtitleSettings(), zoomState)
            }

            override fun onLoadStarted() {
                if (this@MpvPlayerEngine::subtitles.isInitialized) subtitles.onLoadStarted()
            }

            override fun onLoadTargetResolved(mediaId: String) {
                if (this@MpvPlayerEngine::subtitles.isInitialized) subtitles.onLoadTargetResolved(mediaId)
            }

            override fun onTrackListChanged() {
                if (this@MpvPlayerEngine::subtitles.isInitialized) subtitles.onTrackListChanged()
            }

            override fun onFileLoaded() {
                if (this@MpvPlayerEngine::subtitles.isInitialized) subtitles.onFileLoaded()
            }

            override fun getCurrentQueue(): List<PlayableMedia> =
                queueProvider()

            override fun getCurrentMediaIndex(): Int =
                indexProvider()

            override fun loadSettings(): AppSettings =
                loadSavedSubtitleSettings()
        },
        port = port,
        mainHandler = mainHandler,
    )

    private var queueProvider: () -> List<PlayableMedia> = { emptyList() }
    private var indexProvider: () -> Int = { -1 }

    override fun setQueueSource(
        queue: () -> List<PlayableMedia>,
        currentIndex: () -> Int,
    ) {
        this.queueProvider = queue
        this.indexProvider = currentIndex
    }


    /**
     * Phase 4 step 2 seam: track listing/switching, with the host
     * callback for the subtitle state that now lives in
     * [MpvSubtitleRenderer] (step 3). The callback runs at exactly
     * the points the old monolith cleared that state; the seam stays
     * because the track class is built before the subtitle class,
     * so it reaches it through the facade. The host only ever runs
     * after construction (a track pick is a user action), so the
     * `::subtitles.isInitialized` guard never fires in practice.
     */
    private val tracks: MpvTrackSelection = MpvTrackSelection(
        core,
        host = object : MpvTrackSelection.Host {
            override fun clearRememberedExternalPick() {
                if (this@MpvPlayerEngine::subtitles.isInitialized) subtitles.clearRememberedExternalPick()
            }
        },
    )


    /**
     * Phase 4 step 3: subtitle rendering. Built after the core
     * and the track class (it needs both). `lateinit` on purpose:
     * the core's init runs while this property is still being
     * assigned, so the Host callbacks above guard every call with
     * `::subtitles.isInitialized` — they can only fire after
     * construction, but the guard keeps a (currently impossible)
     * early event from crashing on an uninitialised field. The
     * init-time subtitle work (applyPostInitSettings) does not
     * touch this instance: it calls the renderer's companion
     * function with the core passed as an argument.
     */
    private lateinit var subtitles: MpvSubtitleRenderer

    /**
     * Phase 4 step 4: engine configuration. Built after the core
     * and the subtitle class. `lateinit` on purpose, same as
     * `subtitles`: the core's init runs while this property is still
     * being assigned, so the Host callbacks above must not touch this
     * instance — the init-time config work
     * (applyPostInitSettings, hwdec values) calls the config
     * companion functions with the core passed as an argument, and
     * [MpvCoreEngine.Host.applyHwdecForMode] only ever runs from
     * `load()`, after construction.
     */
    private lateinit var config: MpvEngineConfig

    init {
        subtitles = MpvSubtitleRenderer(core, tracks)
        config = MpvEngineConfig(core, zoomState)
    }


    private val port: MpvPort get() = core.port

    val decoderMode: DecoderMode
        get() = core.decoderMode

    private val fileLoadedForCurrentItem: Boolean get() = core.fileLoadedForCurrentItem
    private val cachedPositionMs: Long get() = core.cachedPositionMs
    private val cachedIsPlaying: Boolean get() = core.cachedIsPlaying
    private val mpvInitialized: Boolean get() = core.mpvInitialized
    private val isReleased: Boolean get() = core.isReleased

    private fun setRuntimeProperty(key: String, value: String) =
        core.setRuntimeProperty(key, value)


    private fun loadSavedSubtitleSettings(): AppSettings = settingsRepository.load()


    /**
     * Applies the subtitle style options (issue #75) to a running mpv instance.
     * All sub-* options used here are runtime-changeable in mpv, so this is
     * safe to call whenever settings change mid-playback — but only through
     * the property API, since setOptionString is pre-init only. No-op before
     * init or after release.
     */
    fun applySubtitleSettings(settings: AppSettings) {
        subtitles.applySubtitleSettings(settings)
    }

    /**
     * Applies audio delay + video zoom (issue #153, Playback sheet) to a
     * running mpv instance. Both are runtime-changeable mpv properties, so
     * this is safe to call whenever settings change mid-playback — same
     * pattern as [applySubtitleSettings]. No-op before init or after release.
     * Owned by [MpvEngineConfig] (Phase 4 step 4); this is the facade
     * delegation the coordinator calls.
     */
    override fun applyPlaybackTweaks(settings: AppSettings) {
        config.applyPlaybackTweaks(settings)
    }

    override fun setAudioVisualizerEnabled(enabled: Boolean) {
        config.setAudioVisualizerEnabled(enabled, settingsRepository.load())
    }

    override fun readAudioSpectrum(): AudioSpectrumSnapshot {
        if (!mpvInitialized || isReleased || !cachedIsPlaying || !config.isAudioVisualizerEnabled) {
            return AudioSpectrumSnapshot.SILENT
        }
        val raw = try {
            port.getPropertyString(MPV_VISUALIZER_METADATA_PROPERTY)
        } catch (_: Exception) {
            null
        }
        return parseMpvAstatsMetadata(raw)
    }

    /**
     * Live video-zoom for the pinch gesture (#172): same log2 conversion
     * as [applyPlaybackTweaks], without persisting — the caller saves the
     * final zoom to settings when the gesture ends.
     */
    override fun setVideoZoom(zoom: Float) {
        if (!mpvInitialized || isReleased) return
        try {
            setRuntimeProperty("video-zoom", MpvEngineConfig.mpvVideoZoom(zoom).toString())
            // Issue #226: a pinch while ZOOM is active moves the zoom the
            // user will get back when leaving ZOOM — the preset must not
            // resurrect the pre-ZOOM value over a newer manual zoom. (The
            // pinch-end save flows through applyPlaybackTweaks and updates
            // the same restore point; this keeps it correct even if the
            // gesture ends without a save.)
            if (currentAspectRatio == AspectRatioMode.ZOOM) {
                zoomBeforeAspectZoom = MpvEngineConfig.mpvVideoZoom(zoom)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed setting video zoom in MPV", e)
        }
    }

    override fun setSubtitleMarginY(margin: Int) {
        if (!mpvInitialized || isReleased) return
        try {
            setRuntimeProperty("sub-margin-y", margin.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Failed setting sub-margin-y in MPV", e)
        }
    }


    /**
     * Issue #226: the six UI modes used to collapse to four engine states
     * — FILL and ZOOM both set panscan=1.0, FIT and ORIGINAL both set
     * panscan=0.0 — so picking ZOOM after FILL changed nothing on screen
     * and 100% just fitted like FIT. Now every mode has a distinct state:
     * ZOOM magnifies 2x beyond FILL via video-zoom (and owns that property
     * while active — see applyPlaybackTweaks), and ORIGINAL is a true 1:1
     * native size via video-unscaled. Every branch sets video-unscaled
     * explicitly, so leaving ORIGINAL re-enables scaling.
     */
    override fun setAspectRatio(mode: AspectRatioMode) {
        if (!mpvInitialized || isReleased) return
        try {
            val wasZoom = currentAspectRatio == AspectRatioMode.ZOOM
            if (mode == AspectRatioMode.ZOOM && !wasZoom) {
                // Entering ZOOM: capture the live zoom so leaving ZOOM
                // restores exactly what the user had — including an
                // in-progress pinch that has not been saved to settings
                // yet. Re-tapping ZOOM while already in it must not
                // re-capture (the live value is the preset by then).
                val savedZoom = loadSavedSubtitleSettings().videoZoom
                zoomBeforeAspectZoom = try {
                    port.getPropertyDouble("video-zoom")
                } catch (_: Exception) {
                    null
                } ?: MpvEngineConfig.mpvVideoZoom(savedZoom)
                videoZoomAtAspectZoomEntry = savedZoom
            }
            if (wasZoom && mode != AspectRatioMode.ZOOM) {
                // Leaving ZOOM: give the zoom back. The restore value
                // tracks any slider/pinch adjustment made while ZOOM was
                // active, so the newest manual zoom wins.
                zoomBeforeAspectZoom?.let { setRuntimeProperty("video-zoom", it.toString()) }
                zoomBeforeAspectZoom = null
                videoZoomAtAspectZoomEntry = null
            }
            currentAspectRatio = mode
            val profile = aspectRatioProfileFor(mode)
            port.setPropertyString("video-aspect-override", profile.aspectOverride)
            port.setPropertyDouble("panscan", profile.panscan)
            port.setPropertyString("video-unscaled", profile.videoUnscaled)
            profile.videoZoomLinear?.let { zoom ->
                setRuntimeProperty("video-zoom", MpvEngineConfig.mpvVideoZoom(zoom).toString())
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed setting aspect ratio $mode in MPV", e)
        }
    }


    override fun selectTrack(type: TrackType, id: String?) {
        if (type == TrackType.SUBTITLE && isSubtitleSelectionId(id)) {
            subtitles.reapplySubtitleSettings()
        }
        tracks.selectTrack(type, id)
    }


    override fun selectAudioTrack(groupIndex: Int, trackIndex: Int) =
        tracks.selectAudioTrack(groupIndex, trackIndex)


    override fun selectSubtitleTrack(groupIndex: Int?, trackIndex: Int?) {
        if (groupIndex != null && trackIndex != null) {
            subtitles.reapplySubtitleSettings()
        }
        tracks.selectSubtitleTrack(groupIndex, trackIndex)
    }

    override fun selectSecondarySubtitleTrack(groupIndex: Int?, trackIndex: Int?) {
        if (groupIndex != null && trackIndex != null) {
            subtitles.reapplySubtitleSettings()
        }
        tracks.selectSecondarySubtitleTrack(groupIndex, trackIndex)
    }

    private fun isSubtitleSelectionId(id: String?): Boolean {
        if (id.isNullOrBlank() || id == "-1") return false
        val parts = id.split(":")
        return if (parts.size == 2) {
            parts[0].toIntOrNull() != null && parts[1].toIntOrNull() != null
        } else {
            val trackIdx = id.toIntOrNull()
            trackIdx != null && trackIdx >= 0
        }
    }

    override fun getSecondarySubtitleTrackId(): Int? =
        tracks.getSecondarySubtitleTrackId()


    override fun replaceMediaItem(index: Int, media: PlayableMedia): ReplaceMediaItemResult =
        subtitles.replaceMediaItem(index, media)


    override fun setSurfaceExiting(exiting: Boolean) = core.setSurfaceExiting(exiting)

    override fun silenceForExit() = core.silenceForExit()

    override fun prepareAsyncStop(): Long {
        subtitles.cleanupForStopOrRelease()
        return core.prepareAsyncStop()
    }

    override fun executeAsyncStop(expectedGeneration: Long) = core.executeAsyncStop(expectedGeneration)

    override fun stop() {
        // Issue #332: subtitle cleanup first (pending-subtitle fds,
        // pin/remembered/confirmation), then the core stop — same order
        // as the old monolith.
        subtitles.cleanupForStopOrRelease()
        core.stop()
    }

    /**
     * Releases all player resources.
     *
     * **Test-only lifecycle method (D-11).**
     * Intentionally process-lifetime in production; retained for test fixtures.
     */
    @VisibleForTesting
    override fun release() {
        // Issue #332: same as stop() — subtitle cleanup first, then
        // the core release.
        subtitles.cleanupForStopOrRelease()
        core.release()
    }

    override fun setDecoderMode(mode: DecoderMode) {
        if (decoderMode == mode) return
        // Issue #212: a deferred fallback reload must not override the
        // user's explicit choice.
        core.fallbackHwdecStage = null
        core.fallbackReloadPending = false
        config.applyHwdecForMode(mode)
        // A live hwdec property change only affects the NEXT decoder init, so
        // the current stream would keep its old decoder and the pill would go
        // stale. MX restarts playback with the newly chosen decoder — do the
        // same: reload the current item at its position. No-op before any load.
        // Issue #224: resume only if it was playing — a paused file stays
        // paused (mirrors reloadForDecoderFallback, which never had this bug).
        val queue = core.getCurrentQueue()
        val index = core.getCurrentMediaIndex()
        if (mpvInitialized && !isReleased && fileLoadedForCurrentItem && queue.isNotEmpty() && index in queue.indices) {
            val wasPlaying = cachedIsPlaying
            val pos = cachedPositionMs
            load(queue, index, pos)
            if (wasPlaying) play()
        }
    }


    override fun setListener(listener: PlayerEngine.Listener?) = core.setListener(listener)

    override fun attachSurface(surface: Surface) = core.attachSurface(surface)

    override fun onSurfaceChanged(width: Int, height: Int) = core.onSurfaceChanged(width, height)

    override fun detachSurface() = core.detachSurface()
    override fun detachSurface(surface: Surface) = core.detachSurface(surface)

    override fun load(media: PlayableMedia, resumeMs: Long) = core.load(media, resumeMs)

    override fun load(items: List<PlayableMedia>, startIndex: Int, resumeMs: Long) =
        core.load(items, startIndex, resumeMs)

    override fun play() = core.play()

    override fun pause() = core.pause()

    override fun seekTo(positionMs: Long) = core.seekTo(positionMs)

    override fun seekPreviewTo(positionMs: Long) = core.seekPreviewTo(positionMs)

    override fun seekTo(index: Int, positionMs: Long) = core.seekTo(index, positionMs)

    override fun setSpeed(speed: Float) = core.setSpeed(speed)
    override fun setVolume(percent: Int) = core.setVolume(percent)
    override fun setVideoPan(panX: Float, panY: Float) = core.setVideoPan(panX, panY)
    override fun resetVideoPan() = core.setVideoPan(0f, 0f)
    override fun setAbLoop(aMs: Long?, bMs: Long?) = core.setAbLoop(aMs, bMs)
    override fun frameStep() = core.frameStep()
    override fun frameBackStep() = core.frameBackStep()
    override fun takeScreenshot(filePath: String): Boolean = core.takeScreenshot(filePath)
    override fun getVideoFps(): Double? = core.getVideoFps()
    override fun applyMpvConf(confText: String) = core.applyMpvConf(confText)

    override fun getLoadStage(): MpvLoadStage? = core.getLoadStage()

    override fun getPlaybackMetrics(): EnginePlaybackMetrics? = core.getPlaybackMetrics()

    override val currentPosition: Long
        get() = core.currentPosition

    override val videoWidth: Int
        get() = core.videoWidth

    override val videoHeight: Int
        get() = core.videoHeight

    override val duration: Long
        get() = core.duration

    override val bufferedPosition: Long
        get() = core.bufferedPosition

    override val isPlaying: Boolean
        get() = core.isPlaying

    override val playbackState: Int
        get() = core.playbackState

    override val currentMediaItemIndex: Int
        get() = core.currentMediaItemIndex

    override val hasNextMediaItem: Boolean
        get() = core.hasNextMediaItem

    override val hasPreviousMediaItem: Boolean
        get() = core.hasPreviousMediaItem

    override fun seekToNextMediaItem() = core.seekToNextMediaItem()

    override fun seekToPreviousMediaItem() = core.seekToPreviousMediaItem()


    override fun getAudioTracks(): List<AudioTrackInfo> = tracks.getAudioTracks()


    override fun getSubtitleTracks(): List<SubtitleTrackInfo> = tracks.getSubtitleTracks()

    override fun hasVideoTrack(): Boolean = tracks.hasVideoTrack()

    override fun getChapters(): List<ChapterInfo> = tracks.getChapters()

    override fun getMediaInfo(): MediaInfo? {
        if (!mpvInitialized || isReleased) return null
        val queue = core.getCurrentQueue()
        val index = core.getCurrentMediaIndex()
        val currentMedia = queue.getOrNull(index) ?: return null
        val durationMs = if (core.duration > 0) core.duration else currentMedia.durationMs.takeIf { it > 0 }
        return tracks.getMediaInfo(currentMedia, durationMs)
    }

    private data class AspectRatioProfile(
        val aspectOverride: String,
        val panscan: Double,
        val videoUnscaled: String,
        val videoZoomLinear: Float? = null,
    )

    private fun aspectRatioProfileFor(mode: AspectRatioMode): AspectRatioProfile = when (mode) {
        AspectRatioMode.FIT -> AspectRatioProfile(aspectOverride = "no", panscan = 0.0, videoUnscaled = "no")
        AspectRatioMode.FILL -> AspectRatioProfile(aspectOverride = "no", panscan = 1.0, videoUnscaled = "no")
        AspectRatioMode.ZOOM -> AspectRatioProfile(aspectOverride = "no", panscan = 1.0, videoUnscaled = "no", videoZoomLinear = 2.0f)
        AspectRatioMode.SIXTEEN_NINE -> AspectRatioProfile(aspectOverride = "16:9", panscan = 0.0, videoUnscaled = "no")
        AspectRatioMode.FOUR_THREE -> AspectRatioProfile(aspectOverride = "4:3", panscan = 0.0, videoUnscaled = "no")
        AspectRatioMode.ORIGINAL -> AspectRatioProfile(aspectOverride = "no", panscan = 0.0, videoUnscaled = "yes")
    }
}
