package com.mpx.player.playback.engine

import android.content.Context
import android.util.Log
import com.mpx.player.playback.MpvLogFile

/**
 * Translates raw libmpv property changes, lifecycle events, and log messages
 * into [MpvCoreEngine] state updates and [PlayerEngine.Listener] callbacks.
 */
internal class MpvEventDispatcher(
    private val appContext: Context,
    private val port: MpvPort,
    private val mainHandler: EngineHandler,
    private val host: MpvCoreEngine.Host,
    private val surfaceManager: MpvSurfaceManager,
    private val metricsTracker: MpvMetricsTracker,
    private val decoderFallback: MpvDecoderFallback,
    private val core: MpvCoreEngine,
) {
    companion object {
        private const val TAG = "MpvPlayerEngine"
        private const val MPV_LOG_LEVEL_WARN = 20
        private const val MAX_ERROR_LOGS = 10
        private const val PREMATURE_EOF_MARGIN_MS = 1_000L
    }

    /** Last error/warning log lines from libmpv (capped); surfaced when a file fails to load. */
    private val lastErrorLogs: ArrayDeque<String> = ArrayDeque()

    fun clearErrorLogs() {
        synchronized(lastErrorLogs) {
            lastErrorLogs.clear()
        }
    }

    val eventObserver: MpvPort.EventObserver = object : MpvPort.EventObserver {
        override fun eventProperty(property: String) {
            handlePropertyUpdate(property)
        }

        override fun event(eventId: Int, endFile: MpvPort.EndFile?) {
            handleMpvEvent(eventId, endFile)
        }
    }

    val logObserver: MpvPort.LogObserver = MpvPort.LogObserver { prefix, level, text ->
        if (core.isReleased) return@LogObserver
        MpvLogFile.append(appContext, prefix, level, text)
        if (level <= MPV_LOG_LEVEL_WARN) {
            Log.w(TAG, "[$prefix] $text")
            synchronized(lastErrorLogs) {
                lastErrorLogs.addLast("[$prefix] ${text.trim()}")
                while (lastErrorLogs.size > MAX_ERROR_LOGS) lastErrorLogs.removeFirst()
            }
            if (prefix.equals("mediacodec", ignoreCase = true) &&
                (text.contains("failed", ignoreCase = true) || text.contains("error", ignoreCase = true))
            ) {
                mainHandler.post {
                    if (core.isReleased) return@post
                    core.attemptDecoderFallback("Mediacodec error: $text")
                }
            }
        }
    }

    private fun handlePropertyUpdate(property: String) {
        synchronized(core.eventLock) {
            if (core.isReleased) return

            when (property) {
                "time-pos" -> {
                    val sec = port.getPropertyDouble("time-pos") ?: 0.0
                    val reportedMs = (sec * 1000).toLong().coerceAtLeast(0L)
                    if (!core.seekInFlight) {
                        core.cachedPositionMs = reportedMs
                    }
                    if (surfaceManager.voIsNull) {
                        surfaceManager.restoreVoIfNull("time-pos")
                    }
                    metricsTracker.recordPositionUpdate(core.cachedPositionMs)
                }
                "seeking" -> {
                    val seeking = port.getPropertyBoolean("seeking") ?: false
                    core.seekInFlight = seeking
                    if (!seeking) {
                        port.getPropertyDouble("time-pos")?.let { sec ->
                            core.cachedPositionMs = (sec * 1000).toLong().coerceAtLeast(0L)
                        }
                    }
                }
                "paused-for-cache" -> {
                    val buffering = port.getPropertyBoolean("paused-for-cache") ?: false
                    if (core.fileLoadedForCurrentItem && core.cachedPlaybackState != PlayerEngine.STATE_ENDED) {
                        val nextState = if (buffering) PlayerEngine.STATE_BUFFERING else PlayerEngine.STATE_READY
                        if (nextState != core.cachedPlaybackState) {
                            core.cachedPlaybackState = nextState
                            mainHandler.post { core.listener?.onPlaybackStateChanged(nextState) }
                        }
                    }
                }
                "vo" -> {
                    surfaceManager.onVoPropertyChanged()
                }
                "duration" -> {
                    val sec = port.getPropertyDouble("duration") ?: 0.0
                    core.cachedDurationMs = (sec * 1000).toLong().coerceAtLeast(0L)
                }
                "demuxer-cache-time" -> {
                    val sec = port.getPropertyDouble("demuxer-cache-time") ?: 0.0
                    core.cachedBufferedMs = (sec * 1000).toLong().coerceAtLeast(0L)
                }
                "pause", "idle-active" -> {
                    val isPaused = port.getPropertyBoolean("pause") ?: false
                    val isIdle = port.getPropertyBoolean("idle-active") ?: false
                    val playing = !isPaused && !isIdle
                    if (core.cachedIsPlaying != playing) {
                        core.cachedIsPlaying = playing
                        mainHandler.post {
                            core.listener?.onIsPlayingChanged(playing)
                        }
                    }
                }
                "speed" -> {
                    val speed = port.getPropertyDouble("speed")?.toFloat() ?: 1.0f
                    if (core.cachedSpeed != speed) {
                        core.cachedSpeed = speed
                        mainHandler.post {
                            core.listener?.onPlaybackParametersChanged(speed)
                        }
                    }
                }
                "dwidth", "dheight", "video-out-params/dw", "video-out-params/dh" -> {
                    core.notifyVideoSizeIfChanged()
                }
                "hwdec-current", "video-codec" -> {
                    if (core.fileLoadedForCurrentItem) {
                        decoderFallback.notifyDecoderChanged(expectedGeneration = core.loadGeneration)
                    }
                }
                "track-list" -> {
                    host.onTrackListChanged()
                }
                "sub-text" -> {
                    val text = port.getPropertyString("sub-text").orEmpty()
                    if (core.cachedSubtitleText != text) {
                        core.cachedSubtitleText = text
                        mainHandler.post {
                            core.listener?.onSubtitleTextChanged(text)
                        }
                    }
                }
                "secondary-sub-text" -> {
                    val text = port.getPropertyString("secondary-sub-text").orEmpty()
                    if (core.cachedSecondarySubtitleText != text) {
                        core.cachedSecondarySubtitleText = text
                        mainHandler.post {
                            core.listener?.onSecondarySubtitleTextChanged(text)
                        }
                    }
                }
                "eof-reached" -> {
                    val eof = port.getPropertyBoolean("eof-reached") ?: false
                    if (eof) {
                        core.cachedPlaybackState = PlayerEngine.STATE_ENDED
                        mainHandler.post {
                            core.listener?.onPlaybackStateChanged(PlayerEngine.STATE_ENDED)
                        }
                    } else if (core.cachedPlaybackState == PlayerEngine.STATE_ENDED &&
                        core.fileLoadedForCurrentItem
                    ) {
                        core.cachedPlaybackState = PlayerEngine.STATE_READY
                        mainHandler.post {
                            core.listener?.onPlaybackStateChanged(PlayerEngine.STATE_READY)
                        }
                    }
                }
            }
        }
    }

    private fun handleMpvEvent(eventId: Int, endFile: MpvPort.EndFile?) {
        synchronized(core.eventLock) {
            if (core.isReleased) return

            when (eventId) {
                MpvPort.MPV_EVENT_START_FILE -> {
                    core.lastMpvEvent = "START_FILE"
                    core.clearCachedSubtitleText()
                }
                MpvPort.MPV_EVENT_SHUTDOWN -> {
                    core.lastMpvEvent = "SHUTDOWN"
                    metricsTracker.recordHardError()
                    mainHandler.post {
                        core.listener?.onError(
                            MpvPlaybackException("MPV player shut down unexpectedly${core.rejectedOptionsText()}")
                        )
                    }
                }
                MpvPort.MPV_EVENT_FILE_LOADED -> {
                    handleFileLoaded()
                }
                MpvPort.MPV_EVENT_VIDEO_RECONFIG -> {
                    core.lastMpvEvent = "VIDEO_RECONFIG"
                    metricsTracker.recordFirstFrame()
                    core.notifyVideoSizeIfChanged()
                    if (core.fileLoadedForCurrentItem) {
                        decoderFallback.notifyDecoderChanged(expectedGeneration = core.loadGeneration)
                    }
                }
                MpvPort.MPV_EVENT_END_FILE -> {
                    handleEndFile(endFile)
                }
            }
        }
    }

    private fun handleFileLoaded() {
        val gen = core.currentLoadGeneration
        if (gen == 0L || gen != core.loadGeneration || core.activeMediaUri.isNullOrBlank()) {
            Log.w(TAG, "Ignoring FILE_LOADED with no active load or superseded generation (gen=$gen, current=${core.loadGeneration})")
            return
        }
        val loadedPath = try { port.getPropertyString("path") } catch (_: Exception) { null }
        val isStale = if (!core.activeLoadRedirected && !loadedPath.isNullOrBlank() && !core.activeMediaUri.isNullOrBlank()) {
            !MpvCoreEngine.isPathMatch(loadedPath, core.activeMediaUri)
        } else {
            false
        }
        if (isStale) {
            Log.w(TAG, "Ignoring stale FILE_LOADED for $loadedPath; currently loading ${core.activeMediaUri}")
            return
        }
        if (core.activeLoadRedirected && !loadedPath.isNullOrBlank()) {
            core.activeMediaUri = loadedPath
        }
        if (gen != core.loadGeneration) {
            Log.w(TAG, "Ignoring FILE_LOADED superseded during check (gen=$gen, current=${core.loadGeneration})")
            return
        }

        core.fileLoadedForCurrentItem = true
        core.loadIssued = false
        core.surfacelessBackgroundVideoLoad = null
        decoderFallback.fallbackReloadPending = false
        core.lastMpvEvent = "FILE_LOADED"
        core.cachedPlaybackState = PlayerEngine.STATE_READY
        metricsTracker.recordReady()

        core.pendingSeekMs?.let { target ->
            core.pendingSeekMs = null
            try {
                val dur = core.cachedDurationMs
                val clamped = if (dur > 0L) target.coerceIn(0L, dur) else target.coerceAtLeast(0L)
                port.command("seek", (clamped / 1000.0).toString(), core.resolveSeekMode())
                core.cachedPositionMs = clamped
            } catch (e: Exception) {
                Log.w(TAG, "Failed applying pending seek $target", e)
            }
        }
        val companionAudio = core.pendingAudioUri
        if (!companionAudio.isNullOrBlank()) {
            core.pendingAudioUri = null
        }
        host.onFileLoaded()
        core.notifyVideoSizeIfChanged()
        mainHandler.post {
            if (core.isReleased || gen != core.loadGeneration) return@post
            core.listener?.onPlaybackStateChanged(PlayerEngine.STATE_READY)
            core.listener?.onTracksChanged()
            decoderFallback.notifyDecoderChanged(expectedGeneration = gen)
        }
        if (!companionAudio.isNullOrBlank()) {
            try {
                core.companionAudioExecutor.execute {
                    if (core.isReleased || gen != core.loadGeneration) return@execute
                    try {
                        port.command("audio-add", companionAudio, "select")
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed attaching companion audio stream", e)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed scheduling companion audio stream", e)
            }
        }
    }

    private fun handleEndFile(endFile: MpvPort.EndFile?) {
        core.lastMpvEvent = "END_FILE"
        core.loadIssued = false
        core.clearCachedSubtitleText()
        if (!core.fileLoadedForCurrentItem) {
            val reason = endFile?.reason
            val errCode = endFile?.error
            if (reason == "redirect" && (errCode == null || errCode == 0L)) {
                core.activeLoadRedirected = true
                return
            }
            val isBenignStop = reason == "stop" || (reason in setOf("quit", "eof") && (errCode == null || errCode == 0L))
            if (isBenignStop) return
            val deferredBackgroundLoad = core.surfacelessBackgroundVideoLoad
            val isNoStreamsSelected = synchronized(lastErrorLogs) {
                lastErrorLogs.any { it.contains("No video or audio streams selected", ignoreCase = true) }
            }
            if (deferredBackgroundLoad != null && reason == "error" && isNoStreamsSelected) {
                core.surfacelessBackgroundVideoLoad = null
                val gen = core.loadGeneration
                if (surfaceManager.hasSurface) {
                    mainHandler.post {
                        if (core.isReleased || gen != core.loadGeneration) return@post
                        core.load(
                            deferredBackgroundLoad.first,
                            deferredBackgroundLoad.second,
                            core.pendingSeekMs ?: deferredBackgroundLoad.third,
                        )
                        if (core.playRequested) core.play()
                    }
                } else {
                    core.pendingLoad = deferredBackgroundLoad
                }
                return
            }
            core.surfacelessBackgroundVideoLoad = null
            decoderFallback.fallbackReloadPending = false
            core.loadFailedForCurrentItem = true
            val lastLog = synchronized(lastErrorLogs) { lastErrorLogs.lastOrNull() }
            val detail = listOfNotNull(
                reason?.let { "reason=$it" },
                errCode?.let { "error=$it" },
                lastLog,
            ).joinToString("; ").ifBlank { "unknown libmpv error" } + core.rejectedOptionsText()
            metricsTracker.recordHardError()
            mainHandler.post {
                core.listener?.onError(
                    MpvPlaybackException("MPV could not play this file ($detail)")
                )
            }
            return
        }
        val eofReached = port.getPropertyBoolean("eof-reached") ?: false
        val isErrorReason = endFile?.reason == "error"
        if (!eofReached && ((core.cachedDurationMs > 0L && core.cachedPositionMs < core.cachedDurationMs - PREMATURE_EOF_MARGIN_MS) || isErrorReason)) {
            mainHandler.post {
                core.attemptDecoderFallback("Premature END_FILE event received from libmpv")
            }
        }
    }
}
