package com.mpx.player.playback.engine

import android.content.Context
import android.util.Log
import android.view.Surface
import com.mpx.player.playback.MpvFdOpener
import com.mpx.player.network.YouTubeStreamExtractor
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.util.SubtitleUtils

/**
 * Orchestrates media loading (`loadfile`), surface-deferred load flushing,
 * fd resolution, pending subtitle queueing, and runtime `mpv.conf` application.
 */
internal class MpvMediaLoader(
    private val context: Context,
    private val port: MpvPort,
    private val mainHandler: EngineHandler,
    private val host: MpvCoreEngine.Host,
    private val surfaceManager: MpvSurfaceManager,
    private val fdOpener: MpvFdOpener,
    private val metricsTracker: MpvMetricsTracker,
    private val decoderFallback: MpvDecoderFallback,
    private val core: MpvCoreEngine,
) {
    companion object {
        private const val TAG = "MpvPlayerEngine"
    }

    /** A video load deferred because no surface exists yet; flushed by [attachSurface]. */
    @Volatile
    var pendingLoad: Triple<List<PlayableMedia>, Int, Long>? = null

    @Volatile
    var pendingAudioUri: String? = null

    @Volatile
    private var lastAppliedMpvConf: String? = null

    fun clearPendingLoad() {
        pendingLoad = null
        pendingAudioUri = null
    }

    fun attachSurface(surface: Surface) {
        if (core.isReleased || surfaceManager.isExiting) return
        val queue = host.getCurrentQueue()
        val index = host.getCurrentMediaIndex()
        val willLoad = pendingLoad != null ||
            (core.mpvInitialized && !core.isReleased && !core.loadIssued && !core.fileLoadedForCurrentItem && !core.loadFailedForCurrentItem && queue.isNotEmpty() && index in queue.indices)
        surfaceManager.attachSurface(surface, willLoad)

        val pending = pendingLoad
        if (pending != null) {
            pendingLoad = null
            load(pending.first, pending.second, core.pendingSeekMs ?: pending.third)
            if (core.playRequested) core.play()
            return
        }

        if (core.mpvInitialized && !core.isReleased && !core.loadIssued && !core.fileLoadedForCurrentItem && !core.loadFailedForCurrentItem && queue.isNotEmpty() && index in queue.indices) {
            load(queue, index, core.cachedPositionMs)
            if (core.playRequested) core.play()
        }
    }

    fun load(items: List<PlayableMedia>, startIndex: Int, resumeMs: Long) {
        if (core.isReleased) return
        core.restoreVolumeIfMutedForExit()

        if (items.isEmpty()) {
            decoderFallback.clearOnEmptyQueueOrStop()
            pendingLoad = null
            return
        }
        if (pendingLoad != null) {
            decoderFallback.clearOnEmptyQueueOrStop()
            pendingLoad = null
        }

        val hasActiveBackgroundVideoSession = surfaceManager.voIsNull &&
            !core.activeMediaUri.isNullOrBlank() &&
            core.activeItemIsVideoPlayback

        core.resetStateForLoad(resumeMs)
        host.onLoadStarted()
        val gen = ++core.loadGeneration
        core.currentLoadGeneration = gen
        metricsTracker.recordLoadStarted()

        val targetIndex = startIndex.coerceIn(0, items.lastIndex)
        val targetItem = items[targetIndex]

        if (targetItem.isVideoPlayback && !surfaceManager.hasSurface) {
            if (hasActiveBackgroundVideoSession) {
                surfaceManager.prepareBackgroundAudioOnlyForLoad()
                core.surfacelessBackgroundVideoLoad = Triple(items, targetIndex, resumeMs)
            } else {
                pendingLoad = Triple(items, targetIndex, resumeMs)
                mainHandler.post {
                    core.listener?.onMediaItemTransition(targetIndex)
                }
                return
            }
        } else if (targetItem.isVideoPlayback && surfaceManager.hasSurface) {
            surfaceManager.restoreVidForVideoLoad()
        }

        applyHwdecForLoad()

        val resolvedTarget = fdOpener.resolveForEngine(targetItem)
        core.activeMediaId = resolvedTarget.id
        core.activeMediaUri = resolvedTarget.uri
        core.activeItemIsVideoPlayback = targetItem.isVideoPlayback
        host.onLoadTargetResolved(resolvedTarget.id)

        queuePendingSubtitles(resolvedTarget)

        val latestConf = host.loadSettings().mpvConf
        if (latestConf.isNotBlank() && latestConf != lastAppliedMpvConf) {
            applyMpvConfSync(latestConf)
        }
        if (targetItem.playAsAudioOnly) {
            surfaceManager.prepareAudioOnlyVideoForLoad()
        } else {
            surfaceManager.restoreVoIfNull("before loadfile")
        }

        if (YouTubeStreamExtractor.isYouTubeUrl(resolvedTarget.uri)) {
            core.loadIssued = true
            extractAndLoadYouTube(
                targetItem = resolvedTarget,
                resumeMs = resumeMs,
                expectedGen = gen,
            )
        } else {
            pendingAudioUri = resolvedTarget.audioUri
            issueLoadFileCommand(
                uri = resolvedTarget.uri,
                resumeMs = resumeMs,
                isPlaylist = resolvedTarget.isPlaylist,
                httpUserAgent = resolvedTarget.httpUserAgent,
                httpReferrer = resolvedTarget.httpReferrer,
            )
        }

        mainHandler.post {
            core.listener?.onMediaItemTransition(targetIndex)
        }
    }

    private fun applyHwdecForLoad() {
        val fallbackStage = decoderFallback.consumeFallbackStage()
        if (fallbackStage != null) {
            decoderFallback.currentDecoderStage = fallbackStage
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
                    host.applyHwdecForMode(core.decoderMode)
                }
            } else {
                host.applyHwdecForMode(core.decoderMode)
            }
            decoderFallback.fallbackReloadPending = false
        }
    }

    private fun queuePendingSubtitles(resolvedTarget: PlayableMedia) {
        val subs = mutableListOf<PendingSubtitle>()
        resolvedTarget.subtitleUri?.let { subUri ->
            subs.add(PendingSubtitle(uri = subUri, flag = "select"))
        }
        resolvedTarget.externalSubtitles.forEach { ext ->
            subs.add(
                PendingSubtitle(
                    uri = ext.uri,
                    flag = "select",
                    title = ext.name,
                    codepage = SubtitleUtils.codepageFor(context, ext.uri, ext.codepage),
                    rawUri = ext.uri,
                )
            )
        }
        core.pendingSubtitles?.let { fdOpener.closeFds(it.subtitles.map { sub -> sub.uri }) }
        core.pendingSubtitles = if (subs.isNotEmpty()) {
            PendingSubtitles(mediaUri = resolvedTarget.uri, mediaId = resolvedTarget.id, subtitles = subs)
        } else {
            null
        }
    }

    private fun extractAndLoadYouTube(
        targetItem: PlayableMedia,
        resumeMs: Long,
        expectedGen: Long,
    ) {
        val thread = Thread(
            {
                val result = YouTubeStreamExtractor.extract(targetItem.uri)
                if (core.isReleased || core.loadGeneration != expectedGen) return@Thread
                result.onSuccess { media ->
                    val selected = if (targetItem.isAudioPlayback) {
                        media.options.firstOrNull { it.isAudioOnly } ?: media.options.firstOrNull()
                    } else {
                        media.options.firstOrNull { !it.isAudioOnly } ?: media.options.firstOrNull()
                    }
                    if (selected == null) {
                        reportLoadFailure("No playable streams found for this YouTube link")
                        return@onSuccess
                    }
                    if (core.isReleased || core.loadGeneration != expectedGen) return@onSuccess
                    core.activeMediaUri = selected.videoUrl
                    pendingAudioUri = selected.audioUrl
                    issueLoadFileCommand(
                        uri = selected.videoUrl,
                        resumeMs = resumeMs,
                        isPlaylist = false,
                        httpUserAgent = targetItem.httpUserAgent,
                        httpReferrer = targetItem.httpReferrer,
                    )
                }.onFailure { err ->
                    if (core.isReleased || core.loadGeneration != expectedGen) return@onFailure
                    reportLoadFailure(err.message ?: "Failed to extract YouTube stream")
                }
            },
            "mpx-yt-extract-$expectedGen",
        )
        thread.isDaemon = true
        thread.start()
    }

    private fun reportLoadFailure(message: String) {
        core.lastMpvEvent = "loadfile-failed"
        core.loadIssued = false
        core.loadFailedForCurrentItem = true
        metricsTracker.recordHardError()
        mainHandler.post {
            if (core.isReleased) return@post
            core.listener?.onError(
                MpvPlaybackException("MPV could not load this file: $message${core.rejectedOptionsText()}")
            )
        }
    }

    private fun applyStreamHttpHeaders(
        uri: String,
        customUserAgent: String? = null,
        customReferrer: String? = null,
    ) {
        val isGoogleVideo = uri.contains(".googlevideo.com", ignoreCase = true)
        val userAgent = customUserAgent?.takeIf { it.isNotBlank() }
            ?: if (isGoogleVideo) YouTubeStreamExtractor.USER_AGENT else ""
        val referrer = customReferrer?.takeIf { it.isNotBlank() }
            ?: if (isGoogleVideo) "https://www.youtube.com/" else ""
        try {
            port.setPropertyString("user-agent", userAgent)
            port.setPropertyString("referrer", referrer)
        } catch (_: Exception) {
            // Non-fatal on mocked/uninitialized ports
        }
    }

    private fun issueLoadFileCommand(
        uri: String,
        resumeMs: Long,
        isPlaylist: Boolean = false,
        httpUserAgent: String? = null,
        httpReferrer: String? = null,
    ) {
        try {
            applyStreamHttpHeaders(uri, customUserAgent = httpUserAgent, customReferrer = httpReferrer)
            port.command("playlist-clear")
            if (isPlaylist) {
                core.activeLoadRedirected = true
                port.command("loadlist", uri, "replace")
            } else if (resumeMs > 0L) {
                val startSec = (resumeMs / 1000.0).toString()
                core.cachedPositionMs = resumeMs
                port.command("loadfile", uri, "replace", "-1", "start=$startSec")
            } else {
                port.command("loadfile", uri, "replace")
            }
            core.loadIssued = true
        } catch (e: Exception) {
            Log.e(TAG, "Error loading media items in MPV", e)
            core.lastMpvEvent = "loadfile-failed"
            core.loadIssued = false
            metricsTracker.recordHardError()
            mainHandler.post {
                core.listener?.onError(
                    MpvPlaybackException("MPV could not load this file: ${e.message}${core.rejectedOptionsText()}")
                )
            }
        }
    }

    fun applyMpvConfSync(confText: String) {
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
                        port.setPropertyString("options/$key", value)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed applying mpv.conf option $key=$value at runtime", e)
            }
        }
    }
}
