package com.mpx.player.ui.screens.player

import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.Surface
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mpx.player.domain.model.CustomPlaylist
import com.mpx.player.domain.model.FavouriteItem
import com.mpx.player.domain.model.PlaylistItem
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.playback.AspectRatioMode
import com.mpx.player.playback.DecoderMode
import com.mpx.player.playback.MediaInfo
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackController
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.PlaybackStateSource
import com.mpx.player.playback.engine.TrackType
import com.mpx.player.ui.screens.local.CreatePlaylistOutcome
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Migration Phase 2a: the player screen's state, moved out of
 * [PlayerScreen]'s Compose `remember` blocks so it has one owner
 * and can be tested with fakes.
 *
 * Owns testable state: playback-state collection, settings load /
 * reload-on-resume, queue restore on first entry, rotation override,
 * keep-screen-on decision, custom-playlists flow, isFavourite state,
 * and playlist-dialog flags (following Local and Music VM patterns).
 *
 * Dependencies arrive through the constructor on interfaces
 * ([PlaybackStateSource], [AppSettingsRepository], [MediaPersistenceRepository]),
 * so a test can pass fakes.
 */
class PlayerViewModel(
    private val playback: PlaybackStateSource,
    private val settingsRepository: AppSettingsRepository,
    private val persistenceRepository: MediaPersistenceRepository? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel(), PlaybackController {

    /** Playback state, collected by the screen exactly as before. */
    val playbackState: StateFlow<PlaybackState> = playback.playbackState

    private val _settings = MutableStateFlow(settingsRepository.load())
    /** Current settings; reloaded on resume via [reloadSettings]. */
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    /**
     * Issue #241: settings can change while this screen sits in the
     * back stack (user opens Settings, then comes back). Reload so
     * the playing video picks the new values up.
     */
    fun reloadSettings() {
        _settings.value = settingsRepository.load()
    }

    /**
     * A fresh read straight from the repository, for the two places
     * the screen used to call `load()` at the moment of use instead
     * of trusting the last loaded value: the leave-the-player
     * stop check (issue #92) and the decoder change.
     */
    fun loadSettingsNow(): AppSettings = settingsRepository.load()

    /** Persists [settings] and publishes it, replacing the old
     * `currentSettings = updated` + `save(updated)` pair. */
    fun updateSettings(settings: AppSettings) {
        settingsRepository.save(settings)
        _settings.value = settings
    }

    /**
     * Issue #149: after a process death in the background, Android
     * restores this destination but the playback singleton is fresh
     * with an empty queue. Restore the last persisted queue instead
     * (paused, at the saved position). A no-op when the queue is
     * already non-empty or nothing was persisted.
     */
    fun restoreQueueIfEmpty(): Boolean {
        if (playback.playbackState.value.queue.isNotEmpty()) return false
        return playback.restorePersistedQueueIfEmpty()
    }

    // -- Playback and transport controls (R-3, R-10) ---------------------

    override fun play() = playback.play()
    override fun pause() = playback.pause()
    override fun togglePlayPause() = playback.togglePlayPause()
    override fun seekTo(positionMs: Long) = playback.seekTo(positionMs)
    override fun seekPreviewTo(positionMs: Long) = playback.seekPreviewTo(positionMs)
    override fun skipForward(deltaMs: Long) = playback.skipForward(deltaMs)
    override fun skipBackward(deltaMs: Long) = playback.skipBackward(deltaMs)
    override fun skipNext() = playback.skipNext()
    override fun skipPrevious() = playback.skipPrevious()
    override fun playLiveQueueItem(index: Int) = playback.playLiveQueueItem(index)
    override fun setSpeed(speed: Float) = playback.setSpeed(speed)
    override fun setAspectRatio(mode: AspectRatioMode) = playback.setAspectRatio(mode)
    override fun setVideoZoom(zoom: Float) = playback.setVideoZoom(zoom)
    override fun setShuffleEnabled(enabled: Boolean) = playback.setShuffleEnabled(enabled)
    override fun cycleRepeatMode() = playback.cycleRepeatMode()
    override fun setDecoderMode(mode: DecoderMode) = playback.setDecoderMode(mode)
    override fun setLocked(locked: Boolean) = playback.setLocked(locked)
    override fun setSleepTimer(minutes: Int) = playback.setSleepTimer(minutes)
    override fun cancelSleepTimer() = playback.cancelSleepTimer()
    override fun clearResumedNotification() = playback.clearResumedNotification()
    override fun clearDecoderFallbackNote() = playback.clearDecoderFallbackNote()
    override fun clearUserNotification() = playback.clearUserNotification()
    override fun stop() = playback.stop()
    override fun attachSurface(surface: Surface) = playback.attachSurface(surface)
    override fun detachSurface() = playback.detachSurface()
    override fun detachSurface(surface: Surface) = playback.detachSurface(surface)
    override fun surfaceChanged(width: Int, height: Int) = playback.surfaceChanged(width, height)
    override fun applySubtitleSettings(settings: AppSettings) = playback.applySubtitleSettings(settings)
    override fun applyPlaybackTweaks(settings: AppSettings) = playback.applyPlaybackTweaks(settings)
    override fun setSubtitleMarginY(margin: Int) = playback.setSubtitleMarginY(margin)
    override fun setVideoBackgroundActive(active: Boolean) = playback.setVideoBackgroundActive(active)
    override fun setBackgroundPlaying(active: Boolean) = playback.setBackgroundPlaying(active)
    override fun selectTrack(type: TrackType, id: String?) = playback.selectTrack(type, id)
    override fun selectAudioTrack(groupIndex: Int, trackIndex: Int) = playback.selectAudioTrack(groupIndex, trackIndex)
    override fun selectSubtitleTrack(groupIndex: Int?, trackIndex: Int?) = playback.selectSubtitleTrack(groupIndex, trackIndex)
    override fun selectSecondarySubtitleTrack(groupIndex: Int?, trackIndex: Int?) = playback.selectSecondarySubtitleTrack(groupIndex, trackIndex)
    override fun loadExternalSubtitle(uri: Uri, displayName: String, mimeType: String): Boolean =
        playback.loadExternalSubtitle(uri, displayName, mimeType)

    override fun getMediaInfo(): MediaInfo? = playback.getMediaInfo()
    override fun setVolumeBoost(percent: Int) = playback.setVolumeBoost(percent)
    override fun setVideoPan(panX: Float, panY: Float) = playback.setVideoPan(panX, panY)
    override fun resetVideoPan() = playback.resetVideoPan()
    override fun cycleAbLoop() = playback.cycleAbLoop()
    override fun clearAbLoop() = playback.clearAbLoop()
    override fun frameStep() = playback.frameStep()
    override fun frameBackStep() = playback.frameBackStep()
    override fun takeScreenshot(filePath: String): Boolean = playback.takeScreenshot(filePath)
    override fun getVideoFps(): Double? = playback.getVideoFps()

    override val videoWidth: Int get() = playback.videoWidth
    override val videoHeight: Int get() = playback.videoHeight

    // -- Rotation (issues #363, #536) -------------------------------------
    //
    // In Adaptive Rotation (Auto) mode, orientation follows the active
    // video's display aspect: landscape videos (videoWidth > videoHeight)
    // go SENSOR_LANDSCAPE and portrait/square videos stay SENSOR_PORTRAIT.
    // The transport row's rotation button sets a per-video session override
    // (which resets when the item changes), and an explicit Portrait or
    // Landscape lock in Settings (`autoScreenRotation = false`) always wins
    // over video aspect.

    private val _rotationOverride = MutableStateFlow<String?>(null)
    /** "landscape" / "portrait" while the user has toggled, null otherwise. */
    val rotationOverride: StateFlow<String?> = _rotationOverride.asStateFlow()

    private val _isTelevision = MutableStateFlow(false)

    private val _autoVideoLandscape = MutableStateFlow(
        initialAutoVideoLandscape(playbackState.value),
    )

    /** Reports whether the host window is an Android TV / Leanback display. */
    fun setTelevisionMode(isTv: Boolean) {
        _isTelevision.value = isTv
    }

    /**
     * Effective orientation the transport toggle shows (per-video override,
     * else video orientation in Auto mode, else persisted lock; TV is always landscape).
     */
    val isLandscapeOrientation: StateFlow<Boolean> = combine(
        _rotationOverride,
        _settings,
        _isTelevision,
        _autoVideoLandscape,
    ) { override, settings, isTv, autoLandscape ->
        resolveIsLandscape(override, settings, isTv, autoLandscape)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        resolveIsLandscape(
            _rotationOverride.value,
            _settings.value,
            _isTelevision.value,
            _autoVideoLandscape.value,
        ),
    )

    /** Activity orientation the screen applies via `requestedOrientation`. */
    val targetOrientation: StateFlow<Int> = combine(
        _rotationOverride,
        _settings,
        _isTelevision,
        _autoVideoLandscape,
    ) { override, settings, isTv, autoLandscape ->
        resolveTargetOrientation(override, settings, isTv, autoLandscape)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        resolveTargetOrientation(
            _rotationOverride.value,
            _settings.value,
            _isTelevision.value,
            _autoVideoLandscape.value,
        ),
    )

    /** The transport row's rotation button: portrait <-> landscape. */
    fun toggleRotation() {
        if (_isTelevision.value) return
        _rotationOverride.value =
            if (isLandscapeOrientation.value) "portrait" else "landscape"
    }

    init {
        // The per-video override is keyed to the current item so the next
        // video returns to auto/locked orientation rules cleanly.
        viewModelScope.launch {
            var lastItemId: String? = playbackState.value.currentItem?.id
            playbackState.collect { state ->
                val itemId = state.currentItem?.id
                if (itemId != lastItemId) {
                    lastItemId = itemId
                    val hadOverride = _rotationOverride.value != null
                    _rotationOverride.value = null
                    if (hadOverride && (state.videoWidth <= 0 || state.videoHeight <= 0)) {
                        _autoVideoLandscape.value = false
                    }
                }
                if (state.currentItem == null || !state.currentItem.isVideo) {
                    _autoVideoLandscape.value = false
                } else if (state.videoWidth > 0 && state.videoHeight > 0) {
                    _autoVideoLandscape.value = state.videoWidth > state.videoHeight
                }
            }
        }
    }

    // -- Keep screen on ----------------------------------------------------
    //
    // Keep the screen awake while a video is playing: without this
    // Android applies the system screen timeout mid-video. View
    // .keepScreenOn is the standard video-player mechanism: on while
    // a video is playing or loading, off when paused, audio-only, or
    // in PiP. The lock button does not change it: a locked player is
    // still a video being watched.

    private val _isInPipMode = MutableStateFlow(false)

    /** The screen reports PiP entry/exit; the decision stays here. */
    fun setPipMode(inPipMode: Boolean) {
        _isInPipMode.value = inPipMode
    }

    /** True while a video is playing or loading and not in PiP. */
    val keepScreenOn: StateFlow<Boolean> = combine(
        playbackState,
        _isInPipMode,
    ) { state, inPipMode ->
        state.currentItem?.isVideo == true && !inPipMode &&
            (state.isPlaying || state.isPreparing)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        resolveKeepScreenOn(playbackState.value, _isInPipMode.value),
    )

    // -- Persistence flows & playlist dialog state (audit §6) ----------------

    val customPlaylists: StateFlow<List<CustomPlaylist>> =
        persistenceRepository?.observePlaylists()
            ?.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
            ?: MutableStateFlow(emptyList())

    val isFavourite: StateFlow<Boolean> = playbackState
        .map { it.currentItem?.uri.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { uri ->
            if (uri.isNotBlank() && persistenceRepository != null) {
                persistenceRepository.observeIsFavourite(uri)
            } else {
                flowOf(false)
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun toggleFavourite() {
        val item = playbackState.value.currentItem ?: return
        val repo = persistenceRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.toggleFavourite(
                FavouriteItem(
                    mediaUri = item.uri,
                    mediaId = item.id,
                    title = item.title,
                    subtitle = item.subtitle,
                    isVideo = item.isVideo,
                    durationMs = item.durationMs,
                )
            )
        }
    }

    private val _showAddToPlaylistDialog = MutableStateFlow(false)
    val showAddToPlaylistDialog: StateFlow<Boolean> = _showAddToPlaylistDialog.asStateFlow()

    private val _showCreatePlaylistDialog = MutableStateFlow(false)
    val showCreatePlaylistDialog: StateFlow<Boolean> = _showCreatePlaylistDialog.asStateFlow()

    private val _pendingMediaForPlaylistAdd = MutableStateFlow<PlayableMedia?>(null)
    val pendingMediaForPlaylistAdd: StateFlow<PlayableMedia?> = _pendingMediaForPlaylistAdd.asStateFlow()

    fun showAddToPlaylist(media: PlayableMedia) {
        _pendingMediaForPlaylistAdd.value = media
        _showAddToPlaylistDialog.value = true
    }

    fun dismissAddToPlaylist() {
        _showAddToPlaylistDialog.value = false
        _pendingMediaForPlaylistAdd.value = null
    }

    fun openCreatePlaylist() {
        _showAddToPlaylistDialog.value = false
        _showCreatePlaylistDialog.value = true
    }

    fun dismissCreatePlaylist() {
        _showCreatePlaylistDialog.value = false
        if (_pendingMediaForPlaylistAdd.value != null) {
            _showAddToPlaylistDialog.value = true
        }
    }

    suspend fun addPendingToPlaylist(playlistId: Long): Boolean = withContext(ioDispatcher) {
        val media = _pendingMediaForPlaylistAdd.value ?: return@withContext false
        val repo = persistenceRepository ?: return@withContext false
        val rowId = repo.addItemToPlaylist(
            PlaylistItem(
                playlistId = playlistId,
                mediaUri = media.uri,
                mediaId = media.id,
                title = media.title,
                subtitle = media.subtitle,
                isVideo = media.isVideo,
                durationMs = media.durationMs,
            )
        )
        _showAddToPlaylistDialog.value = false
        _pendingMediaForPlaylistAdd.value = null
        rowId != -1L
    }

    suspend fun createPlaylistAndAddPending(
        name: String,
        isVideo: Boolean,
    ): CreatePlaylistOutcome = withContext(ioDispatcher) {
        val media = _pendingMediaForPlaylistAdd.value
        val repo = persistenceRepository ?: return@withContext CreatePlaylistOutcome.Failed
        try {
            val newId = repo.createPlaylist(name, isVideoPlaylist = isVideo)
            if (media != null) {
                val rowId = repo.addItemToPlaylist(
                    PlaylistItem(
                        playlistId = newId,
                        mediaUri = media.uri,
                        mediaId = media.id,
                        title = media.title,
                        subtitle = media.subtitle,
                        isVideo = media.isVideo,
                        durationMs = media.durationMs,
                    )
                )
                _showCreatePlaylistDialog.value = false
                _pendingMediaForPlaylistAdd.value = null
                if (rowId != -1L) {
                    CreatePlaylistOutcome.Added(name, added = 1, total = 1)
                } else {
                    CreatePlaylistOutcome.Added(name, added = 0, total = 1)
                }
            } else {
                _showCreatePlaylistDialog.value = false
                CreatePlaylistOutcome.Created(name)
            }
        } catch (_: Exception) {
            _showCreatePlaylistDialog.value = false
            if (media != null) {
                _showAddToPlaylistDialog.value = true
            }
            CreatePlaylistOutcome.Failed
        }
    }
}

private fun initialAutoVideoLandscape(state: PlaybackState): Boolean =
    state.currentItem?.isVideo == true &&
        state.videoWidth > 0 &&
        state.videoHeight > 0 &&
        state.videoWidth > state.videoHeight

/** Pure rotation resolution, kept testable through the ViewModel's flows. */
internal fun resolveIsLandscape(
    override: String?,
    settings: AppSettings,
    isTv: Boolean,
    autoVideoLandscape: Boolean = false,
): Boolean = when {
    isTv -> true
    override != null -> override.equals("landscape", ignoreCase = true)
    settings.autoScreenRotation -> autoVideoLandscape
    else -> settings.screenOrientation.equals("landscape", ignoreCase = true)
}

internal fun resolveTargetOrientation(
    override: String?,
    settings: AppSettings,
    isTv: Boolean,
    autoVideoLandscape: Boolean = false,
): Int = when {
    isTv -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    override.equals("landscape", ignoreCase = true) ->
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    override.equals("portrait", ignoreCase = true) ->
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    settings.autoScreenRotation ->
        if (autoVideoLandscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    settings.screenOrientation.equals("landscape", ignoreCase = true) ->
        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
}

private fun resolveKeepScreenOn(state: PlaybackState, inPipMode: Boolean): Boolean =
    state.currentItem?.isVideo == true && !inPipMode &&
        (state.isPlaying || state.isPreparing)
