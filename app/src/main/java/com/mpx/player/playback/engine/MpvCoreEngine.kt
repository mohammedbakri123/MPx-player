package com.mpx.player.playback.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import androidx.annotation.VisibleForTesting
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.DecoderMode
import com.mpx.player.playback.EnginePlaybackMetrics
import com.mpx.player.playback.MpvFdOpener
import com.mpx.player.playback.MpvLoadStage
import com.mpx.player.playback.MpvLogFile
import com.mpx.player.playback.MpxMediaCodecSelector
import com.mpx.player.playback.PlayableMedia

/**
 * Core playback engine driving native libmpv through the [MpvPort] abstraction.
 *
 * Owns the native mpv lifecycle (initialization, options setup, log observation,
 * and process-lifetime release), load commands (`loadfile`), transport controls
 * (play, pause, seek, setSpeed, stop), cached position/duration/state observation,
 * and the hardware decoder fallback chain ([attemptDecoderFallback]).
 *
 * Extracted collaborators handle specialized concerns:
 * - [MpvSurfaceManager]: manages surface attachment, sizing, and VO recovery under `surfaceLock`.
 * - [MpvTrackSelection]: manages audio, video, and subtitle track listing and selection.
 * - [MpvSubtitleRenderer]: manages subtitle rendering, codepage, and asynchronous confirmation.
 * - [MpvEngineConfig]: manages settings-to-mpv option mapping and logarithmic zoom conversion.
 * - [MpvLifecycleManager] & [MpvMetricsTracker]: handles MPV options, error capture, and metrics.
 *
 * Collaborators & Seams:
 * - Communicates with native mpv strictly via [port] ([MpvPort]), allowing complete, deterministic
 *   JVM unit testing via `FakeMpvPort` without an Android device or emulator (see `MpvCoreEngineTest`).
 * - Interacts with [host] ([MpvCoreEngine.Host]) for cross-cutting decoder fallback stages,
 *   subtitle pin clearing, and queue item updates.
 * - Dispatches callbacks to [listener] ([com.mpx.player.playback.PlayerEngine.Listener]).
 *
 * Invariants:
 * - Operates primarily on the main thread via [mainHandler] ([EngineHandler]), using `@Volatile`
 *   fields for cross-thread property queries.
 * - Process lifetime: in production, this engine lives for the duration of the application process;
 *   [release] is annotated [VisibleForTesting].
 * - Load generation counter ([loadGeneration]) prevents in-flight `FILE_LOADED` callbacks
 *   from re-starting playback after a concurrent [stop].
 */
