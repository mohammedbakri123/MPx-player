package com.mpx.player.playback.engine

import android.content.Context
import android.util.Log
import android.view.Surface
import androidx.annotation.VisibleForTesting
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.DecoderMode
import com.mpx.player.playback.EnginePlaybackMetrics
import com.mpx.player.playback.MpvFdOpener
import com.mpx.player.playback.MpvLoadStage
import com.mpx.player.playback.PlayableMedia
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/**
 * Core playback engine driving native libmpv through the [MpvPort] abstraction.
 *
 * Coordinates lifecycle ([MpvLifecycleManager]), media loading ([MpvMediaLoader]),
 * event/property translation ([MpvEventDispatcher]), decoder fallback
 * ([MpvDecoderFallback]), surface handling ([MpvSurfaceManager]), and metrics
 * ([MpvMetricsTracker]), while exposing transport controls and cached playback state.
 */
internal class MpvCoreEngine(
    internal val context: Context,
    initialDecoderMode: DecoderMode = DecoderMode.HW,
    private val host: Host,
    internal val port: MpvPort = RealMpvPort(),
    internal val mainHandler: EngineHandler = RealEngineHandler(),
    speedExecutor: Executor? = null,
) {

    interface Host {
        fun hwdecValueFor(mode: DecoderMode): String
        fun hwdecValueForStage(stage: DecoderStage): String
        fun applyHwdecForMode(mode: DecoderMode)
        fun applyPostInitSettings(core: MpvCoreEngine)
        fun onLoadStarted()
        fun onLoadTargetResolved(mediaId: String)
        fun onTrackListChanged()
        fun onFileLoaded()
        fun getCurrentQueue(): List<PlayableMedia> = emptyList()
        fun getCurrentMediaIndex(): Int = -1
        fun loadSettings(): AppSettings = AppSettings()
    }

    internal enum class DecoderStage { HW, HW_PLUS, SW }

    companion object {
        private const val TAG = "MpvPlayerEngine"

        internal fun isPathMatch(path1: String?, path2: String?): Boolean {
            if (path1 == null || path2 == null) return false
            if (path1 == path2) return true
            val p1 = path1.removePrefix("file://")
            val p2 = path2.removePrefix("file://")
            return p1 == p2
        }
    }

    private val appContext: Context = context.applicationContext
    private val ownedSpeedExecutor: ExecutorService? = if (speedExecutor == null && port is RealMpvPort) {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "mpx-mpv-speed").apply { isDaemon = true }
        }
    } else {
        null
    }
    private val speedExecutor: Executor = speedExecutor ?: ownedSpeedExecutor ?: Executor { it.run() }
    private val ownedCompanionAudioExecutor: ExecutorService? = if (port is RealMpvPort) {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "mpx-mpv-audio-add").apply { isDaemon = true }
        }
    } else {
        null
    }
    internal val companionAudioExecutor: Executor = ownedCompanionAudioExecutor ?: Executor { it.run() }
    private val pendingSpeed = AtomicReference<Float?>(null)
    private val surfaceManager = MpvSurfaceManager(port)
    private val metricsTracker = MpvMetricsTracker()

    internal val fdOpener = MpvFdOpener(appContext)
    private var engineListener: PlayerEngine.Listener? = null

    internal val listener: PlayerEngine.Listener?
        get() = engineListener

    internal fun getCurrentQueue(): List<PlayableMedia> = host.getCurrentQueue()
    internal fun getCurrentMediaIndex(): Int = host.getCurrentMediaIndex()

    internal val currentSurface: Surface?
        get() = surfaceManager.currentSurface

    internal var voIsNull: Boolean
        get() = surfaceManager.voIsNull
        set(value) { surfaceManager.voIsNull = value }

    internal val isReleased: Boolean
        get() = lifecycleManager.isReleased

    internal val mpvInitialized: Boolean
        get() = lifecycleManager.mpvInitialized

    private val decoderFallback = MpvDecoderFallback(
        initialDecoderMode = initialDecoderMode,
        port = port,
        mainHandler = mainHandler,
        metricsTracker = metricsTracker,
        listenerProvider = { engineListener },
        loadGenerationProvider = { loadGeneration },
    )

    internal var currentDecoderStage: DecoderStage
        get() = decoderFallback.currentDecoderStage
        set(value) { decoderFallback.currentDecoderStage = value }

    internal var fallbackHwdecStage: DecoderStage?
        get() = decoderFallback.fallbackHwdecStage
        set(value) { decoderFallback.fallbackHwdecStage = value }

    internal var fallbackReloadPending: Boolean
        get() = decoderFallback.fallbackReloadPending
        set(value) { decoderFallback.fallbackReloadPending = value }

    internal var decoderMode: DecoderMode = initialDecoderMode

    @Volatile
    internal var cachedPositionMs: Long = 0L

    @Volatile
    internal var cachedDurationMs: Long = 0L

    @Volatile
    internal var cachedBufferedMs: Long = 0L

    @Volatile
    internal var cachedIsPlaying: Boolean = false

    @Volatile
    internal var playRequested: Boolean = false

    @Volatile
    internal var cachedPlaybackState: Int = PlayerEngine.STATE_IDLE

    @Volatile
    internal var cachedSpeed: Float = 1.0f

    private var cachedVideoWidth: Int = 0
    private var cachedVideoHeight: Int = 0

    @Volatile
    internal var fileLoadedForCurrentItem: Boolean = false

    @Volatile
    internal var seekInFlight: Boolean = false

    @Volatile
    private var volumeMutedForExit: Boolean = false

    @Volatile
    internal var loadFailedForCurrentItem: Boolean = false

    @Volatile
    internal var activeMediaId: String? = null

    @Volatile
    internal var activeMediaUri: String? = null

    @Volatile
    internal var activeItemIsVideoPlayback: Boolean = false

    @Volatile
    internal var surfacelessBackgroundVideoLoad: Triple<List<PlayableMedia>, Int, Long>? = null

    @Volatile
    internal var pendingSeekMs: Long? = null

    @Volatile
    internal var pendingSubtitles: PendingSubtitles? = null

    @Volatile
    internal var loadIssued: Boolean = false

    @Volatile
    internal var activeLoadRedirected: Boolean = false

    @Volatile
    internal var loadGeneration: Long = 0L

    @Volatile
    internal var currentLoadGeneration: Long = 0L

    @Volatile
    internal var lastMpvEvent: String = "none"

    @Volatile
    internal var cachedSubtitleText: String = ""

    @Volatile
    internal var cachedSecondarySubtitleText: String = ""

    internal fun clearCachedSubtitleText() {
        val hadPrimary = cachedSubtitleText.isNotEmpty()
        val hadSecondary = cachedSecondarySubtitleText.isNotEmpty()
        cachedSubtitleText = ""
        cachedSecondarySubtitleText = ""
        if (hadPrimary || hadSecondary) {
            mainHandler.post {
                if (hadPrimary) listener?.onSubtitleTextChanged("")
                if (hadSecondary) listener?.onSecondarySubtitleTextChanged("")
            }
        }
    }

    internal val firstFrameRecorded: Boolean
        get() = metricsTracker.firstFrameRecorded

    internal var pendingInitError: Exception?
        get() = lifecycleManager.pendingInitError
        set(value) { lifecycleManager.pendingInitError = value }

    private val eventDispatcher = MpvEventDispatcher(
        appContext = appContext,
        port = port,
        mainHandler = mainHandler,
        host = host,
        surfaceManager = surfaceManager,
        metricsTracker = metricsTracker,
        decoderFallback = decoderFallback,
        core = this,
    )

    private val lifecycleManager = MpvLifecycleManager(
        appContext = appContext,
        port = port,
        host = host,
        eventObserver = eventDispatcher.eventObserver,
        logObserver = eventDispatcher.logObserver,
    )

    private val mediaLoader = MpvMediaLoader(
        context = context,
        port = port,
        mainHandler = mainHandler,
        host = host,
        surfaceManager = surfaceManager,
        fdOpener = fdOpener,
        metricsTracker = metricsTracker,
        decoderFallback = decoderFallback,
        core = this,
    )

    internal var pendingLoad: Triple<List<PlayableMedia>, Int, Long>?
        get() = mediaLoader.pendingLoad
        set(value) { mediaLoader.pendingLoad = value }

    internal var pendingAudioUri: String?
        get() = mediaLoader.pendingAudioUri
        set(value) { mediaLoader.pendingAudioUri = value }

    internal val eventLock get() = lifecycleManager.eventLock

    init {
        decoderMode = initialDecoderMode
        lifecycleManager.initialize(
            initialDecoderMode = initialDecoderMode,
            loadSavedSettings = { loadSavedSubtitleSettings() },
            applyPostInit = { host.applyPostInitSettings(this) },
            onInitFailed = { lastMpvEvent = "init-failed" },
        )
    }

    internal fun setRuntimeProperty(key: String, value: String) {
        lifecycleManager.setRuntimeProperty(key, value)
    }

    internal fun rejectedOptionsText(): String = lifecycleManager.rejectedOptionsText()

    internal fun loadSavedSubtitleSettings(): AppSettings =
        try {
            host.loadSettings()
        } catch (e: Exception) {
            Log.w(TAG, "Failed loading saved subtitle settings, using defaults", e)
            AppSettings()
        }

    internal fun resolveSeekMode(): String {
        val hrSeek = try {
            port.getPropertyString("hr-seek")
        } catch (_: Exception) {
            null
        }
        return if (hrSeek.equals("no", ignoreCase = true)) "absolute+keyframes" else "absolute+exact"
    }

    internal fun attemptDecoderFallback(reason: String) {
        decoderFallback.attemptDecoderFallback(
            reason = reason,
            isReleased = isReleased,
            fileLoadedForCurrentItem = fileLoadedForCurrentItem,
            queue = getCurrentQueue(),
            reloadForFallback = { reloadForDecoderFallback() },
        )
    }

    private fun reloadForDecoderFallback() {
        val queue = getCurrentQueue()
        val index = getCurrentMediaIndex()
        if (!mpvInitialized || isReleased || !fileLoadedForCurrentItem || queue.isEmpty() || index !in queue.indices) return
        val wasPlaying = cachedIsPlaying
        val pos = cachedPositionMs
        fallbackHwdecStage = currentDecoderStage
        fallbackReloadPending = true
        try {
            load(queue, index, pos)
            if (wasPlaying) play()
        } catch (e: Exception) {
            Log.w(TAG, "Decoder fallback reload failed", e)
            fallbackReloadPending = false
        }
    }

    internal fun setListener(listener: PlayerEngine.Listener?) {
        this.engineListener = listener
        pendingInitError?.let { err ->
            pendingInitError = null
            mainHandler.post { engineListener?.onError(err) }
        }
    }

    internal fun setSurfaceExiting(exiting: Boolean) {
        surfaceManager.isExiting = exiting
    }

    internal fun attachSurface(surface: Surface) = mediaLoader.attachSurface(surface)

    internal fun onSurfaceChanged(width: Int, height: Int) {
        if (!mpvInitialized || isReleased || surfaceManager.isExiting) return
        surfaceManager.onSurfaceChanged(width, height)
    }

    internal fun detachSurface(surface: Surface? = null) {
        surfaceManager.detachSurface(surface)
    }

    internal fun load(media: PlayableMedia, resumeMs: Long) {
        if (isReleased) return
        load(listOf(media), 0, resumeMs)
    }

    internal fun load(items: List<PlayableMedia>, startIndex: Int, resumeMs: Long) =
        mediaLoader.load(items, startIndex, resumeMs)

    internal fun restoreVolumeIfMutedForExit() {
        if (!volumeMutedForExit) return
        volumeMutedForExit = false
        try {
            port.setPropertyDouble("volume", 100.0)
        } catch (e: Exception) {
            Log.w(TAG, "Error restoring exit-muted volume", e)
        }
    }

    internal fun resetStateForLoad(resumeMs: Long) {
        cachedPositionMs = resumeMs
        cachedDurationMs = 0L
        cachedBufferedMs = 0L
        cachedPlaybackState = PlayerEngine.STATE_IDLE
        cachedVideoWidth = 0
        cachedVideoHeight = 0
        fileLoadedForCurrentItem = false
        pendingSeekMs = null
        seekInFlight = false
        loadFailedForCurrentItem = false
        loadIssued = false
        activeLoadRedirected = false
        surfacelessBackgroundVideoLoad = null
        lastMpvEvent = "none"
        eventDispatcher.clearErrorLogs()
    }

    private fun resetSessionStateForStop(): Long {
        mediaLoader.clearPendingLoad()
        pendingSeekMs = null
        activeMediaId = null
        activeMediaUri = null
        activeItemIsVideoPlayback = false
        surfacelessBackgroundVideoLoad = null
        loadIssued = false
        activeLoadRedirected = false
        lastMpvEvent = "none"
        val gen = ++loadGeneration
        currentLoadGeneration = 0L
        fileLoadedForCurrentItem = false
        seekInFlight = false
        loadFailedForCurrentItem = false
        cachedPositionMs = 0L
        cachedDurationMs = 0L
        cachedBufferedMs = 0L
        cachedVideoWidth = 0
        cachedVideoHeight = 0
        decoderFallback.clearOnEmptyQueueOrStop()
        return gen
    }

    internal fun play() {
        if (isReleased) return
        try {
            port.setPropertyBoolean("pause", false)
            playRequested = true
            if (fileLoadedForCurrentItem) {
                val isPaused = port.getPropertyBoolean("pause") ?: true
                val isIdle = port.getPropertyBoolean("idle-active") ?: true
                if (!isPaused && !isIdle && !cachedIsPlaying) {
                    cachedIsPlaying = true
                    mainHandler.post { engineListener?.onIsPlayingChanged(true) }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error playing MPV", e)
        }
    }

    internal fun pause() {
        if (isReleased) return
        try {
            port.setPropertyBoolean("pause", true)
            cachedIsPlaying = false
            playRequested = false
            mainHandler.post { engineListener?.onIsPlayingChanged(false) }
        } catch (e: Exception) {
            Log.e(TAG, "Error pausing MPV", e)
        }
    }

    internal fun seekTo(positionMs: Long) {
        if (isReleased) return
        val dur = duration
        val target = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        val queue = getCurrentQueue()
        if (!fileLoadedForCurrentItem && queue.isNotEmpty()) {
            pendingSeekMs = target
            cachedPositionMs = target
            return
        }
        metricsTracker.recordSeekStarted(target)
        try {
            seekInFlight = true
            cachedPositionMs = target
            port.command("seek", (target / 1000.0).toString(), resolveSeekMode())
        } catch (e: Exception) {
            seekInFlight = false
            Log.e(TAG, "Error seeking in MPV", e)
        }
    }

    internal fun seekPreviewTo(positionMs: Long) {
        if (!mpvInitialized || isReleased || !fileLoadedForCurrentItem) return
        val target = positionMs.coerceAtLeast(0L)
        try {
            port.command("seek", (target / 1000.0).toString(), "absolute+keyframes")
        } catch (e: Exception) {
            Log.w(TAG, "Error performing preview seek", e)
        }
    }

    internal fun seekTo(index: Int, positionMs: Long) {
        if (isReleased) return
        val queue = getCurrentQueue()
        if (index in queue.indices) {
            load(queue, index, positionMs)
        }
    }

    internal fun setVolume(percent: Int) {
        if (!mpvInitialized || isReleased) return
        try {
            port.setPropertyDouble("volume", percent.coerceIn(0, 200).toDouble())
        } catch (e: Exception) {
            Log.w(TAG, "Error setting volume to $percent", e)
        }
    }

    internal fun setVideoPan(panX: Float, panY: Float) {
        if (!mpvInitialized || isReleased) return
        try {
            port.setPropertyDouble("video-pan-x", panX.coerceIn(-1f, 1f).toDouble())
            port.setPropertyDouble("video-pan-y", panY.coerceIn(-1f, 1f).toDouble())
        } catch (e: Exception) {
            Log.w(TAG, "Error setting video pan", e)
        }
    }

    internal fun setAbLoop(aMs: Long?, bMs: Long?) {
        if (!mpvInitialized || isReleased) return
        try {
            port.setPropertyString("ab-loop-a", if (aMs != null) (aMs / 1000.0).toString() else "no")
            port.setPropertyString("ab-loop-b", if (bMs != null) (bMs / 1000.0).toString() else "no")
        } catch (e: Exception) {
            Log.w(TAG, "Error setting A-B loop", e)
        }
    }

    internal fun frameStep() {
        if (!mpvInitialized || isReleased) return
        try {
            port.command("frame-step")
        } catch (e: Exception) {
            Log.w(TAG, "Error stepping frame forward", e)
        }
    }

    internal fun frameBackStep() {
        if (!mpvInitialized || isReleased) return
        try {
            port.command("frame-back-step")
        } catch (e: Exception) {
            Log.w(TAG, "Error stepping frame backward", e)
        }
    }

    internal fun takeScreenshot(filePath: String): Boolean {
        if (!mpvInitialized || isReleased) return false
        return try {
            port.command("screenshot-to-file", filePath, "subtitles")
            true
        } catch (e: Exception) {
            Log.w(TAG, "Error taking screenshot to $filePath", e)
            false
        }
    }

    internal fun applyMpvConf(confText: String) {
        if (!mpvInitialized || isReleased) return
        mainHandler.post {
            if (!mpvInitialized || isReleased) return@post
            mediaLoader.applyMpvConfSync(confText)
        }
    }

    internal fun getVideoFps(): Double? {
        if (!mpvInitialized || isReleased) return null
        return try {
            port.getPropertyDouble("container-fps")?.takeIf { it > 0.0 && it.isFinite() }
                ?: port.getPropertyDouble("estimated-vf-fps")?.takeIf { it > 0.0 && it.isFinite() }
        } catch (_: Exception) {
            null
        }
    }

    internal fun setSpeed(speed: Float) {
        if (isReleased) return
        cachedSpeed = speed
        mainHandler.post { engineListener?.onPlaybackParametersChanged(speed) }
        val hadPending = pendingSpeed.getAndSet(speed) != null
        if (!hadPending) {
            try {
                speedExecutor.execute { flushPendingSpeed() }
            } catch (e: Exception) {
                pendingSpeed.set(null)
                Log.e(TAG, "Error scheduling playback speed in MPV", e)
            }
        }
    }

    private fun flushPendingSpeed() {
        while (!isReleased) {
            val target = pendingSpeed.getAndSet(null) ?: return
            try {
                synchronized(eventLock) {
                    if (isReleased) return
                    port.setPropertyDouble("speed", target.toDouble())
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error setting playback speed in MPV", e)
            }
        }
    }

    internal fun silenceForExit() {
        if (!mpvInitialized || isReleased) return
        try {
            port.setPropertyBoolean("pause", true)
            cachedIsPlaying = false
            playRequested = false
            volumeMutedForExit = true
            port.setPropertyDouble("volume", 0.0)
        } catch (e: Exception) {
            Log.w(TAG, "Error silencing MPV on exit", e)
        }
    }

    internal fun prepareAsyncStop(): Long {
        if (isReleased) return loadGeneration
        val gen = resetSessionStateForStop()
        cachedIsPlaying = false
        playRequested = false
        cachedPlaybackState = PlayerEngine.STATE_IDLE
        return gen
    }

    internal fun executeAsyncStop(expectedGeneration: Long) {
        if (isReleased || loadGeneration != expectedGeneration) return
        try {
            port.command("stop")
            if (volumeMutedForExit && loadGeneration == expectedGeneration && !isReleased) {
                restoreVolumeIfMutedForExit()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping MPV asynchronously", e)
        }
    }

    internal fun stop() {
        if (isReleased) return
        resetSessionStateForStop()
        try {
            port.command("stop")
            restoreVolumeIfMutedForExit()
            cachedIsPlaying = false
            playRequested = false
            cachedPlaybackState = PlayerEngine.STATE_IDLE
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping MPV", e)
        }
    }

    @VisibleForTesting
    internal fun release() {
        if (isReleased) return
        lifecycleManager.release {
            pendingSpeed.set(null)
            ownedSpeedExecutor?.shutdown()
            ownedCompanionAudioExecutor?.shutdownNow()
            mediaLoader.clearPendingLoad()
            pendingSeekMs = null
            playRequested = false
            activeMediaId = null
            activeMediaUri = null
            activeItemIsVideoPlayback = false
            surfacelessBackgroundVideoLoad = null
            fileLoadedForCurrentItem = false
            loadIssued = false
            loadGeneration++
            currentLoadGeneration = 0L
            mainHandler.removeCallbacksAndMessages(null)
            detachSurface()
        }
    }

    internal fun seekToNextMediaItem() {
        if (isReleased || !hasNextMediaItem) return
        seekToQueueOffset(1)
    }

    internal fun seekToPreviousMediaItem() {
        if (isReleased) return
        if (hasPreviousMediaItem) {
            seekToQueueOffset(-1)
        } else {
            seekTo(0L)
        }
    }

    private fun seekToQueueOffset(delta: Int) {
        val wasPlaying = cachedIsPlaying
        val queue = getCurrentQueue()
        val target = getCurrentMediaIndex() + delta
        load(queue, target, 0L)
        if (wasPlaying) play()
    }

    internal val currentPosition: Long
        get() = cachedPositionMs

    internal fun notifyVideoSizeIfChanged() {
        val w = videoWidth
        val h = videoHeight
        if (w > 0 && h > 0 && (w != cachedVideoWidth || h != cachedVideoHeight)) {
            cachedVideoWidth = w
            cachedVideoHeight = h
            mainHandler.post {
                engineListener?.onVideoSizeChanged(w, h)
            }
        }
    }

    internal val videoWidth: Int
        get() = readVideoDimension("video-out-params/dw", "dwidth")

    internal val videoHeight: Int
        get() = readVideoDimension("video-out-params/dh", "dheight")

    private fun readVideoDimension(primaryProp: String, fallbackProp: String): Int {
        if (!mpvInitialized || isReleased) return 0
        return try {
            port.getPropertyInt(primaryProp)?.takeIf { it > 0 }
                ?: port.getPropertyInt(fallbackProp)?.coerceAtLeast(0)
                ?: 0
        } catch (_: Exception) {
            0
        }
    }

    internal val duration: Long
        get() = cachedDurationMs

    internal val bufferedPosition: Long
        get() = cachedBufferedMs

    internal val isPlaying: Boolean
        get() = cachedIsPlaying

    internal val playbackState: Int
        get() = cachedPlaybackState

    internal val currentMediaItemIndex: Int
        get() = getCurrentMediaIndex()

    internal val hasNextMediaItem: Boolean
        get() {
            val queue = getCurrentQueue()
            val index = getCurrentMediaIndex()
            return queue.isNotEmpty() && index in 0 until queue.lastIndex
        }

    internal val hasPreviousMediaItem: Boolean
        get() {
            val queue = getCurrentQueue()
            val index = getCurrentMediaIndex()
            return queue.isNotEmpty() && index > 0
        }

    internal fun getLoadStage(): MpvLoadStage = MpvLoadStage(
        initialized = mpvInitialized && pendingInitError == null,
        surfaceAttached = surfaceManager.hasSurface,
        loadIssued = loadIssued,
        lastEvent = lastMpvEvent,
    )

    internal fun getPlaybackMetrics(): EnginePlaybackMetrics = metricsTracker.getPlaybackMetrics()
}
