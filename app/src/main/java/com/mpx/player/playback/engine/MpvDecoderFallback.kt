package com.mpx.player.playback.engine

import android.util.Log
import com.mpx.player.playback.DecoderMode
import com.mpx.player.playback.MpxMediaCodecSelector
import com.mpx.player.playback.PlayableMedia

/**
 * Manages the hardware-to-software decoder fallback chain (`HW -> HW+ -> SW -> hard error`)
 * and reports the active decoder + codec label to [PlayerEngine.Listener].
 */
internal class MpvDecoderFallback(
    initialDecoderMode: DecoderMode,
    private val port: MpvPort,
    private val mainHandler: EngineHandler,
    private val metricsTracker: MpvMetricsTracker,
    private val listenerProvider: () -> PlayerEngine.Listener?,
    private val loadGenerationProvider: () -> Long = { 0L },
) {
    companion object {
        private const val TAG = "MpvPlayerEngine"
    }

    @Volatile
    var currentDecoderStage: MpvCoreEngine.DecoderStage = stageForMode(initialDecoderMode)

    /**
     * Issue #212: the hwdec stage the fallback stepped down to, carried through the fallback reload.
     * Consumed inside `load()` only once it proceeds to apply hwdec, so a surface-deferred reload
     * still carries it when `attachSurface()` flushes it. Cleared by explicit `setDecoderMode`.
     */
    @Volatile
    var fallbackHwdecStage: MpvCoreEngine.DecoderStage? = null

    /**
     * Issue #212: true while a fallback reload is in flight (loadfile issued, FILE_LOADED not yet
     * arrived) so duplicate triggers for the same failure step down at most once.
     */
    @Volatile
    var fallbackReloadPending: Boolean = false

    private var activeHwdec: String = ""
    private var activeVideoCodec: String = ""

    fun clearOnEmptyQueueOrStop() {
        fallbackHwdecStage = null
        fallbackReloadPending = false
    }

    fun consumeFallbackStage(): MpvCoreEngine.DecoderStage? {
        val stage = fallbackHwdecStage
        fallbackHwdecStage = null
        return stage
    }

    fun notifyDecoderChanged(expectedGeneration: Long? = null) {
        if (expectedGeneration != null && expectedGeneration != loadGenerationProvider()) {
            return
        }
        val hwdec = port.getPropertyString("hwdec-current")?.trim() ?: ""
        val codec = port.getPropertyString("video-codec")?.trim() ?: ""
        // Skip pre-init, teardown, or audio-only states where no video codec or hwdec
        // property has been populated yet (libmpv reports "no" for active SW decoding, not blank).
        if (codec.isEmpty() || hwdec.isEmpty()) return
        activeHwdec = hwdec
        activeVideoCodec = codec

        val decoderName = buildActiveDecoderName(hwdec, codec)
        mainHandler.post {
            if (expectedGeneration != null && expectedGeneration != loadGenerationProvider()) {
                return@post
            }
            listenerProvider()?.onVideoDecoderInitialized(decoderName)
        }
    }

    private fun buildActiveDecoderName(
        hwdec: String = activeHwdec,
        codec: String = activeVideoCodec,
    ): String {
        val label = MpxMediaCodecSelector.shortCodecLabel(codec)
        val decoder = when {
            hwdec == "mediacodec" -> "mediacodec"
            hwdec == "mediacodec-copy" -> "mediacodec-copy"
            hwdec == "no" || hwdec.isBlank() -> "software"
            else -> hwdec
        }
        return if (label != null) "$decoder ($label)" else decoder
    }

    /**
     * Steps down one decoder stage (`HW -> HW+ -> SW`) or emits a hard [MpvPlaybackException]
     * once SW decoding fails.
     */
    fun attemptDecoderFallback(
        reason: String,
        isReleased: Boolean,
        fileLoadedForCurrentItem: Boolean,
        queue: List<PlayableMedia>,
        reloadForFallback: () -> Unit,
    ) {
        if (isReleased || !fileLoadedForCurrentItem || queue.isEmpty()) {
            Log.d(TAG, "Decoder fallback ignored; nothing loaded or released ($reason)")
            return
        }
        if (fallbackReloadPending) {
            Log.d(TAG, "Decoder fallback already reloading; ignoring duplicate trigger ($reason)")
            return
        }
        val codec = port.getPropertyString("video-codec") ?: activeVideoCodec.ifBlank { "unknown" }
        when (currentDecoderStage) {
            MpvCoreEngine.DecoderStage.HW -> stepDown(
                nextStage = MpvCoreEngine.DecoderStage.HW_PLUS,
                hwdecValue = "mediacodec-copy",
                logMessage = "HW mediacodec failed for $codec ($reason). Stepping down to HW+ (mediacodec-copy)...",
                failurePrefix = "Failed to switch to mediacodec-copy",
                isReleased = isReleased,
                fileLoadedForCurrentItem = fileLoadedForCurrentItem,
                queue = queue,
                reloadForFallback = reloadForFallback,
            )
            MpvCoreEngine.DecoderStage.HW_PLUS -> stepDown(
                nextStage = MpvCoreEngine.DecoderStage.SW,
                hwdecValue = "no",
                logMessage = "HW+ mediacodec-copy failed for $codec ($reason). Stepping down to SW (hwdec=no)...",
                failurePrefix = "Failed to switch to SW",
                isReleased = isReleased,
                fileLoadedForCurrentItem = fileLoadedForCurrentItem,
                queue = queue,
                reloadForFallback = reloadForFallback,
            )
            MpvCoreEngine.DecoderStage.SW -> {
                metricsTracker.recordHardError()
                Log.e(TAG, "SW decoding failed for codec $codec ($reason). Escalating to hard engine fallback.")
                val exception = MpvPlaybackException(
                    message = "MPV playback failed for codec '$codec' after exhausting HW, HW+, and SW decoders: $reason",
                    codecName = codec,
                )
                mainHandler.post {
                    listenerProvider()?.onError(exception)
                }
            }
        }
    }

    private fun stepDown(
        nextStage: MpvCoreEngine.DecoderStage,
        hwdecValue: String,
        logMessage: String,
        failurePrefix: String,
        isReleased: Boolean,
        fileLoadedForCurrentItem: Boolean,
        queue: List<PlayableMedia>,
        reloadForFallback: () -> Unit,
    ) {
        metricsTracker.recordDecoderFallback()
        Log.w(TAG, logMessage)
        currentDecoderStage = nextStage
        try {
            port.setPropertyString("hwdec", hwdecValue)
            reloadForFallback()
        } catch (e: Exception) {
            attemptDecoderFallback(
                reason = "$failurePrefix: ${e.message}",
                isReleased = isReleased,
                fileLoadedForCurrentItem = fileLoadedForCurrentItem,
                queue = queue,
                reloadForFallback = reloadForFallback,
            )
        }
    }

    private fun stageForMode(mode: DecoderMode): MpvCoreEngine.DecoderStage = when (mode) {
        DecoderMode.HW -> MpvCoreEngine.DecoderStage.HW
        DecoderMode.HW_PLUS -> MpvCoreEngine.DecoderStage.HW_PLUS
        DecoderMode.SW -> MpvCoreEngine.DecoderStage.SW
    }
}