internal class MpvCoreEngine(
    // Issue #470: internal (not private) so MpvSubtitleRenderer can
    // run load-time codepage detection + UTF-8 transcoding through
    // ContentResolver — the renderer has no Context of its own.
    internal val context: Context,
    initialDecoderMode: DecoderMode = DecoderMode.HW,
    private val host: Host,
    internal val port: MpvPort = RealMpvPort(),
    internal val mainHandler: EngineHandler = RealEngineHandler(),
) {

    /**
     * Seams for collaborating subsystems ([MpvSubtitleRenderer], [MpvTrackSelection],
     * [MpvEngineConfig]) coordinating decoder stages, subtitle pick pins, and queue
     * synchronization during media load and playback.
     */
    interface Host {
        /** mpv hwdec option value for a user decoder mode (step 4). Pure; safe during init. */
        fun hwdecValueFor(mode: DecoderMode): String
        /** mpv hwdec option value for a fallback stage (step 4). Pure; safe during init. */
        fun hwdecValueForStage(stage: DecoderStage): String
        /** Apply a decoder mode to the running mpv instance (step 4). */
        fun applyHwdecForMode(mode: DecoderMode)
        /** Apply the saved subtitle style + playback tweaks after init (steps 3-4). */
        fun applyPostInitSettings(core: MpvCoreEngine)
        /** A load started: clear the subtitle pin state for the old item (step 3). */
        fun onLoadStarted()
        /** The load target resolved: drop a remembered pick for another item (step 3). */
        fun onLoadTargetResolved(mediaId: String)
        /** The mpv track-list property changed: re-apply the remembered pick (step 3). */
        fun onTrackListChanged()
        /** FILE_LOADED arrived: dispatch queued subtitles or auto-select (steps 2-3). */
        fun onFileLoaded()
        /** Live queue provider for fallback reload and surface reattach (D-1 single-source-of-truth). */
        fun getCurrentQueue(): List<PlayableMedia> = emptyList()
        /** Live media index provider (D-1 single-source-of-truth). */
        fun getCurrentMediaIndex(): Int = -1
        /** Fresh settings loader for subtitle and playback configuration (D-12). */
        fun loadSettings(): AppSettings = AppSettings()
    }

    internal enum class DecoderStage { HW, HW_PLUS, SW }

    companion object {
        private const val TAG = "MpvPlayerEngine"

        /**
         * Issue #332 helper, kept here (not on the instance) so it is
         * unit-testable without an mpv instance: whether two paths name
         * the same file, ignoring a leading `file://`.
         */
        internal fun isPathMatch(path1: String?, path2: String?): Boolean {
            if (path1 == null || path2 == null) return false
            if (path1 == path2) return true
            val p1 = path1.removePrefix("file://")
            val p2 = path2.removePrefix("file://")
            return p1 == p2
        }
    }


    private val appContext: Context = context.applicationContext

    private val surfaceManager = MpvSurfaceManager(port)
    private val surfaceLock get() = surfaceManager.surfaceLock

    // Issue #213/#219: the engine resolves content:// URIs itself, lazily,
    // only for the item it is about to loadfile (see load()). The stored
    // queue always keeps the original URIs — an fd is single-use, so a
    // stored fd:// URI would be dead the second time it is loaded.
    internal val fdOpener = MpvFdOpener(appContext)

    private var engineListener: PlayerEngine.Listener? = null


    /** The listener the facade's subtitle code notifies for #332 confirmations. */
    internal val listener: PlayerEngine.Listener?
        get() = engineListener

    internal fun getCurrentQueue(): List<PlayableMedia> = host.getCurrentQueue()
    internal fun getCurrentMediaIndex(): Int = host.getCurrentMediaIndex()

    internal val currentSurface: Surface?
        get() = surfaceManager.currentSurface

    /**
     * Whether libmpv's "vo" is currently "null" (issue #161). Delegated to [MpvSurfaceManager].
     */
    internal var voIsNull: Boolean
        get() = surfaceManager.voIsNull
        set(value) { surfaceManager.voIsNull = value }

    internal val isReleased: Boolean
        get() = lifecycleManager.isReleased

    internal val mpvInitialized: Boolean
        get() = lifecycleManager.mpvInitialized

    @Volatile
    internal var currentDecoderStage: DecoderStage = DecoderStage.HW

    /**
     * Issue #212: the hwdec stage the fallback stepped down to, carried
     * through the fallback reload. load() normally re-applies the USER's
     * decoderMode (applyHwdecForMode), which would undo the step-down —
     * so the reload consumes this override instead, without touching
     * decoderMode (the user's setting stays; the active decoder is
     * reported via notifyDecoderChanged). Consumed inside load() only
     * once it actually proceeds to apply hwdec, so a surface-deferred
     * reload still carries it when attachSurface() flushes it.
     * Cleared by an explicit setDecoderMode (the user's choice wins).
     */
    @Volatile
    internal var fallbackHwdecStage: DecoderStage? = null

    /**
     * Issue #212: a fallback reload is in flight (loadfile issued,
     * FILE_LOADED not yet arrived). Duplicate triggers for the same
     * failure — several mediacodec log lines, or a log line plus a
     * premature END_FILE — are ignored while this is set, so one
     * failure steps down once. Cleared on FILE_LOADED, or by a fresh
     * non-fallback load().
     */
    @Volatile
    internal var fallbackReloadPending: Boolean = false

    internal var decoderMode: DecoderMode = initialDecoderMode
    // Cached playback state
    @Volatile
    internal var cachedPositionMs: Long = 0L

    @Volatile
    internal var cachedDurationMs: Long = 0L

    @Volatile
    internal var cachedBufferedMs: Long = 0L

    @Volatile
    internal var cachedIsPlaying: Boolean = false

    /**
     * Issue #246: explicit play intent, recorded by play()/pause() and
     * consulted by attachSurface() when it flushes a not-yet-loaded file.
     * Neither cachedIsPlaying nor mpv's "pause" property can answer that
     * question for a file that never loaded: play() deliberately does NOT
     * force cachedIsPlaying=true (the real state arrives via the
     * pause/idle observers once libmpv starts), and with no file loaded
     * mpv is idle so the observer computes playing=false even after
     * play() ran — so a cachedIsPlaying gate would break every
     * play-from-library. And "pause" cannot tell a fresh autoPlay
     * (pause=false, play() called) from a paused restore (pause=false,
     * play() never called — autoPlay=false). Only the explicit intent
     * recorded here distinguishes them. Set by play(), cleared by
     * pause()/stop()/release(); load() deliberately never touches it
     * (startPlayback loads BEFORE it plays).
     */
    @Volatile
    internal var playRequested: Boolean = false

    @Volatile
    internal var cachedPlaybackState: Int = PlayerEngine.STATE_IDLE

    @Volatile
    internal var cachedSpeed: Float = 1.0f

    // Issue #260: last video display size notified to the listener, so
    // the dwidth/dheight branch below only fires on a real change.
    private var cachedVideoWidth: Int = 0
    private var cachedVideoHeight: Int = 0

    private var activeHwdec: String = ""

    private var activeVideoCodec: String = ""

    /** True once libmpv confirms the current item actually loaded (FILE_LOADED).
     * Stays false when loadfile fails outright — the key signal that distinguishes
     * "mpv never started this file" from a mid-playback decoder error. Written on
     * the event thread, read on Main: volatile. */
    @Volatile
    internal var fileLoadedForCurrentItem: Boolean = false

    /** Last error/warning log lines from libmpv (capped); surfaced when a file fails to load. */
    private val lastErrorLogs: ArrayDeque<String> = ArrayDeque()

    /** A video load deferred because no surface exists yet (see load()). Flushed by
     * attachSurface(); audio loads are never deferred (no video output needed). */
    @Volatile
    internal var pendingLoad: Triple<List<PlayableMedia>, Int, Long>? = null

    /** A seek requested before the current file loaded (e.g. resume position fired
     * on item transition while the load was still deferred for lack of surface).
     * Applied the moment FILE_LOADED arrives, so a seek is never silently lost.
     * Written on Main, read/cleared on the event thread: volatile. */
    @Volatile
    internal var pendingSeekMs: Long? = null

    @Volatile
    internal var pendingAudioUri: String? = null

    @Volatile
    private var lastAppliedMpvConf: String? = null

    private fun resolveSeekMode(): String {
        val hrSeek = try {
            port.getPropertyString("hr-seek")
        } catch (_: Exception) {
            null
        }
        return if (hrSeek.equals("no", ignoreCase = true)) "absolute+keyframes" else "absolute+exact"
    }

    @Volatile
    private var seekInFlight: Boolean = false

    @Volatile
    private var volumeMutedForExit: Boolean = false

    @Volatile
    private var loadFailedForCurrentItem: Boolean = false

    @Volatile
    internal var activeMediaId: String? = null

    @Volatile
    internal var activeMediaUri: String? = null

    /** External subtitles queued before FILE_LOADED (issue #102). Dispatched once libmpv
     * confirms the file is loaded and active, avoiding "no file loaded" sub-add rejections.
     * Written on Main, read/cleared on the event thread: volatile. */
    @Volatile
    internal var pendingSubtitles: PendingSubtitles? = null

    // --- Step-level load diagnostics (shown on-phone in Settings → Development) ---
    @Volatile
    internal var loadIssued: Boolean = false

    @Volatile
    internal var loadGeneration: Long = 0L

    @Volatile
    internal var currentLoadGeneration: Long = 0L

    @Volatile
    private var lastMpvEvent: String = "none"

    private val metricsTracker = MpvMetricsTracker()

    internal val firstFrameRecorded: Boolean
        get() = metricsTracker.firstFrameRecorded

    internal var pendingInitError: Exception?
        get() = lifecycleManager.pendingInitError
        set(value) { lifecycleManager.pendingInitError = value }

    private val eventObserver = object : MpvPort.EventObserver {
        override fun eventProperty(property: String) {
            handlePropertyUpdate(property)
        }

        override fun event(eventId: Int, endFile: MpvPort.EndFile?) {
            handleMpvEvent(eventId, endFile)
        }
    }

    private val logObserver = MpvPort.LogObserver { prefix, level, text ->
        if (isReleased) return@LogObserver
        MpvLogFile.append(appContext, prefix, level, text)
        if (level <= 20) { // MPV_LOG_LEVEL_WARN or ERROR
            Log.w(TAG, "[$prefix] $text")
            // Keep a short ring buffer of the real libmpv diagnostics. When
            // a file fails to load, these lines (e.g. demuxer/ffmpeg errors)
            // are the only record of WHY — previously they were only in logcat.
            synchronized(lastErrorLogs) {
                lastErrorLogs.addLast("[$prefix] ${text.trim()}")
                while (lastErrorLogs.size > 10) lastErrorLogs.removeFirst()
            }
            if (prefix.equals("mediacodec", ignoreCase = true) &&
                (text.contains("failed", ignoreCase = true) || text.contains("error", ignoreCase = true))
            ) {
                mainHandler.post {
                    if (isReleased) return@post
                    attemptDecoderFallback("Mediacodec error: $text")
                }
            }
        }
    }

    private val lifecycleManager = MpvLifecycleManager(
        appContext = appContext,
        port = port,
        host = host,
        eventObserver = eventObserver,
        logObserver = logObserver,
    )

    private val eventLock get() = lifecycleManager.eventLock

    init {
        decoderMode = initialDecoderMode
        currentDecoderStage = when (initialDecoderMode) {
            DecoderMode.HW -> DecoderStage.HW
            DecoderMode.HW_PLUS -> DecoderStage.HW_PLUS
            DecoderMode.SW -> DecoderStage.SW
        }
        lifecycleManager.initialize(
            initialDecoderMode = initialDecoderMode,
            loadSavedSettings = { loadSavedSubtitleSettings() },
            applyPostInit = { host.applyPostInitSettings(this) },
            onInitFailed = { lastMpvEvent = "init-failed" }
        )
    }

    internal fun setRuntimeProperty(key: String, value: String) {
        lifecycleManager.setRuntimeProperty(key, value)
    }

    private fun setOption(key: String, value: String) {
        lifecycleManager.setOption(key, value)
    }

    private fun rejectedOptionsText(): String = lifecycleManager.rejectedOptionsText()


    internal fun loadSavedSubtitleSettings(): AppSettings {
        return try {
            host.loadSettings()
        } catch (e: Exception) {
            Log.w(TAG, "Failed loading saved subtitle settings, using defaults", e)
            AppSettings()
        }
    }


    /**
     * Decoder chain fallback:
     * hwdec mediacodec (HW) -> mediacodec-copy (HW+) -> hwdec=no (SW) -> hard failure reported as a real error
     * on hard failure, surfacing a real error naming the codec (never a silent stall).
     * Issue #212: a live hwdec change only affects the NEXT decoder init,
     * so each step-down reloads the current item at its position (see
     * reloadForDecoderFallback) — otherwise the failed decoder keeps
     * decoding the current stream and the step-down is a no-op.
     */
    private fun attemptDecoderFallback(reason: String) {
        // Issue #258: a fallback trigger queued on mainHandler before a
        // deliberate stop still runs after it — and the premature-EOF
        // check posts exactly such a trigger. The reload guard below
        // would stop the reload, but the stage would still step down
        // (HW -> HW+) and set the hwdec property for nothing. Nothing
        // is loaded and there is no queue after a stop, so there is
        // nothing to fall back for: drop stale triggers here, at the
        // single entry point, instead of in each caller.
        val queue = getCurrentQueue()
        if (isReleased || !fileLoadedForCurrentItem || queue.isEmpty()) {
            Log.d(TAG, "Decoder fallback ignored; nothing loaded or released ($reason)")
            return
        }
        // Issue #212: coalesce duplicate triggers for the same failure
        // (several mediacodec log lines, or a log line plus a premature
        // END_FILE) — while a fallback reload is in flight, one failure
        // must step down once. Without this, stale duplicates could step
        // down again after the reload recovered, and at SW surface a hard
        // error while the file plays fine.
        if (fallbackReloadPending) {
            Log.d(TAG, "Decoder fallback already reloading; ignoring duplicate trigger ($reason)")
            return
        }
        val codec = port.getPropertyString("video-codec") ?: activeVideoCodec.ifBlank { "unknown" }
        when (currentDecoderStage) {
            DecoderStage.HW -> {
                metricsTracker.recordDecoderFallback()
                Log.w(TAG, "HW mediacodec failed for $codec ($reason). Stepping down to HW+ (mediacodec-copy)...")
                currentDecoderStage = DecoderStage.HW_PLUS
                try {
                    port.setPropertyString("hwdec", "mediacodec-copy")
                    reloadForDecoderFallback()
                } catch (e: Exception) {
                    attemptDecoderFallback("Failed to switch to mediacodec-copy: ${e.message}")
                }
            }
            DecoderStage.HW_PLUS -> {
                metricsTracker.recordDecoderFallback()
                Log.w(TAG, "HW+ mediacodec-copy failed for $codec ($reason). Stepping down to SW (hwdec=no)...")
                currentDecoderStage = DecoderStage.SW
                try {
                    port.setPropertyString("hwdec", "no")
                    reloadForDecoderFallback()
                } catch (e: Exception) {
                    attemptDecoderFallback("Failed to switch to SW: ${e.message}")
                }
            }
            DecoderStage.SW -> {
                metricsTracker.recordHardError()
                Log.e(TAG, "SW decoding failed for codec $codec ($reason). Escalating to hard engine fallback.")
                val exception = MpvPlaybackException(
                    message = "MPV playback failed for codec '$codec' after exhausting HW, HW+, and SW decoders: $reason",
                    codecName = codec,
                )
                mainHandler.post {
                    engineListener?.onError(exception)
                }
            }
        }
    }


    /**
     * Issue #212: reload the current item at its position after a decoder
     * step-down, exactly as setDecoderMode does — a live hwdec change only
     * affects the NEXT decoder init, so without this the failed decoder
     * keeps decoding the current stream. No-op when nothing is loaded.
     * The stepped-down stage is carried through load() via
     * fallbackHwdecStage (load() would otherwise re-apply the user's mode
     * and undo the step-down); decoderMode itself is untouched.
     * Playback resumes only if it was playing — a paused file stays
     * paused (unlike setDecoderMode, which always resumes; see #224).
     * Loop guard: the stage is monotonic within an item (only
     * attemptDecoderFallback advances it; load() preserves the override
     * stage instead of resetting it), so one item steps down at most
     * twice (HW -> HW+ -> SW) and then hits the SW hard-error branch.
     * A reload failure is NOT a decoder-stage failure (load() says the
     * same about loadfile errors), so it never steps down further — the
     * stage stays stepped down and the in-flight flag is cleared.
     */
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


    private fun handlePropertyUpdate(property: String) {
        synchronized(eventLock) {
            if (isReleased) return

            when (property) {
            "time-pos" -> {
                val sec = port.getPropertyDouble("time-pos") ?: 0.0
                val reportedMs = (sec * 1000).toLong().coerceAtLeast(0L)
                if (!seekInFlight) {
                    cachedPositionMs = reportedMs
                }
                // Issue #181: vo can go null MID-playback (surface destroy
                // after a resize) with no later attach/load to restore it —
                // time-pos keeps updating while that happens, so restore
                // vo=gpu here whenever a surface is attached and vo is known null.
                if (surfaceManager.voIsNull) {
                    surfaceManager.restoreVoIfNull("time-pos")
                }
                // Seek latency: first position update landing within 500 ms of
                // the seek target after a direct seek command.
                metricsTracker.recordPositionUpdate(cachedPositionMs)
            }
            "seeking" -> {
                val seeking = port.getPropertyBoolean("seeking") ?: false
                seekInFlight = seeking
                if (!seeking) {
                    port.getPropertyDouble("time-pos")?.let { sec ->
                        cachedPositionMs = (sec * 1000).toLong().coerceAtLeast(0L)
                    }
                }
            }
            "paused-for-cache" -> {
                val buffering = port.getPropertyBoolean("paused-for-cache") ?: false
                if (fileLoadedForCurrentItem && cachedPlaybackState != PlayerEngine.STATE_ENDED) {
                    val nextState = if (buffering) PlayerEngine.STATE_BUFFERING else PlayerEngine.STATE_READY
                    if (nextState != cachedPlaybackState) {
                        cachedPlaybackState = nextState
                        mainHandler.post { engineListener?.onPlaybackStateChanged(nextState) }
                    }
                }
            }
            "vo" -> {
                surfaceManager.onVoPropertyChanged()
            }
            "duration" -> {
                val sec = port.getPropertyDouble("duration") ?: 0.0
                cachedDurationMs = (sec * 1000).toLong().coerceAtLeast(0L)
            }
            "demuxer-cache-time" -> {
                val sec = port.getPropertyDouble("demuxer-cache-time") ?: 0.0
                cachedBufferedMs = (sec * 1000).toLong().coerceAtLeast(0L)
            }
            "pause", "idle-active" -> {
                val isPaused = port.getPropertyBoolean("pause") ?: false
                val isIdle = port.getPropertyBoolean("idle-active") ?: false
                val playing = !isPaused && !isIdle
                if (cachedIsPlaying != playing) {
                    cachedIsPlaying = playing
                    mainHandler.post {
                        engineListener?.onIsPlayingChanged(playing)
                    }
                }
            }
            "speed" -> {
                val speed = port.getPropertyDouble("speed")?.toFloat() ?: 1.0f
                if (cachedSpeed != speed) {
                    cachedSpeed = speed
                    mainHandler.post {
                        engineListener?.onPlaybackParametersChanged(speed)
                    }
                }
            }
            "dwidth", "dheight", "video-out-params/dw", "video-out-params/dh" -> {
                notifyVideoSizeIfChanged()
            }
            "hwdec-current", "video-codec" -> {
                notifyDecoderChanged()
            }
            "track-list" -> {
                // Phase 4 step 3: the remembered-external-pick re-apply
                // and the #332 confirmation live in MpvSubtitleRenderer
                // — see Host.onTrackListChanged.
                host.onTrackListChanged()
            }
            "eof-reached" -> {
                val eof = port.getPropertyBoolean("eof-reached") ?: false
                if (eof) {
                    cachedPlaybackState = PlayerEngine.STATE_ENDED
                    mainHandler.post {
                        engineListener?.onPlaybackStateChanged(PlayerEngine.STATE_ENDED)
                    }
                } else if (cachedPlaybackState == PlayerEngine.STATE_ENDED &&
                    fileLoadedForCurrentItem
                ) {
                    // Issue #271: mpv clears eof-reached on any seek away
                    // from EOF, and an in-place restart (Repeat ONE,
                    // Play-after-EOF, Previous-at-start, or a scrub while
                    // paused) seeks instead of reloading — so no
                    // FILE_LOADED ever arrives to reset the state, and
                    // play()/togglePlayPause() kept seeing the stale ENDED
                    // and seeking to 0 again (pausing at 1:00 after a
                    // Repeat ONE restart, then pressing Play, jumped back
                    // to 0:00). Reset to READY here: the seek proves
                    // playback genuinely left the ended state.
                    // fileLoadedForCurrentItem guards the fresh-load case:
                    // load() clears it synchronously, so an eof-clear
                    // caused by unloading the old file during a queue
                    // advance (Repeat ALL / next) cannot post an early
                    // READY before FILE_LOADED — that would cancel the
                    // preparing watchdog and clear isPreparing while the
                    // next file still loads.
                    cachedPlaybackState = PlayerEngine.STATE_READY
                    mainHandler.post {
                        engineListener?.onPlaybackStateChanged(PlayerEngine.STATE_READY)
                    }
                }
            }
        }
    }
    }


    private fun notifyDecoderChanged() {
        val hwdec = port.getPropertyString("hwdec-current") ?: ""
        val codec = port.getPropertyString("video-codec") ?: ""
        activeHwdec = hwdec
        activeVideoCodec = codec

        val decoderName = buildActiveDecoderName(hwdec, codec)
        mainHandler.post {
            engineListener?.onVideoDecoderInitialized(decoderName)
        }
    }


    private fun buildActiveDecoderName(hwdec: String = activeHwdec, codec: String = activeVideoCodec): String {
        // Issue #188: use the SHORT codec label, not mpv's video-codec
        // long name ("H.265 / HEVC (High Efficiency Video Coding)" has
        // parens of its own, which nested inside the fallback note's
        // parens). When the codec is not known yet (video-codec blank at
        // notify time), omit the label instead of printing "(unknown)" —
        // a later notifyDecoderChanged re-reads it once the track info
        // arrives.
        val label = MpxMediaCodecSelector.shortCodecLabel(codec)
        val decoder = when {
            hwdec == "mediacodec" -> "mediacodec"
            hwdec == "mediacodec-copy" -> "mediacodec-copy"
            hwdec == "no" || hwdec.isBlank() -> "software"
            else -> hwdec
        }
        return if (label != null) "$decoder ($label)" else decoder
    }


    private fun handleMpvEvent(eventId: Int, endFile: MpvPort.EndFile?) {
        synchronized(eventLock) {
            if (isReleased) return

            when (eventId) {
            MpvPort.MPV_EVENT_START_FILE -> {
                // Demuxer opened the file: the load got past issue into
                // libmpv. If the stage sticks here, the stall is inside
                // demux/decode/VO init, not in load issue or event delivery.
                lastMpvEvent = "START_FILE"
            }
            MpvPort.MPV_EVENT_SHUTDOWN -> {
                // Previously IGNORED: a core shutdown produced no event the
                // app acted on, so a dead core looked exactly like infinite
                // loading. Surface it as a real error so the manager clears
                // the splash (release() sets isReleased first, so normal
                // teardown never reaches here).
                lastMpvEvent = "SHUTDOWN"
                metricsTracker.recordHardError()
                mainHandler.post {
                    engineListener?.onError(
                        MpvPlaybackException("MPV player shut down unexpectedly${rejectedOptionsText()}")
                    )
                }
            }
            MpvPort.MPV_EVENT_FILE_LOADED -> {
                // Issue #258 / D-7: no active load means this FILE_LOADED
                // belongs to a load the user deliberately stopped —
                // stop() clears activeMediaUri, and a FILE_LOADED
                // generated before the stop command was processed can
                // still be delivered after it. Dropping it keeps the
                // stop from re-marking the file loaded and posting READY
                // for a session that no longer exists.
                val gen = currentLoadGeneration
                if (gen == 0L || gen != loadGeneration || activeMediaUri.isNullOrBlank()) {
                    Log.w(TAG, "Ignoring FILE_LOADED with no active load or superseded generation (gen=$gen, current=$loadGeneration)")
                    return
                }
                // Drop stale FILE_LOADED event if the file changed before FILE_LOADED arrived
                val loadedPath = try { port.getPropertyString("path") } catch (_: Exception) { null }
                val isStale = if (!loadedPath.isNullOrBlank() && !activeMediaUri.isNullOrBlank()) {
                    !isPathMatch(loadedPath, activeMediaUri)
                } else {
                    false
                }
                if (isStale) {
                    Log.w(TAG, "Ignoring stale FILE_LOADED for $loadedPath; currently loading $activeMediaUri")
                    return
                }
                if (gen != loadGeneration) {
                    Log.w(TAG, "Ignoring FILE_LOADED superseded during check (gen=$gen, current=$loadGeneration)")
                    return
                }

                fileLoadedForCurrentItem = true
                loadIssued = false
                // Issue #212: the fallback reload landed — duplicate
                // triggers for the old failure are behind us; a fresh
                // failure may fall back again.
                fallbackReloadPending = false
                lastMpvEvent = "FILE_LOADED"
                cachedPlaybackState = PlayerEngine.STATE_READY
                metricsTracker.recordReady()
                // Apply a seek that arrived before the file loaded (resume or
                // scrub during prepare) instead of dropping it.
                pendingSeekMs?.let { target ->
                    pendingSeekMs = null
                    try {
                        val dur = cachedDurationMs
                        val clamped = if (dur > 0L) target.coerceIn(0L, dur) else target.coerceAtLeast(0L)
                        port.command("seek", (clamped / 1000.0).toString(), resolveSeekMode())
                        cachedPositionMs = clamped
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed applying pending seek $target", e)
                    }
                }
                // Phase 4 step 3: the pending-subtitle dispatch and
                // the embedded auto-select live in MpvSubtitleRenderer
                // — see Host.onFileLoaded.
                val companionAudio = pendingAudioUri
                if (!companionAudio.isNullOrBlank()) {
                    pendingAudioUri = null
                    try {
                        port.command("audio-add", companionAudio, "select")
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed attaching companion audio stream", e)
                    }
                }
                host.onFileLoaded()
                notifyVideoSizeIfChanged()
                mainHandler.post {
                    engineListener?.onPlaybackStateChanged(PlayerEngine.STATE_READY)
                    engineListener?.onTracksChanged()
                    notifyDecoderChanged()
                }
            }
            MpvPort.MPV_EVENT_VIDEO_RECONFIG -> {
                // First video reconfig after a load is the first presented video
                // frame — the honest "first frame" signal on the mpv path.
                lastMpvEvent = "VIDEO_RECONFIG"
                metricsTracker.recordFirstFrame()
                notifyVideoSizeIfChanged()
                notifyDecoderChanged()
            }
            MpvPort.MPV_EVENT_END_FILE -> {
                lastMpvEvent = "END_FILE"
                loadIssued = false
                // A file that never loaded is a STARTUP failure, not a decoder
                // failure: previously this fell through every check (duration
                // is 0, eof flag unset) and playback died silently. Report it
                // with libmpv's own reason + last error log line when known.
                // Issue #187: only a REAL failure counts. A loadfile replace
                // ends the previous file with reason=stop before the new
                // file's FILE_LOADED arrives, and fileLoadedForCurrentItem
                // was just reset for the new load — reporting that stop as
                // 'could not play' showed a spurious error banner while the
                // new file then loaded and played fine. Benign reasons
                // (stop/quit/eof/redirect) are not startup failures.
                if (!fileLoadedForCurrentItem) {
                    val reason = endFile?.reason
                    val errCode = endFile?.error
                    // Issue D-9: reason=stop is benign regardless of errCode (e.g. stop interrupted loadfile).
                    val isBenignStop = reason == "stop" || (reason in setOf("quit", "eof", "redirect") && (errCode == null || errCode == 0L))
                    val isRealFailure = !isBenignStop
                    if (!isRealFailure) return
                    fallbackReloadPending = false
                    loadFailedForCurrentItem = true
                    val lastLog = synchronized(lastErrorLogs) { lastErrorLogs.lastOrNull() }
                    val detail = listOfNotNull(
                        reason?.let { "reason=$it" },
                        errCode?.let { "error=$it" },
                        lastLog,
                    ).joinToString("; ").ifBlank { "unknown libmpv error" } + rejectedOptionsText()
                    metricsTracker.recordHardError()
                    mainHandler.post {
                        engineListener?.onError(
                            MpvPlaybackException("MPV could not play this file ($detail)")
                        )
                    }
                    return
                }
                // Check if end of file was an error
                val eofReached = port.getPropertyBoolean("eof-reached") ?: false
                val isErrorReason = endFile?.reason == "error"
                if (!eofReached && ((cachedDurationMs > 0L && cachedPositionMs < cachedDurationMs - 1000L) || isErrorReason)) {
                    // Premature end-file or mid-stream error implies decoder or stream failure
                    mainHandler.post {
                        attemptDecoderFallback("Premature END_FILE event received from libmpv")
                    }
                }
            }
        }
    }
    }


    internal fun setListener(listener: PlayerEngine.Listener?) {
        this.engineListener = listener
        // Flush a captured init failure as soon as anyone is listening.
        pendingInitError?.let { err ->
            pendingInitError = null
            mainHandler.post { engineListener?.onError(err) }
        }
    }


    internal fun setSurfaceExiting(exiting: Boolean) {
        surfaceManager.isExiting = exiting
    }

    internal fun attachSurface(surface: Surface) {
        if (isReleased || surfaceManager.isExiting) return
        val queue = getCurrentQueue()
        val index = getCurrentMediaIndex()
        val willLoad = pendingLoad != null ||
            (mpvInitialized && !isReleased && !loadIssued && !fileLoadedForCurrentItem && !loadFailedForCurrentItem && queue.isNotEmpty() && index in queue.indices)
        surfaceManager.attachSurface(surface, willLoad)
        // Flush a load deferred for lack of surface (see load()). This is the
        // only path by which a video loadfile now runs: with a real surface
        // attached, so VO init cannot fail for want of an ANativeWindow.
        // Returns early so the legacy reload below cannot double-load.
        val pending = pendingLoad
        if (pending != null) {
            pendingLoad = null
            // Issue #273: a scrub parked by seekTo() while this load was
            // deferred belongs to this exact load — load() clears
            // pendingSeekMs at its top, so pass the parked position as
            // the resume position here, or the flush would reload at the
            // original resumeMs and the scrub would silently vanish
            // (dragging the seek bar during the loading splash did
            // nothing). pendingSeekMs is null unless parked after this
            // load was registered — a new load() clears it — so it can
            // never be a stale seek for a different item.
            load(pending.first, pending.second, pendingSeekMs ?: pending.third)
            // Issue #246: only resume if play was actually requested.
            // A pause during prepare (or a paused restore, which never
            // calls play()) must leave the file loaded but paused — the
            // old unconditional play() overrode the pause on every
            // surface recreate. cachedIsPlaying cannot gate this: it is
            // false while idle with no file loaded, even after play().
            if (playRequested) play()
            return
        }
        // Legacy load-before-surface recovery (kept as a safety net for loads
        // that ran surfaceless before this fix, e.g. engine switches): if the
        // current file never produced FILE_LOADED, retry it now that a
        // surface exists. No-op when the file already loaded (rotation, etc.)
        // or when a load is already in flight (Issue D-6).
        if (mpvInitialized && !isReleased && !loadIssued && !fileLoadedForCurrentItem && !loadFailedForCurrentItem && queue.isNotEmpty() && index in queue.indices) {
            load(queue, index, cachedPositionMs)
            // Issue #246: same gate as the deferred flush above.
            if (playRequested) play()
        }
    }


    /**
     * Surface size change (SurfaceHolder.Callback.surfaceChanged). mpv-android's
     * own BaseMPVView reports this as the "android-surface-size" property on
     * every change; MPx previously left surfaceChanged empty, so the android
     * gpu-context never learned the real surface size.
     */
    internal fun onSurfaceChanged(width: Int, height: Int) {
        if (!mpvInitialized || isReleased || surfaceManager.isExiting) return
        surfaceManager.onSurfaceChanged(width, height)
    }


    /**
     * SYNCHRONOUS detach barrier:
     * Set vo=null and detach the surface before returning so that libmpv terminates its
     * native rendering window handle before surfaceDestroyed returns.
     * Background audio continues playing with vo=null.
     */
    internal fun detachSurface(surface: Surface? = null) {
        surfaceManager.detachSurface(surface)
    }


    internal fun load(media: PlayableMedia, resumeMs: Long) {
        if (isReleased) return
        load(listOf(media), 0, resumeMs)
    }


    internal fun load(items: List<PlayableMedia>, startIndex: Int, resumeMs: Long) {
        if (isReleased) return
        if (volumeMutedForExit) {
            volumeMutedForExit = false
            try {
                port.setPropertyDouble("volume", 100.0)
            } catch (_: Exception) {
            }
        }
        if (items.isEmpty()) {
            // Issue #212: an empty queue is a fresh context — no current
            // item, so no fallback override or in-flight reload survives.
            fallbackHwdecStage = null
            fallbackReloadPending = false
            pendingLoad = null
            return
        }
        if (pendingLoad != null) {
            // Issue D-5: a fresh load overwriting an existing pendingLoad
            // drops any stale fallback override so it cannot leak to the new item.
            fallbackHwdecStage = null
            fallbackReloadPending = false
            pendingLoad = null
        }
        // Issue #221: drop the previous file's cached position/duration
        // NOW, before anything else reads them. They only update when the
        // new file's time-pos/duration property events arrive, so without
        // this the seek bar briefly shows the old file's time/duration,
        // a seek near a track change clamps to the OLD duration (seekTo
        // and the FILE_LOADED pending-seek clamp both trust
        // cachedDurationMs), and the END_FILE premature-failure check can
        // misread a stale duration. Placed here — before the
        // surface-deferral return below — so a deferred load also starts
        // clean, and before the fallback-stage block, which does not read
        // the caches. reloadForDecoderFallback reads cachedPositionMs
        // BEFORE calling load(), so this reset cannot eat its position.
        cachedPositionMs = resumeMs
        cachedDurationMs = 0L
        cachedBufferedMs = 0L
        cachedPlaybackState = PlayerEngine.STATE_IDLE
        cachedVideoWidth = 0
        cachedVideoHeight = 0
        fileLoadedForCurrentItem = false
        // Issue #199: a pending pin belongs to the item it was picked
        // for — a new load must never let it pin a track on this item.
        host.onLoadStarted()
        pendingSeekMs = null
        seekInFlight = false
        loadFailedForCurrentItem = false
        loadIssued = false
        lastMpvEvent = "none"
        val gen = ++loadGeneration
        currentLoadGeneration = gen
        // Tap time for tap-to-first-frame: load() is called at tap time
        // even when the actual loadfile is deferred for lack of surface.
        metricsTracker.recordLoadStarted()

        val targetIndex = startIndex.coerceIn(0, items.lastIndex)
        val targetItem = items[targetIndex]

        // ROOT-CAUSE FIX (mpv "never works at all"): playback is normally
        // started from the library BEFORE the player screen (and its
        // SurfaceView) exists. The old code fired loadfile immediately, and
        // with force-window=yes libmpv attempted VO init with no ANativeWindow
        // attached: the video chain failed, the file aborted with END_FILE,
        // and PlaybackCoordinator reported a failure before surfaceCreated ever
        // ran — so mpv never got a fair load. Now a VIDEO load with no surface
        // is deferred, not fired: attachSurface() flushes it the moment a
        // real surface exists. Audio loads are never deferred (no video
        // output is needed, so a missing surface cannot fail them).
        val hasSurface = surfaceManager.hasSurface
        if (targetItem.isVideo && !hasSurface) {
            if (surfaceManager.voIsNull) {
                // Background video playback (surface was detached to vo=null):
                // load immediately in audio-only mode so MiniPlayer and system
                // notification Next/Previous/EOF auto-advance work without
                // waiting for PlayerScreen to re-attach a surface.
                surfaceManager.prepareBackgroundAudioOnlyForLoad()
            } else {
                pendingLoad = Triple(items, targetIndex, resumeMs)
                mainHandler.post {
                    // Issue #283: no isAuto flag (it was always false).
                    engineListener?.onMediaItemTransition(targetIndex)
                }
                return
            }
        }

        // Issue #212: a fallback reload carries the stepped-down stage
        // through; a fresh load re-applies the user's mode and clears
        // any in-flight fallback (a new item is a new failure context).
        // The override is consumed only here, after the surface-deferral
        // check above, so a deferred fallback reload still carries it
        // when attachSurface() flushes it.
        val fallbackStage = fallbackHwdecStage
        fallbackHwdecStage = null
        if (fallbackStage != null) {
            // Keep the stepped-down decoder; decoderMode (the user's
            // setting) is untouched.
            currentDecoderStage = fallbackStage
            val hwdecVal = host.hwdecValueForStage(fallbackStage)
            try {
                port.setPropertyString("hwdec", hwdecVal)
            } catch (e: Exception) {
                Log.w(TAG, "Could not set fallback hwdec to $hwdecVal", e)
            }
        } else {
            val confHwdec = MpvConfigSync.parseMpvConf(host.loadSettings().mpvConf)
                .lastOrNull { it.first.equals("hwdec", ignoreCase = true) }
                ?.second
            if (!confHwdec.isNullOrBlank()) {
                try {
                    port.setPropertyString("hwdec", confHwdec)
                } catch (_: Exception) {
                    host.applyHwdecForMode(decoderMode)
                }
            } else {
                host.applyHwdecForMode(decoderMode)
            }
            fallbackReloadPending = false
        }

        // Issue #213/#219: resolve ONLY the target item here, from its
        // original URI, at load time — never the whole queue. The stored
        // queue (currentQueue) keeps the original content:// URIs, so
        // every re-load of this item (Next/Previous, seekTo(index),
        // decoder-mode reload, attach reload, auto-advance) opens a fresh
        // fd instead of reusing the dead one mpv closed when the stream
        // ended. Resolving here, after the surface check above, also means
        // a deferred load opens no fd at all until the surface exists.
        // activeMediaUri is the RESOLVED uri — the one loadfile is handed
        // — so the FILE_LOADED staleness checks keep matching.
        val resolvedTarget = fdOpener.resolveForEngine(targetItem)

        activeMediaId = resolvedTarget.id
        activeMediaUri = resolvedTarget.uri

        // Issue #372: the remembered external pick belongs to the item it
        // was picked for — a load of a different item must never let it
        // re-apply a track on this item. A same-item reload (decoder
        // fallback, Next/Previous back to it) keeps it: FILE_LOADED
        // re-dispatches the item's subtitles and re-arms it anyway.
        host.onLoadTargetResolved(resolvedTarget.id)

        // Issue #102: Queue pending external subtitles to dispatch only on MPV_EVENT_FILE_LOADED
        val subs = mutableListOf<PendingSubtitle>()
        resolvedTarget.subtitleUri?.let { subUri ->
            subs.add(PendingSubtitle(uri = subUri, flag = "select"))
        }
        resolvedTarget.externalSubtitles.forEach { ext ->
            // Issue #282: "select", not "auto" — like the legacy
            // subtitleUri above and both replaceMediaItem branches.
            // MPx never sets mpv's 'slang', so "auto" never selects the
            // track and the #189 auto-select else-branch in FILE_LOADED
            // is skipped whenever pendingSubtitles != null; the track
            // was loaded but never shown (notably on a restored queue
            // after process death).
            // Issue #470: detect the codepage here at load time, not
            // just at pick time — a subtitle picked before v0.4.54 was
            // persisted WITHOUT a codepage, so without this the
            // FILE_LOADED dispatch would set "auto" and garble it.
            // The raw uri is kept too: the resolved fd uri cannot be
            // opened for detection/transcoding at dispatch time.
            subs.add(
                PendingSubtitle(
                    uri = ext.uri,
                    flag = "select",
                    title = ext.name,
                    codepage = com.mpx.player.util.SubtitleUtils.codepageFor(context, ext.uri, ext.codepage),
                    rawUri = ext.uri,
                )
            )
        }
        // Issue #332: the previous pending subtitles were never dispatched
        // (their file never reached FILE_LOADED) — their descriptors are
        // still ours, so close them before overwriting, or they leak one
        // fd per abandoned subtitle until the process dies.
        pendingSubtitles?.let { fdOpener.closeFds(it.subtitles.map { sub -> sub.uri }) }
        pendingSubtitles = if (subs.isNotEmpty()) {
            PendingSubtitles(mediaUri = resolvedTarget.uri, mediaId = resolvedTarget.id, subtitles = subs)
        } else {
            null
        }

        // Issue #161 belt and braces: attachSurface() restores vo=gpu when
        // vo is null, but if a load ever runs while vo is still null (a
        // detach/attach path that skipped the restore), loadfile would decode
        // into the null VO — sound, no video, no error. A surface is attached
        // here (video loads without one were deferred above), so restoring
        // vo=gpu before loadfile is safe. Audio-only loads take this branch
        // too; the set is a no-op for them when vo is already gpu.
        val latestConf = host.loadSettings().mpvConf
        if (latestConf.isNotBlank() && latestConf != lastAppliedMpvConf) {
            applyMpvConfSync(latestConf)
        }
        surfaceManager.restoreVoIfNull("before loadfile")

        pendingAudioUri = resolvedTarget.audioUri
        try {
            port.command("playlist-clear")

            // Resume via libmpv's own start option, NOT via a post-load seek:
            // seeking on FILE_LOADED plays a 0:00 audio/video blip first.
            // mpv 0.38+ loadfile signature is url, flags, index, options —
            // the index slot MUST be an integer, which is exactly why the old
            // "start=..." in that slot was rejected ("must be an integer").
            // "-1" is the default index and carries the options argument.
            // pendingSeekMs stays reserved for user scrubs during prepare.
            if (resumeMs > 0L) {
                val startSec = (resumeMs / 1000.0).toString()
                cachedPositionMs = resumeMs
                port.command("loadfile", resolvedTarget.uri, "replace", "-1", "start=$startSec")
            } else {
                port.command("loadfile", resolvedTarget.uri, "replace")
            }

            // Issue #103: PlaybackCoordinator alone owns queue transitions. mpv holds
            // only the current active item; internal appends were redundant and
            // scrambled playlist order.

            // Note: mpv command() does NOT throw on a rejected command — a
            // bad loadfile fails silently in the log only (this hid the
            // "start=" rejection for a whole round). loadIssued therefore
            // means "command sent", and the preparing watchdog is the backstop
            // if no START_FILE/FILE_LOADED event follows.
            loadIssued = true
        } catch (e: Exception) {
            // A loadfile command failure is NOT a decoder-stage failure: stepping
            // HW->HW+->SW here only delayed the error. Report it directly so the
            // manager reports a real error message.
            Log.e(TAG, "Error loading media items in MPV", e)
            lastMpvEvent = "loadfile-failed"
            loadIssued = false
            metricsTracker.recordHardError()
            mainHandler.post {
                engineListener?.onError(
                    MpvPlaybackException("MPV could not load this file: ${e.message}${rejectedOptionsText()}")
                )
            }
        }

        mainHandler.post {
            // Issue #283: no isAuto flag (it was always false).
            engineListener?.onMediaItemTransition(targetIndex)
        }
    }


    internal fun play() {
        if (isReleased) return
        try {
            port.setPropertyBoolean("pause", false)
            // Issue #246: record the intent — attachSurface() consults
            // this when it flushes a not-yet-loaded file (cachedIsPlaying
            // is false while idle, so it cannot carry the intent).
            playRequested = true
            // Sync cachedIsPlaying when a file is already loaded and libmpv
            // confirms it is unpaused and active (e.g. when mpv suppresses a
            // duplicate property event after backgrounding or VO switch).
            // Never force cachedIsPlaying=true while idle or before FILE_LOADED.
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
            // Issue #246: clear the play intent, so a later surface
            // re-attach does not resume a file the user paused during
            // prepare.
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
        // A seek before FILE_LOADED (resume fired on transition, scrub during
        // prepare, or a seek while the load is still deferred for lack of
        // surface) must not vanish: park it and apply it on FILE_LOADED.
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
            applyMpvConfSync(confText)
        }
    }

    private fun applyMpvConfSync(confText: String) {
        lastAppliedMpvConf = confText
        for ((key, value) in MpvConfigSync.parseMpvConf(confText)) {
            if (key.equals("vo", ignoreCase = true) && value.isNotBlank()) {
                surfaceManager.preferredVo = value
            }
            try {
                if (key.equals("profile", ignoreCase = true)) {
                    port.command("apply-profile", value)
                } else {
                    try {
                        port.setPropertyString(key, value)
                    } catch (_: Exception) {
                        // Some options in libmpv only accept runtime updates via options/<name>
                        port.setPropertyString("options/$key", value)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed applying mpv.conf option $key=$value at runtime", e)
            }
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
        try {
            port.setPropertyDouble("speed", speed.toDouble())
            cachedSpeed = speed
            mainHandler.post { engineListener?.onPlaybackParametersChanged(speed) }
        } catch (e: Exception) {
            Log.e(TAG, "Error setting playback speed in MPV", e)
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
        pendingLoad = null
        pendingSeekMs = null
        pendingAudioUri = null
        activeMediaId = null
        activeMediaUri = null
        loadIssued = false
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
        fallbackReloadPending = false
        fallbackHwdecStage = null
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
                volumeMutedForExit = false
                port.setPropertyDouble("volume", 100.0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping MPV asynchronously", e)
        }
    }

    internal fun stop() {
        if (isReleased) return
        pendingLoad = null
        pendingSeekMs = null
        pendingAudioUri = null
        activeMediaId = null
        activeMediaUri = null
        loadIssued = false
        lastMpvEvent = "none"
        loadGeneration++
        currentLoadGeneration = 0L
        // Issue #258: a deliberate stop ends the loaded file AND the
        // queue — the stop itself generates an END_FILE (reason=stop,
        // eof-reached false), and with fileLoadedForCurrentItem still
        // set that falls into the premature-EOF check and fires a
        // spurious decoder fallback that reloads the stopped item at
        // the stop position. Clearing the flag here routes the
        // stop-generated END_FILE to the startup-failure branch, where
        // reason=stop is benign. Clearing the queue too: the fallback
        // reload and attachSurface()'s legacy reload both key on a
        // non-empty currentQueue, so clearing the flag alone would let
        // the next surface attach resurrect the stopped item. The
        // cached position/duration/buffer go too (same reset load()
        // does — issue #221), so the stopped item's time cannot leak
        // into a later state read, and the in-flight fallback override
        // is dropped so it cannot step a later load down a stage.
        fileLoadedForCurrentItem = false
        seekInFlight = false
        loadFailedForCurrentItem = false
        loadIssued = false
        cachedPositionMs = 0L
        cachedDurationMs = 0L
        cachedBufferedMs = 0L
        cachedVideoWidth = 0
        cachedVideoHeight = 0
        fallbackReloadPending = false
        fallbackHwdecStage = null
        try {
            port.command("stop")
            if (volumeMutedForExit) {
                volumeMutedForExit = false
                port.setPropertyDouble("volume", 100.0)
            }
            cachedIsPlaying = false
            // Issue #246: a deliberate stop ends the play intent too, so
            // a stale intent cannot auto-play a later paused restore if
            // a surface re-attaches while the old queue is still current
            // and the file never loaded.
            playRequested = false
            cachedPlaybackState = PlayerEngine.STATE_IDLE
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping MPV", e)
        }
    }


    /**
     * Releases native mpv resources.
     *
     * **Test-only lifecycle method (D-11).**
     * In production, the engine is intentionally process-lifetime.
     */
    @VisibleForTesting
    internal fun release() {
        if (isReleased) return
        lifecycleManager.release {
            pendingLoad = null
            pendingSeekMs = null
            // Issue #246: the engine is dead; no stale play intent survives it.
            playRequested = false
            activeMediaId = null
            activeMediaUri = null
            fileLoadedForCurrentItem = false
            loadIssued = false
            loadGeneration++
            currentLoadGeneration = 0L
            mainHandler.removeCallbacksAndMessages(null)
            detachSurface()
        }
    }


    internal fun seekToNextMediaItem() {
        if (isReleased) return
        if (hasNextMediaItem) {
            // Issue #305: resume only if it was playing — a paused
            // track stays paused (mirrors setDecoderMode /
            // reloadForDecoderFallback, and the previous-at-index-0
            // branch below, which seeks without playing). mpv's pause
            // property survives loadfile, so load() alone leaves the
            // next item paused; the unconditional play() was the only
            // thing resuming it. Skipping play() also leaves
            // playRequested false (pause() cleared it), so a
            // surface-deferred load stays paused when attachSurface()
            // flushes it.
            val wasPlaying = cachedIsPlaying
            val queue = getCurrentQueue()
            val next = getCurrentMediaIndex() + 1
            load(queue, next, 0L)
            if (wasPlaying) play()
        }
    }


    internal fun seekToPreviousMediaItem() {
        if (isReleased) return
        if (hasPreviousMediaItem) {
            // Issue #305: same paused-state preservation as
            // seekToNextMediaItem above.
            val wasPlaying = cachedIsPlaying
            val queue = getCurrentQueue()
            val prev = getCurrentMediaIndex() - 1
            load(queue, prev, 0L)
            if (wasPlaying) play()
        } else {
            seekTo(0L)
        }
    }


    internal val currentPosition: Long
        get() = cachedPositionMs


    /**
     * Issue #225: display size of the current video, read live from mpv's
     * `dwidth`/`dheight` (aspect-corrected display size, not raw coded
     * size) — the PiP aspect-ratio source of truth. 0 when mpv is not
     * initialized or no video is loaded; never a guessed size.
     */
    private fun notifyVideoSizeIfChanged() {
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
        get() = if (!mpvInitialized || isReleased) {
            0
        } else {
            try {
                val outDw = port.getPropertyInt("video-out-params/dw")?.takeIf { it > 0 }
                outDw ?: port.getPropertyInt("dwidth")?.coerceAtLeast(0) ?: 0
            } catch (_: Exception) {
                0
            }
        }


    internal val videoHeight: Int
        get() = if (!mpvInitialized || isReleased) {
            0
        } else {
            try {
                val outDh = port.getPropertyInt("video-out-params/dh")?.takeIf { it > 0 }
                outDh ?: port.getPropertyInt("dheight")?.coerceAtLeast(0) ?: 0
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


    internal fun getLoadStage(): MpvLoadStage {
        val surfaceAttached = surfaceManager.hasSurface
        return MpvLoadStage(
            initialized = mpvInitialized && pendingInitError == null,
            surfaceAttached = surfaceAttached,
            loadIssued = loadIssued,
            lastEvent = lastMpvEvent,
        )
    }


    internal fun getPlaybackMetrics(): EnginePlaybackMetrics = metricsTracker.getPlaybackMetrics()
}
