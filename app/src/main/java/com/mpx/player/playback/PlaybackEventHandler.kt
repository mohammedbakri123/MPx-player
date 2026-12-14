package com.mpx.player.playback

import com.mpx.player.domain.model.PlaybackHistoryItem
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.playback.engine.PlayerEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Handles [PlaybackEvent] side effects emitted by [PlaybackStateStore]:
 * ticker control, load watchdog management, background service start,
 * subtitle auto-detection/commits, and async Room history writes.
 */
internal class PlaybackEventHandler(
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val engine: PlayerEngine,
    private val persistenceRepository: MediaPersistenceRepository,
    private val stateStore: PlaybackStateStore,
    private val playbackQueue: PlaybackQueue,
    private val subtitleManager: SubtitleManager,
    private val positionTracker: PositionTracker,
    private val backgroundService: BackgroundService,
    private val engineEventTranslator: EngineEventTranslator,
    private val errorLog: (message: String, error: Throwable?) -> Unit,
    private val shouldStartVideoBackgroundService: () -> Boolean,
) {
    companion object {
        private const val PREPARING_WATCHDOG_TIMEOUT_MS = 20_000L
    }

    private var preparingWatchdogJob: Job? = null

    fun cancelPreparingWatchdog() {
        preparingWatchdogJob?.cancel()
        preparingWatchdogJob = null
    }

    private fun armPreparingWatchdog() {
        val item = stateStore.value.currentItem ?: return
        if (!item.isVideo) return
        cancelPreparingWatchdog()
        preparingWatchdogJob = scope.launch {
            delay(PREPARING_WATCHDOG_TIMEOUT_MS)
            val st = stateStore.value
            if (st.isPreparing && st.currentItem?.id == item.id &&
                st.playbackState != PlayerEngine.STATE_READY && st.playbackState != PlayerEngine.STATE_ENDED
            ) {
                val stage = engine.getLoadStage()
                val detail = if (stage != null) {
                    "engine=MPV, initialized=${stage.initialized}, " +
                        "surface=${stage.surfaceAttached}, loadIssued=${stage.loadIssued}, " +
                        "lastEvent=${stage.lastEvent}"
                } else {
                    "engine=MPV"
                }
                engineEventTranslator.onError(Exception("Playback load timed out after 20s ($detail)"))
            }
        }
    }

    fun handle(event: PlaybackEvent) {
        when (event) {
            is PlaybackEvent.StartPositionTicker -> positionTracker.startTicker()
            is PlaybackEvent.StopPositionTicker -> positionTracker.stopTicker()
            is PlaybackEvent.RefreshPosition -> positionTracker.updatePosition(forceSave = false)
            is PlaybackEvent.RefreshPositionAndTracks -> {
                positionTracker.updatePosition(forceSave = false)
                positionTracker.updateTracksState()
            }
            is PlaybackEvent.RefreshTracksState -> positionTracker.updateTracksState()
            is PlaybackEvent.FlushPosition -> positionTracker.updatePosition(forceSave = true)
            is PlaybackEvent.ArmLoadWatchdog -> armPreparingWatchdog()
            is PlaybackEvent.CancelLoadWatchdog -> cancelPreparingWatchdog()
            is PlaybackEvent.StartBackgroundService -> {
                val isVideo = stateStore.value.currentItem?.isVideo == true
                if (!isVideo || shouldStartVideoBackgroundService()) {
                    backgroundService.start()
                }
            }
            is PlaybackEvent.RecordHistory -> {
                persistHistoryAsync(
                    item = event.item,
                    positionMs = event.positionMs,
                    durationMs = event.item.durationMs,
                    isCompleted = false,
                )
            }
            is PlaybackEvent.RecordPauseHistory -> {
                persistHistoryAsync(
                    item = event.item,
                    positionMs = event.positionMs,
                    durationMs = event.durationMs,
                    isCompleted = false,
                )
            }
            is PlaybackEvent.MarkHistoryCompleted -> {
                persistHistoryAsync(
                    item = event.item,
                    positionMs = event.durationMs,
                    durationMs = event.durationMs,
                    isCompleted = true,
                )
            }
            is PlaybackEvent.ClearAutoDetectAttempts -> {
                subtitleManager.clearAutoDetectAttempts()
            }
            is PlaybackEvent.MaybeAutoDetectSubtitles -> {
                subtitleManager.maybeAutoDetectSubtitles()
            }
            is PlaybackEvent.CommitSubtitleItem -> {
                playbackQueue.replaceItem(event.index, event.updatedItem)
                stateStore.update { state ->
                    val withItem = state.copy(currentItem = event.updatedItem, queue = playbackQueue.items)
                    if (event.notification != null) withItem.copy(userNotification = event.notification) else withItem
                }
                playbackQueue.persistQueue(event.index)
            }
            is PlaybackEvent.EngineError -> {
                errorLog("Engine error encountered", event.error)
            }
        }
    }

    fun persistHistoryAsync(
        item: PlayableMedia,
        positionMs: Long,
        durationMs: Long,
        isCompleted: Boolean,
    ) {
        val historyItem = PlaybackHistoryItem(
            mediaUri = item.uri,
            mediaId = item.id,
            title = item.title,
            subtitle = item.subtitle,
            isVideo = item.isVideo,
            lastPlayedAt = System.currentTimeMillis(),
            playbackPositionMs = positionMs,
            durationMs = durationMs,
            isCompleted = isCompleted,
        )
        scope.launch(ioDispatcher) {
            try {
                if (isCompleted) {
                    persistenceRepository.markHistoryCompleted(historyItem)
                } else {
                    persistenceRepository.recordHistory(historyItem)
                }
            } catch (e: Exception) {
                errorLog("Failed persisting playback history", e)
            }
        }
    }
}
