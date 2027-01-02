package com.mpx.player.playback

import com.mpx.player.playback.engine.PlayerEngine
import com.mpx.player.playback.engine.MpvPlaybackException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Lifecycle and state side-effects dispatched by playback collaborators
 * ([SubtitleManager], [PlaybackQueue], [EngineEventTranslator]) to the coordinator.
 */
sealed interface PlaybackEvent {
    data object StartPositionTicker : PlaybackEvent
    data object StopPositionTicker : PlaybackEvent
    data object RefreshPosition : PlaybackEvent
    data object RefreshPositionAndTracks : PlaybackEvent
    data object RefreshTracksState : PlaybackEvent
    data object FlushPosition : PlaybackEvent
    data object ArmLoadWatchdog : PlaybackEvent
    data object CancelLoadWatchdog : PlaybackEvent
    data object StartBackgroundService : PlaybackEvent
    data class RecordHistory(val item: PlayableMedia, val positionMs: Long) : PlaybackEvent
    data class RecordPauseHistory(val item: PlayableMedia, val positionMs: Long, val durationMs: Long) : PlaybackEvent
    data class MarkHistoryCompleted(val item: PlayableMedia, val durationMs: Long) : PlaybackEvent
    data object ClearAutoDetectAttempts : PlaybackEvent
    data object MaybeAutoDetectSubtitles : PlaybackEvent
    data class CommitSubtitleItem(val index: Int, val updatedItem: PlayableMedia, val notification: String?) : PlaybackEvent
    data class EngineError(val error: Exception) : PlaybackEvent
}

/**
 * Event dispatch contract for decoupling collaborator lifecycle commands
 * from the coordinator.
 */
interface PlaybackStateDispatcher {
    fun dispatch(event: PlaybackEvent)
    fun setEventListener(listener: ((PlaybackEvent) -> Unit)?)
}

/**
 * Independent state store that owns [PlaybackState] publishing and event dispatch (Phase 8 CP-1).
 *
 * Constructible BEFORE collaborators and [PlaybackCoordinator], eliminating cyclic
 * construction dependencies. It maintains the single source of truth for playback state
 * across the application via [StateFlow] and thread-safe `.update { }`.
 */
