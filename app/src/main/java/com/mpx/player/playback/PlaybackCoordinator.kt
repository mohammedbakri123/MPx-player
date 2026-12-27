package com.mpx.player.playback

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import androidx.annotation.VisibleForTesting
import com.mpx.player.data.local.db.MpxDatabase
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.playback.engine.PlayerEngine
import com.mpx.player.playback.engine.TrackType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The string resources the coordinator needs. The production
 * implementation reads them from a [Context]; tests pass a fake that
 * returns a marker string.
 */
interface CoordinatorStrings {
    fun codecError(codecName: String): String
    fun subtitleLoaded(displayName: String): String
    fun subtitleFailed(displayName: String): String
    fun backgroundActiveBanner(): String
}

/**
 * Starting and stopping the foreground playback service.
 */
interface BackgroundService {
    fun start()
    fun stop()
}

/**
 * Playback coordinator: the single public playback owner that ViewModels and screens talk to.
 *
 * Delegates media queue management to [PlaybackQueue], external subtitle handling to
 * [SubtitleManager], engine event translation to [EngineEventTranslator], event side effects to
 * [PlaybackEventHandler], audio focus handling to [PlaybackFocusHandler], position ticking to
 * [PositionTracker], and sleep countdown to [SleepTimer].
 */
class PlaybackCoordinator(
    private val database: MpxDatabase,
    private val persistenceRepository: MediaPersistenceRepository,
    private val resumeManager: PlaybackResumeManager,
    private val settingsRepository: AppSettingsRepository,
    private val engine: PlayerEngine,
    private val queueStore: QueueStore? = null,
    private val subtitleFileAccess: SubtitleManager.FileAccess? = null,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val strings: CoordinatorStrings,
    private val backgroundService: BackgroundService,
    private val audioFocusManager: AudioFocusManager = AudioFocusManager.NoOp,
    initialDecoderMode: DecoderMode = resolveInitialDecoderModeFrom(settingsRepository),
    private val errorLog: (message: String, error: Throwable?) -> Unit =
        { message, error -> Log.e("PlaybackManager", message, error) },
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    subtitleManager: SubtitleManager? = null,
    playbackQueue: PlaybackQueue? = null,
    engineEventTranslator: EngineEventTranslator? = null,
    stateStore: PlaybackStateStore? = null,
) : PlaybackStateSource, StreamPlayer, SleepTimerHost, PositionSink {

    val stateStore: PlaybackStateStore = stateStore ?: PlaybackStateStore(
        initialDecoderMode = initialDecoderMode,
        strings = strings,
    )
    private val _playbackState: PlaybackStateStore get() = this.stateStore
    override val playbackState: StateFlow<PlaybackState> = this.stateStore.playbackState

    private val positionTracker = PositionTracker(
        engine = engine,
        resumeManager = resumeManager,
        scope = scope,
        sink = this,
    )
    private val sleepTimer = SleepTimer(
        scope = scope,
        clock = clock,
        host = this,
    )

    @Volatile
    var isPlayerActivityVisible: Boolean = false
        private set

    private val _isPipActive = MutableStateFlow(false)
    val isPipActive: StateFlow<Boolean> = _isPipActive.asStateFlow()

    private var activeSurface: Surface? = null

    internal val subtitleManager: SubtitleManager = subtitleManager ?: SubtitleManager(
        engine = engine,
        host = this.stateStore,
        scope = scope,
        fileAccess = subtitleFileAccess ?: error("subtitleFileAccess required when subtitleManager is not injected"),
        ioDispatcher = ioDispatcher,
    )

    internal val playbackQueue: PlaybackQueue = playbackQueue ?: PlaybackQueue(
        engine = engine,
        queueStore = queueStore ?: error("queueStore required when playbackQueue is not injected"),
        resumeManager = resumeManager,
        settingsRepository = settingsRepository,
        host = this.stateStore,
        scope = scope,
    )

    internal val engineEventTranslator: EngineEventTranslator = engineEventTranslator ?: EngineEventTranslator(
        engine = engine,
        queue = this.playbackQueue,
        subtitleManager = this.subtitleManager,
        resumeManager = resumeManager,
        settingsRepository = settingsRepository,
        host = this.stateStore,
        scope = scope,
        ioDispatcher = ioDispatcher,
    )

    private val focusHandler = PlaybackFocusHandler(
        audioFocusManager = audioFocusManager,
        engine = engine,
        stateProvider = { _playbackState.value },
        onPermanentPause = { pause() },
    )

    private val eventHandler = PlaybackEventHandler(
        scope = scope,
        ioDispatcher = ioDispatcher,
        engine = engine,
        persistenceRepository = persistenceRepository,
        stateStore = this.stateStore,
        playbackQueue = this.playbackQueue,
        subtitleManager = this.subtitleManager,
        positionTracker = positionTracker,
        backgroundService = backgroundService,
        engineEventTranslator = this.engineEventTranslator,
        errorLog = errorLog,
        shouldStartVideoBackgroundService = { !isPlayerActivityVisible && !_isPipActive.value },
    )

    init {
        this.stateStore.setEventListener { eventHandler.handle(it) }
        engine.setListener(this.engineEventTranslator)
        engine.setQueueSource(
            queue = { this.playbackQueue.items },
            currentIndex = { this.playbackQueue.currentIndex },
        )
        audioFocusManager.setListener(focusHandler)
    }

    override fun markHistoryCompleted(item: PlayableMedia, durationMs: Long) {
        stateStore.markHistoryCompleted(item, durationMs)
    }

    override val currentItem: PlayableMedia?
        get() = _playbackState.value.currentItem
    val liveQueue: List<PlayableMedia>
        get() = playbackQueue.items
    val subtitleTracks: List<SubtitleTrackInfo>
        get() = _playbackState.value.subtitleTracks
    val state: PlaybackState
        get() = _playbackState.value

    fun subtitleLoadedMessage(displayName: String): String =
        strings.subtitleLoaded(displayName)

    fun subtitleFailedMessage(displayName: String): String =
        strings.subtitleFailed(displayName)

    fun showNotification(message: String) {
        stateStore.showNotification(message)
    }

    fun reportLoadError(message: String) {
        engineEventTranslator.onError(Exception(message))
    }

    override val videoWidth: Int
        get() = engine.videoWidth

    override val videoHeight: Int
        get() = engine.videoHeight

    override fun attachSurface(surface: Surface) {
        activeSurface = surface
        engine.attachSurface(surface)
    }

    override fun surfaceChanged(width: Int, height: Int) {
        engine.onSurfaceChanged(width, height)
    }

    override fun detachSurface() {
        activeSurface = null
        engine.detachSurface()
    }

    override fun detachSurface(surface: Surface) {
        if (activeSurface === surface) {
            activeSurface = null
        }
        engine.detachSurface(surface)
    }

    override fun applySubtitleSettings(settings: AppSettings) {
        subtitleManager.applySubtitleSettings(settings)
    }

    override fun applyPlaybackTweaks(settings: AppSettings) {
        engine.applyPlaybackTweaks(settings)
    }

    override fun setAudioVisualizerEnabled(enabled: Boolean) {
        engine.setAudioVisualizerEnabled(enabled)
    }

    override fun readAudioSpectrum(): AudioSpectrumSnapshot =
        engine.readAudioSpectrum()

    override fun setSubtitleMarginY(margin: Int) {
        engine.setSubtitleMarginY(margin)
    }

    override fun setVideoZoom(zoom: Float) {
        engine.setVideoZoom(zoom)
    }

    fun load(media: PlayableMedia, resumeMs: Long = 0L) {
        if (resumeMs > 0L) {
            resumeManager.saveResumePosition(media.id, resumeMs, media.uri, media.durationMs, force = true)
        }
        playQueue(listOf(media), startIndex = 0, autoPlay = true, forceResume = resumeMs > 0L)
    }

    override fun playStream(url: String) {
        val streamTitle = url.substringAfterLast("/").substringBefore("?").ifBlank { "Network Stream" }
        val cleanPath = url.substringBefore("?").substringBefore("#")
        val isM3uPlaylist = cleanPath.substringAfterLast('.', "").equals("m3u", ignoreCase = true)
        playQueue(
            listOf(
                PlayableMedia(
                    id = "stream_${System.currentTimeMillis()}",
                    title = streamTitle,
                    subtitle = url,
                    uri = url,
                    isVideo = true,
                    durationMs = 0L,
                    isPlaylist = isM3uPlaylist,
                ),
            ),
        )
    }

    override fun playResolvedStream(
        title: String,
        subtitle: String,
        videoUrl: String,
        audioUrl: String?,
        isVideo: Boolean,
        durationMs: Long,
    ) {
        playQueue(
            listOf(
                PlayableMedia(
                    id = "stream_${System.currentTimeMillis()}",
                    title = title.ifBlank { "Network Stream" },
                    subtitle = subtitle,
                    uri = videoUrl,
                    isVideo = isVideo,
                    durationMs = durationMs,
                    audioUri = audioUrl,
                ),
            ),
        )
    }

    fun playQueue(
        items: List<PlayableMedia>,
        startIndex: Int = 0,
        autoPlay: Boolean = true,
        forceResume: Boolean = false,
        preserveShuffleState: Boolean = false,
    ) {
        if (autoPlay && !focusHandler.requestFocusForPlayback()) return
        playbackQueue.playQueue(items, startIndex, autoPlay, forceResume, preserveShuffleState)
    }

    override fun playLiveQueueItem(index: Int) {
        if (!focusHandler.requestFocusForPlayback()) return
        playbackQueue.playLiveQueueItem(index)
    }

    fun playAudioQueue(tracks: List<AudioTrack>, startIndex: Int = 0) {
        if (tracks.isEmpty() || !focusHandler.requestFocusForPlayback()) return
        playbackQueue.playAudioQueue(tracks, startIndex)
    }

    fun playVideoFiles(videos: List<VideoFile>, startIndex: Int = 0) {
        if (videos.isEmpty() || !focusHandler.requestFocusForPlayback()) return
        playbackQueue.playVideoFiles(videos, startIndex)
    }

    override fun play() {
        if (!focusHandler.requestFocusForPlayback()) return
        if (_playbackState.value.playbackState == PlayerEngine.STATE_ENDED) {
            engine.seekTo(0L)
        }
        engine.play()
    }

    override fun pause() {
        focusHandler.clearTransientAndAbandon()
        engine.pause()
    }

    override fun togglePlayPause() {
        if (engine.isPlaying || _playbackState.value.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    override fun seekTo(positionMs: Long) {
        engine.seekTo(positionMs)
        positionTracker.updatePosition(forceSave = false)
    }

    override fun seekPreviewTo(positionMs: Long) {
        engine.seekPreviewTo(positionMs)
    }

    override fun skipForward(deltaMs: Long) {
        seekTo(engine.currentPosition + deltaMs)
    }

    override fun skipBackward(deltaMs: Long) {
        seekTo(engine.currentPosition - deltaMs)
    }

    override fun skipNext() {
        playbackQueue.skipNext()
    }

    override fun skipPrevious() {
        playbackQueue.skipPrevious()
    }

    override fun setSpeed(speed: Float) {
        engine.setSpeed(speed)
        _playbackState.update { it.copy(speed = speed) }
    }

    override fun cycleRepeatMode() {
        playbackQueue.cycleRepeatMode()
    }

    override fun setShuffleEnabled(enabled: Boolean) {
        playbackQueue.setShuffleEnabled(enabled)
    }

    override fun setAspectRatio(mode: AspectRatioMode) {
        _playbackState.update { it.copy(aspectRatio = mode) }
        engine.setAspectRatio(mode)
    }

    override fun setDecoderMode(mode: DecoderMode) {
        if (_playbackState.value.decoderMode == mode) return
        _playbackState.update {
            it.copy(
                decoderMode = mode,
                activeDecoderName = null,
                decoderFallbackNote = null,
                unsupportedDecoderModes = it.unsupportedDecoderModes - mode,
            )
        }
        engine.setDecoderMode(mode)
    }

    override fun setLocked(locked: Boolean) {
        _playbackState.update { it.copy(isLocked = locked) }
    }

    override fun selectTrack(type: TrackType, id: String?) {
        engine.selectTrack(type, id)
        positionTracker.updateTracksState()
    }

    override fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {
        engine.selectAudioTrack(groupIndex, trackIndex)
        positionTracker.updateTracksState()
    }

    override fun selectSubtitleTrack(groupIndex: Int?, trackIndex: Int?) {
        subtitleManager.selectSubtitleTrack(groupIndex, trackIndex)
    }

    override fun selectSecondarySubtitleTrack(groupIndex: Int?, trackIndex: Int?) {
        engine.selectSecondarySubtitleTrack(groupIndex, trackIndex)
        val secondaryId = engine.getSecondarySubtitleTrackId()
        val tracks = _playbackState.value.subtitleTracks
        val idx = if (secondaryId == null) -1 else tracks.indexOfFirst { it.trackIndex == secondaryId }
        _playbackState.update { it.copy(selectedSecondarySubtitleTrackIndex = idx) }
    }

    override fun setVolumeBoost(percent: Int) {
        val clamped = percent.coerceIn(100, 200)
        engine.setVolume(clamped)
        _playbackState.update { it.copy(volumeBoostPercent = clamped) }
    }

    override fun setVideoPan(panX: Float, panY: Float) {
        engine.setVideoPan(panX, panY)
    }

    override fun resetVideoPan() {
        engine.resetVideoPan()
    }

    override fun cycleAbLoop() {
        val st = _playbackState.value
        val pos = engine.currentPosition.coerceAtLeast(0L)
        when {
            st.abLoopAMs == null -> {
                engine.setAbLoop(pos, null)
                _playbackState.update { it.copy(abLoopAMs = pos, abLoopBMs = null) }
            }
            st.abLoopBMs == null -> {
                val a = st.abLoopAMs
                val (start, end) = if (pos > a) a to pos else pos to a
                if (end - start >= AB_LOOP_MIN_SPAN_MS) {
                    engine.setAbLoop(start, end)
                    _playbackState.update { it.copy(abLoopAMs = start, abLoopBMs = end) }
                } else {
                    clearAbLoop()
                }
            }
            else -> clearAbLoop()
        }
    }

    override fun clearAbLoop() {
        engine.setAbLoop(null, null)
        _playbackState.update { it.copy(abLoopAMs = null, abLoopBMs = null) }
    }

    override fun frameStep() {
        engine.frameStep()
    }

    override fun frameBackStep() {
        engine.frameBackStep()
    }

    override fun takeScreenshot(filePath: String): Boolean =
        engine.takeScreenshot(filePath)

    override fun getVideoFps(): Double? = engine.getVideoFps()
    override fun applyMpvConf(confText: String) = engine.applyMpvConf(confText)

    override fun switchToVideo() {
        val current = _playbackState.value.currentItem ?: return
        if (current.isVideoPlayback) return
        val updatedItem = current.copy(isVideo = true, playAsAudioOnly = false)
        val stateIndex = _playbackState.value.currentIndex
        val queueIndex = if (stateIndex in playbackQueue.items.indices &&
            playbackQueue.items[stateIndex].id == current.id &&
            playbackQueue.items[stateIndex].uri == current.uri
        ) {
            stateIndex
        } else {
            playbackQueue.items.indexOfFirst { it.id == current.id && it.uri == current.uri }
        }
        if (queueIndex >= 0) {
            playbackQueue.replaceItem(queueIndex, updatedItem)
            playbackQueue.persistQueue(queueIndex)
        }
        engine.selectTrack(TrackType.VIDEO, "auto")
        _playbackState.update { state ->
            val updatedQueue = if (playbackQueue.items.isNotEmpty()) {
                playbackQueue.items
            } else {
                state.queue.mapIndexed { idx, item ->
                    if (idx == state.currentIndex || (item.id == current.id && item.uri == current.uri)) {
                        updatedItem
                    } else {
                        item
                    }
                }
            }
            state.copy(
                currentItem = updatedItem,
                queue = updatedQueue,
            )
        }
    }

    override fun loadExternalSubtitle(uri: Uri, displayName: String, mimeType: String): Boolean =
        subtitleManager.loadExternalSubtitle(uri.toString(), displayName, mimeType)

    override fun getMediaInfo(): MediaInfo? = engine.getMediaInfo()

    override fun clearDecoderFallbackNote() {
        _playbackState.update { it.copy(decoderFallbackNote = null) }
    }

    override fun clearUserNotification() {
        _playbackState.update { it.copy(userNotification = null) }
    }

    override fun setSleepTimer(minutes: Int) {
        sleepTimer.start(minutes)
    }

    override fun cancelSleepTimer() {
        sleepTimer.cancel()
    }

    override fun onSleepTimerStarted(minutes: Int, remainingSeconds: Long) {
        _playbackState.update {
            it.copy(
                sleepTimerMinutes = minutes,
                sleepTimerRemainingSeconds = remainingSeconds,
            )
        }
    }

    override fun onSleepTimerTick(remainingSeconds: Long) {
        _playbackState.update {
            it.copy(sleepTimerRemainingSeconds = remainingSeconds)
        }
    }

    override fun onSleepTimerExpired() {
        _playbackState.update {
            it.copy(
                sleepTimerMinutes = null,
                sleepTimerRemainingSeconds = null,
            )
        }
        pause()
    }

    override fun onSleepTimerCancelled() {
        _playbackState.update {
            it.copy(
                sleepTimerMinutes = null,
                sleepTimerRemainingSeconds = null,
            )
        }
    }

    override fun restorePersistedQueueIfEmpty(): Boolean =
        playbackQueue.restorePersistedQueueIfEmpty()

    override fun setSurfaceExiting(exiting: Boolean) {
        engine.setSurfaceExiting(exiting)
    }

    fun silenceForExit() {
        focusHandler.clearTransientAndAbandon()
        engine.silenceForExit()
    }

    /**
     * Flushes current playback position and history on player exit without
     * blocking the Main thread: updates live state and in-memory resume cache
     * synchronously, and persists Room resume/history rows asynchronously.
     */
    fun savePlaybackStateOnExit() {
        val item = _playbackState.value.currentItem ?: return
        val pos = engine.currentPosition.coerceAtLeast(0L)
        val dur = engine.duration.coerceAtLeast(0L)
        val effectiveDuration = if (dur > 0L) dur else item.durationMs
        _playbackState.update {
            it.copy(
                currentPositionMs = pos,
                durationMs = dur,
            )
        }
        if (pos > RESUME_MIN_POSITION_MS && (effectiveDuration <= 0L || pos < effectiveDuration - RESUME_END_MARGIN_MS)) {
            resumeManager.saveResumePosition(
                id = item.id,
                positionMs = pos,
                mediaUri = item.uri,
                durationMs = effectiveDuration,
                force = true,
            )
        } else if (effectiveDuration > 0L) {
            resumeManager.clearResumePosition(
                id = item.id,
                mediaUri = item.uri,
            )
        }
        val completed = isWatchedPosition(pos, effectiveDuration)
        eventHandler.persistHistoryAsync(
            item = item,
            positionMs = if (completed) effectiveDuration else pos,
            durationMs = effectiveDuration,
            isCompleted = completed,
        )
    }

    fun prepareAsyncStop(): Long {
        val gen = engine.prepareAsyncStop()
        clearSessionAndStateOnStop()
        return gen
    }

    fun executeAsyncStop(expectedGeneration: Long) {
        scope.launch(ioDispatcher) {
            engine.executeAsyncStop(expectedGeneration)
        }
    }

    override fun stop() {
        val stoppingItem = _playbackState.value.currentItem
        if (stoppingItem != null) {
            val pos = engine.currentPosition
            val dur = engine.duration
            val effectiveDuration = if (dur > 0L) dur else stoppingItem.durationMs
            if (isWatchedPosition(pos, effectiveDuration)) {
                stateStore.markHistoryCompleted(stoppingItem, effectiveDuration)
            }
        }
        engine.stop()
        clearSessionAndStateOnStop()
    }

    private fun clearSessionAndStateOnStop() {
        focusHandler.clearTransientAndAbandon()
        cancelSleepTimer()
        eventHandler.cancelPreparingWatchdog()
        positionTracker.stopTicker()
        backgroundService.stop()
        playbackQueue.clearForStop()
        subtitleManager.clearAutoDetectAttempts()
        _playbackState.update {
            it.copy(
                currentItem = null,
                queue = emptyList(),
                shuffleEnabled = false,
                playbackState = PlayerEngine.STATE_IDLE,
                isPlaying = false,
                isBackgroundPlaying = false,
                isVideoBackgroundActive = false,
                currentPositionMs = 0L,
                durationMs = 0L,
                isPreparing = false,
                playbackMetrics = null,
                mpvLoadStage = null,
                hasVideoTrack = false,
            )
        }
    }

    @VisibleForTesting
    fun release() {
        focusHandler.release()
        cancelSleepTimer()
        eventHandler.cancelPreparingWatchdog()
        engine.release()
        positionTracker.stopTicker()
        backgroundService.stop()
    }

    override fun setVideoBackgroundActive(active: Boolean) {
        _playbackState.update {
            it.copy(
                isVideoBackgroundActive = active,
                isBackgroundPlaying = active,
                userNotification = if (active) {
                    strings.backgroundActiveBanner()
                } else {
                    null
                },
            )
        }
    }

    override fun setBackgroundPlaying(active: Boolean) {
        _playbackState.update { it.copy(isBackgroundPlaying = active) }
    }

    override fun clearResumedNotification() {
        _playbackState.update { it.copy(resumedFromMs = null) }
    }

    override fun updatePositionState(
        currentPositionMs: Long,
        durationMs: Long,
        bufferedPositionMs: Long,
        hasPrevious: Boolean,
        hasNext: Boolean,
        playbackMetrics: EnginePlaybackMetrics?,
        mpvLoadStage: MpvLoadStage?,
    ) {
        _playbackState.update {
            it.copy(
                currentPositionMs = currentPositionMs,
                durationMs = durationMs,
                bufferedPositionMs = bufferedPositionMs,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                playbackMetrics = playbackMetrics,
                mpvLoadStage = mpvLoadStage,
            )
        }
    }

    override fun updateTracksState(
        audioTracks: List<AudioTrackInfo>,
        selectedAudioTrackIndex: Int,
        subtitleTracks: List<SubtitleTrackInfo>,
        selectedSubtitleTrackIndex: Int,
        chapters: List<ChapterInfo>,
    ) {
        val secondaryId = engine.getSecondarySubtitleTrackId()
        val secondaryIdx = if (secondaryId == null) -1 else subtitleTracks.indexOfFirst { it.trackIndex == secondaryId }
        _playbackState.update {
            it.copy(
                audioTracks = audioTracks,
                selectedAudioTrackIndex = selectedAudioTrackIndex,
                subtitleTracks = subtitleTracks,
                selectedSubtitleTrackIndex = selectedSubtitleTrackIndex,
                selectedSecondarySubtitleTrackIndex = secondaryIdx,
                chapters = chapters,
                hasVideoTrack = engine.hasVideoTrack(),
            )
        }
    }

    fun clearResumePositions() {
        resumeManager.clearAll()
    }

    fun setPlayerActivityVisible(visible: Boolean) {
        isPlayerActivityVisible = visible
    }

    fun setPipActive(active: Boolean) {
        _isPipActive.value = active
    }

    fun isAudioPlayback(): Boolean =
        _playbackState.value.currentItem?.isAudioPlayback == true

    fun isBackgroundPlayEnabled(): Boolean =
        isAudioPlayback() || settingsRepository.load().backgroundPlay

    fun getDoubleTapSeekDurationMs(): Long =
        settingsRepository.load().doubleTapSeekSeconds * 1000L

    fun isResumePlaybackEnabled(): Boolean =
        settingsRepository.load().resumePlayback

    fun onTaskRemoved(): Boolean {
        val state = _playbackState.value
        val allowBackground = state.currentItem?.isAudioPlayback == true || settingsRepository.load().backgroundPlay
        return if (!allowBackground || !state.isPlaying) {
            pause()
            setVideoBackgroundActive(false)
            setBackgroundPlaying(false)
            true
        } else {
            false
        }
    }

    companion object {
        private const val AB_LOOP_MIN_SPAN_MS = 500L
        private const val RESUME_MIN_POSITION_MS = 1_500L
        private const val RESUME_END_MARGIN_MS = 2_000L

        fun production(
            context: Context,
            database: MpxDatabase,
            persistenceRepository: MediaPersistenceRepository,
            settingsRepository: AppSettingsRepository,
        ): PlaybackCoordinator = buildProductionPlaybackCoordinator(
            context = context,
            database = database,
            persistenceRepository = persistenceRepository,
            settingsRepository = settingsRepository,
        )
    }
}