class PlaybackStateStore(
    initialDecoderMode: DecoderMode = DecoderMode.HW,
    private val strings: CoordinatorStrings? = null,
    initialState: PlaybackState = PlaybackState(decoderMode = initialDecoderMode),
) : SubtitleHost, QueueHost, EngineEventHost, PlaybackStateDispatcher {

    private val _playbackState = MutableStateFlow(initialState)

    /** Published state flow collected by UI and coordinator consumers. */
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    /** Snapshot of the published playback state. */
    override val state: PlaybackState
        get() = _playbackState.value

    /** Snapshot alias for coordinator `.value` call-sites. */
    val value: PlaybackState
        get() = _playbackState.value

    /** Updates the published state atomically. */
    fun update(transform: (PlaybackState) -> PlaybackState) {
        _playbackState.update(transform)
    }

    private var eventListener: ((PlaybackEvent) -> Unit)? = null
    private val pendingEvents = mutableListOf<PlaybackEvent>()

    override fun setEventListener(listener: ((PlaybackEvent) -> Unit)?) {
        this.eventListener = listener
        if (listener != null && pendingEvents.isNotEmpty()) {
            val toFlush = ArrayList(pendingEvents)
            pendingEvents.clear()
            for (event in toFlush) {
                listener(event)
            }
        }
    }

    override fun dispatch(event: PlaybackEvent) {
        val listener = eventListener
        if (listener != null) {
            listener(event)
        } else {
            pendingEvents.add(event)
        }
    }

    // --- SubtitleHost ---

    override val currentItem: PlayableMedia?
        get() = _playbackState.value.currentItem

    override val liveQueue: List<PlayableMedia>
        get() = _playbackState.value.queue

    override val subtitleTracks: List<SubtitleTrackInfo>
        get() = _playbackState.value.subtitleTracks

    override fun commitSubtitleItem(index: Int, updatedItem: PlayableMedia, notification: String?) {
        dispatch(PlaybackEvent.CommitSubtitleItem(index, updatedItem, notification))
    }

    override fun subtitleLoadedMessage(displayName: String): String =
        strings?.subtitleLoaded(displayName) ?: "Loaded subtitle: $displayName"

    override fun subtitleFailedMessage(displayName: String): String =
        strings?.subtitleFailed(displayName) ?: "Failed to load subtitle: $displayName"

    override fun showNotification(message: String) {
        update { it.copy(userNotification = message) }
    }

    override fun refreshTracksState() {
        dispatch(PlaybackEvent.RefreshTracksState)
    }

    // --- QueueHost ---

    override fun publishSession(
        items: List<PlayableMedia>,
        targetIndex: Int,
        targetItem: PlayableMedia,
        resumedFromMs: Long?,
        speed: Float,
        shuffleEnabled: Boolean,
        hasPrevious: Boolean,
        hasNext: Boolean,
    ) {
        update {
            it.copy(
                currentItem = targetItem,
                unsupportedDecoderModes = if (it.currentItem?.uri != targetItem?.uri) emptySet() else it.unsupportedDecoderModes,
                queue = items,
                currentIndex = targetIndex,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                resumedFromMs = resumedFromMs,
                speed = speed,
                shuffleEnabled = shuffleEnabled,
                playbackState = PlayerEngine.STATE_IDLE,
                isPreparing = targetItem.isVideoPlayback,
                videoWidth = 0,
                videoHeight = 0,
                abLoopAMs = null,
                abLoopBMs = null,
                selectedSecondarySubtitleTrackIndex = -1,
                hasVideoTrack = false,
                activeSubtitleText = "",
                activeSecondarySubtitleText = "",
            )
        }
    }

    override fun publishQueueOrder(
        items: List<PlayableMedia>,
        currentIndex: Int,
        shuffleEnabled: Boolean,
        hasPrevious: Boolean,
        hasNext: Boolean,
    ) {
        update {
            it.copy(
                queue = items,
                currentIndex = currentIndex,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                shuffleEnabled = shuffleEnabled,
            )
        }
    }

    override fun publishShuffleEnabled(enabled: Boolean) {
        update { it.copy(shuffleEnabled = enabled) }
    }

    override fun publishRepeatMode(mode: RepeatMode) {
        update { it.copy(repeatMode = mode) }
    }

    override fun recordHistory(item: PlayableMedia, positionMs: Long) {
        dispatch(PlaybackEvent.RecordHistory(item, positionMs))
    }

    override fun clearAutoDetectAttempts() {
        dispatch(PlaybackEvent.ClearAutoDetectAttempts)
    }

    override fun refreshPositionAndTracks() {
        dispatch(PlaybackEvent.RefreshPositionAndTracks)
    }

    override fun refreshPosition() {
        dispatch(PlaybackEvent.RefreshPosition)
    }

    override fun startPositionTicker() {
        dispatch(PlaybackEvent.StartPositionTicker)
    }

    override fun armLoadWatchdog() {
        dispatch(PlaybackEvent.ArmLoadWatchdog)
    }

    // --- EngineEventHost ---

    override fun publishIsPlaying(isPlaying: Boolean) {
        update { it.copy(isPlaying = isPlaying) }
    }

    override fun startBackgroundService() {
        dispatch(PlaybackEvent.StartBackgroundService)
    }

    override fun stopPositionTicker() {
        dispatch(PlaybackEvent.StopPositionTicker)
    }

    override fun flushPosition() {
        dispatch(PlaybackEvent.FlushPosition)
    }

    override fun recordPauseHistory(item: PlayableMedia, positionMs: Long, durationMs: Long) {
        dispatch(PlaybackEvent.RecordPauseHistory(item, positionMs, durationMs))
    }

    override fun markHistoryCompleted(item: PlayableMedia, durationMs: Long) {
        dispatch(PlaybackEvent.MarkHistoryCompleted(item, durationMs))
    }

    override fun cancelLoadWatchdog() {
        dispatch(PlaybackEvent.CancelLoadWatchdog)
    }

    override fun publishEngineState(playbackState: Int, isPreparing: Boolean, userNotification: String?) {
        update {
            it.copy(
                playbackState = playbackState,
                isPreparing = isPreparing,
                userNotification = userNotification,
            )
        }
    }

    override fun maybeAutoDetectSubtitles() {
        dispatch(PlaybackEvent.MaybeAutoDetectSubtitles)
    }

    override fun publishTransition(
        item: PlayableMedia?,
        index: Int,
        hasPrevious: Boolean,
        hasNext: Boolean,
        resumedFromMs: Long?,
    ) {
        update {
            it.copy(
                currentItem = item,
                unsupportedDecoderModes = if (it.currentItem?.uri != item?.uri) emptySet() else it.unsupportedDecoderModes,
                currentIndex = index,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                resumedFromMs = resumedFromMs,
                playbackState = PlayerEngine.STATE_IDLE,
                videoWidth = 0,
                videoHeight = 0,
                hasVideoTrack = if (it.currentItem?.uri != item?.uri) false else it.hasVideoTrack,
                activeSubtitleText = if (it.currentItem?.uri != item?.uri) "" else it.activeSubtitleText,
                activeSecondarySubtitleText = if (it.currentItem?.uri != item?.uri) "" else it.activeSecondarySubtitleText,
            )
        }
    }

    override fun publishSpeed(speed: Float) {
        update { it.copy(speed = speed) }
    }

    override fun publishVideoSize(width: Int, height: Int) {
        update { it.copy(videoWidth = width, videoHeight = height) }
    }

    override fun publishSubtitleText(text: String) {
        update { if (it.activeSubtitleText == text) it else it.copy(activeSubtitleText = text) }
    }

    override fun publishSecondarySubtitleText(text: String) {
        update { if (it.activeSecondarySubtitleText == text) it else it.copy(activeSecondarySubtitleText = text) }
    }

    override fun publishDecoderInitialized(decoderName: String, fallbackNote: String?) {
        update { state ->
            val isSoftware = MpxMediaCodecSelector.isSoftwareCodecName(decoderName)
            val isHwPlus = decoderName.startsWith("mediacodec-copy")
            val isHw = !isSoftware && !isHwPlus
            val newlyUnsupported = buildSet {
                addAll(state.unsupportedDecoderModes)
                when {
                    // Self-heal when the requested mode initializes cleanly.
                    state.decoderMode == DecoderMode.HW && isHw -> remove(DecoderMode.HW)
                    state.decoderMode == DecoderMode.HW_PLUS && isHwPlus -> remove(DecoderMode.HW_PLUS)
                    state.decoderMode == DecoderMode.SW && isSoftware -> remove(DecoderMode.SW)
                    // Genuine fallback: mark only the requested mode unsupported and keep
                    // the active fallback target enabled so all modes can never lock out.
                    state.decoderMode == DecoderMode.HW && isHwPlus -> {
                        add(DecoderMode.HW)
                        remove(DecoderMode.HW_PLUS)
                    }
                    state.decoderMode == DecoderMode.HW && isSoftware -> {
                        add(DecoderMode.HW)
                        remove(DecoderMode.SW)
                    }
                    state.decoderMode == DecoderMode.HW_PLUS && isSoftware -> {
                        add(DecoderMode.HW_PLUS)
                        remove(DecoderMode.SW)
                    }
                    state.decoderMode == DecoderMode.SW && !isSoftware -> {
                        add(DecoderMode.SW)
                        if (isHwPlus) remove(DecoderMode.HW_PLUS) else remove(DecoderMode.HW)
                    }
                }
            }
            state.copy(
                activeDecoderName = decoderName,
                decoderFallbackNote = fallbackNote,
                unsupportedDecoderModes = newlyUnsupported,
            )
        }
    }

    override fun publishEngineError(error: Exception) {
        update {
            it.copy(
                isPreparing = false,
                userNotification = if (error is MpvPlaybackException && error.codecName != null) {
                    strings?.codecError(error.codecName) ?: "Playback failed: unsupported codec ${error.codecName}"
                } else {
                    "Playback error: ${error.message}"
                },
            )
        }
        dispatch(PlaybackEvent.EngineError(error))
    }
}
