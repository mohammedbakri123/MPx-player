package com.mpx.player.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import android.os.IBinder
import android.os.SystemClock
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat as MediaNotificationCompat
import androidx.media.session.MediaButtonReceiver
import com.mpx.player.MainActivity
import com.mpx.player.R
import com.mpx.player.data.settings.SharedPrefsAppSettingsRepository
import com.mpx.player.ui.screens.player.PlayerActivity
import com.mpx.player.util.ThumbnailLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Real MediaSession foreground service for background audio playback.
 * Keeps mpv playback alive when the app is backgrounded or screen is turned off,
 * provides rich lockscreen & notification media controls with play/pause/next/previous,
 * and maintains honest reporting for video audio-only continuation.
 *
 * Migration Phase 3 step 5: the coordinator comes from Koin (the
 * same `single` the rest of the app uses), not from a
 * `getInstance` factory — the service is a [KoinComponent] so it
 * can inject. Koin starts in [com.mpx.player.MpxApplication] before
 * any service is created, so the lazy inject resolves on first use
 * in [onCreate], exactly when the old factory call ran.
 */
class PlaybackService : Service(), KoinComponent {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private val playbackCoordinator: PlaybackCoordinator by inject()
    private lateinit var mediaSession: MediaSessionCompat
    private var isForegroundActive = false

    // Issue #284: the values the notification / MediaSession were last
    // rebuilt from. updateSessionAndNotification runs on every
    // playbackState emission — including the 250 ms position ticker —
    // but the notification shows no position at all and the MediaSession
    // only needs a 1-second position granularity (the system
    // extrapolates the seek bar from the update time + speed), so a
    // rebuild is skipped unless something displayed actually changed.
    // Play/pause and track changes still rebuild immediately (they
    // change the snapshot), and seeks land within one 1-second bucket.
    private var lastNotificationSnapshot: NotificationSnapshot? = null
    private var lastMediaSessionPositionMs: Long = -1L
    private var lastMediaSessionElapsedMs: Long = 0L
    private var artworkLoadJob: Job? = null
    private var loadedArtworkKey: String? = null
    private var loadedArtworkBitmap: Bitmap? = null

    override fun onCreate() {
        super.onCreate()

        createNotificationChannel()
        initMediaSession()
        observePlaybackState()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MPx Media Playback",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "MPx Background Media Playback and Controls"
                setShowBadge(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun initMediaSession() {
        mediaSession = MediaSessionCompat(this, "MPxMediaSession").apply {
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS,
            )
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    playbackCoordinator.play()
                }

                override fun onPause() {
                    playbackCoordinator.pause()
                }

                override fun onSkipToNext() {
                    playbackCoordinator.skipNext()
                }

                override fun onSkipToPrevious() {
                    playbackCoordinator.skipPrevious()
                }

                override fun onSeekTo(pos: Long) {
                    playbackCoordinator.seekTo(pos)
                }

                override fun onStop() {
                    playbackCoordinator.stop()
                    stopForegroundInternal(removeNotification = true)
                    stopSelf()
                }

                override fun onMediaButtonEvent(mediaButtonEvent: Intent?): Boolean {
                    return super.onMediaButtonEvent(mediaButtonEvent)
                }
            })
            isActive = true
        }
    }

    /** Issue #351: the PiP seek duration is the double-tap skip setting, read fresh on every tap. */
    private fun skipDurationMs(): Long =
        playbackCoordinator.getDoubleTapSeekDurationMs()

    private fun observePlaybackState() {
        serviceScope.launch {
            playbackCoordinator.playbackState.collectLatest { state ->
                updateSessionAndNotification(state)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MediaButtonReceiver.handleIntent(mediaSession, intent)

        when (intent?.action) {
            ACTION_PLAY -> {
                playbackCoordinator.play()
                if (!isForegroundActive) {
                    updateSessionAndNotification(
                        playbackCoordinator.playbackState.value,
                        forceForegroundIfStarting = true,
                    )
                }
            }
            ACTION_PAUSE -> playbackCoordinator.pause()
            ACTION_TOGGLE -> {
                playbackCoordinator.togglePlayPause()
                if (!isForegroundActive) {
                    updateSessionAndNotification(
                        playbackCoordinator.playbackState.value,
                        forceForegroundIfStarting = true,
                    )
                }
            }
            ACTION_NEXT -> {
                playbackCoordinator.skipNext()
                if (!isForegroundActive) {
                    updateSessionAndNotification(
                        playbackCoordinator.playbackState.value,
                        forceForegroundIfStarting = true,
                    )
                }
            }
            ACTION_PREVIOUS -> {
                playbackCoordinator.skipPrevious()
                if (!isForegroundActive) {
                    updateSessionAndNotification(
                        playbackCoordinator.playbackState.value,
                        forceForegroundIfStarting = true,
                    )
                }
            }
            // Issue #351: PiP seek follows the double-tap skip setting
            // (5/10/15/30 s, default 10), read live here so a changed
            // setting applies even to PiP params built earlier. The
            // ACTION_SEEK_*_10 names are legacy identifiers only — the
            // duration is no longer 10 s by definition.
            ACTION_SEEK_FORWARD_10 -> playbackCoordinator.skipForward(skipDurationMs())
            ACTION_SEEK_BACKWARD_10 -> playbackCoordinator.skipBackward(skipDurationMs())
            ACTION_STOP -> {
                playbackCoordinator.stop()
                stopForegroundInternal(removeNotification = true)
                stopSelf()
            }
            ACTION_START -> {
                if (playbackCoordinator.isBackgroundPlayEnabled()) {
                    updateSessionAndNotification(
                        playbackCoordinator.playbackState.value,
                        forceForegroundIfStarting = true,
                    )
                } else {
                    ensureForegroundBeforeStop()
                    stopForegroundInternal(removeNotification = true)
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureForegroundBeforeStop() {
        if (isForegroundActive || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val minimal = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_small)
                .setContentTitle("MPx Player")
                .setSilent(true)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    minimal,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, minimal)
            }
            isForegroundActive = true
        } catch (_: Exception) {
        }
    }

    private fun updateSessionAndNotification(
        state: PlaybackState,
        forceForegroundIfStarting: Boolean = false,
    ) {
        if (!playbackCoordinator.isBackgroundPlayEnabled()) {
            if (forceForegroundIfStarting) ensureForegroundBeforeStop()
            stopForegroundInternal(removeNotification = true)
            stopSelf()
            return
        }

        val currentItem = state.currentItem
        if (currentItem == null) {
            if (forceForegroundIfStarting) ensureForegroundBeforeStop()
            if (!state.isPlaying) {
                stopForegroundInternal(removeNotification = true)
                stopSelf()
            }
            return
        }

        // Issue #284: rebuild only when something the notification or
        // MediaSession shows actually changed — track (title/subtitle/
        // video-vs-audio), play state, speed, duration, or the 1-second
        // position bucket. The 250 ms ticker otherwise emits an identical
        // snapshot 4x/second and each one used to rebuild the full
        // notification (4 PendingIntents), MediaSession state, and
        // metadata. The stop paths above still run on every emission.
        ensureArtworkRequested(currentItem)
        val artwork = toNotificationSafeBitmap(loadedArtworkBitmap)

        val snapshot = NotificationSnapshot(
            item = currentItem,
            isPlaying = state.isPlaying,
            speed = state.speed,
            durationMs = state.durationMs,
            artworkKey = loadedArtworkKey,
            hasArtwork = artwork != null,
        )
        val nowElapsed = SystemClock.elapsedRealtime()
        val needsFullRebuild = snapshot != lastNotificationSnapshot || (forceForegroundIfStarting && !isForegroundActive)

        // Android's MediaSession extrapolates the lockscreen/notification seek bar
        // from (position, speed, updateTime). Only push a lightweight PlaybackState
        // update when the position drifted by > 2.5s (e.g. user seek) without
        // rebuilding PendingIntents or calling startForeground() every second.
        if (!needsFullRebuild) {
            val expectedPosMs = if (lastMediaSessionPositionMs >= 0L && state.isPlaying) {
                lastMediaSessionPositionMs + ((nowElapsed - lastMediaSessionElapsedMs) * state.speed).toLong()
            } else {
                lastMediaSessionPositionMs
            }
            if (lastMediaSessionPositionMs < 0L || kotlin.math.abs(state.currentPositionMs - expectedPosMs) > 2_500L) {
                updateMediaSessionPlaybackState(state, nowElapsed)
            }
            return
        }
        lastNotificationSnapshot = snapshot

        // 1. Update MediaSession PlaybackState
        updateMediaSessionPlaybackState(state, nowElapsed)

        // 2. Update MediaSession Metadata
        val metadataBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentItem.title)
            .putString(
                MediaMetadataCompat.METADATA_KEY_ARTIST,
                currentItem.subtitle.ifBlank { getString(R.string.app_name) },
            )
            .putString(
                MediaMetadataCompat.METADATA_KEY_ALBUM,
                if (currentItem.isVideo) getString(R.string.media_session_album_video) else getString(R.string.media_session_album_music),
            )
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, state.durationMs)
        if (artwork != null) {
            metadataBuilder
                .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork)
                .putBitmap(MediaMetadataCompat.METADATA_KEY_ART, artwork)
                .putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, artwork)
        }
        mediaSession.setMetadata(metadataBuilder.build())

        // 3. Build Notification
        val openAppIntent = if (currentItem.isVideo) {
            Intent(this, PlayerActivity::class.java).apply {
                action = ACTION_OPEN_PLAYER
                putExtra(EXTRA_OPEN_PLAYER, true)
            }
        } else {
            Intent(this, MainActivity::class.java).apply {
                action = ACTION_OPEN_PLAYER
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_PLAYER, true)
            }
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val prevPendingIntent = serviceActionPendingIntent(
            requestCode = 1,
            action = ACTION_PREVIOUS,
            foreground = true,
        )

        val togglePendingIntent = serviceActionPendingIntent(
            requestCode = 2,
            action = if (state.isPlaying) ACTION_PAUSE else ACTION_PLAY,
            foreground = !state.isPlaying,
        )

        val nextPendingIntent = serviceActionPendingIntent(
            requestCode = 3,
            action = ACTION_NEXT,
            foreground = true,
        )

        val stopPendingIntent = serviceActionPendingIntent(
            requestCode = 4,
            action = ACTION_STOP,
            foreground = false,
        )

        // Localised notification text (issue #99): action titles and
        // subtexts were hardcoded English before.
        val honestSubtext = if (currentItem.isVideo) {
            getString(R.string.notification_subtext_bg_video)
        } else {
            getString(R.string.notification_subtext_music)
        }

        val notificationBuilder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_small)
            .setLargeIcon(artwork)
            .setContentTitle(currentItem.title)
            .setContentText(currentItem.subtitle.ifBlank { if (currentItem.isVideo) getString(R.string.notification_content_video_bg) else getString(R.string.notification_content_track) })
            .setSubText(honestSubtext)
            .setContentIntent(openAppPendingIntent)
            .setDeleteIntent(stopPendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(state.isPlaying)
            .addAction(
                NotificationCompat.Action(
                    R.drawable.ic_notification_prev,
                    getString(R.string.mini_player_prev),
                    prevPendingIntent,
                ),
            )
            .addAction(
                NotificationCompat.Action(
                    if (state.isPlaying) R.drawable.ic_notification_pause else R.drawable.ic_notification_play,
                    if (state.isPlaying) getString(R.string.mini_player_pause) else getString(R.string.mini_player_play),
                    togglePendingIntent,
                ),
            )
            .addAction(
                NotificationCompat.Action(
                    R.drawable.ic_notification_next,
                    getString(R.string.mini_player_next),
                    nextPendingIntent,
                ),
            )
            .addAction(
                NotificationCompat.Action(
                    R.drawable.ic_notification_close,
                    getString(R.string.mini_player_close),
                    stopPendingIntent,
                ),
            )
            .setStyle(
                MediaNotificationCompat.MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
                    .setShowCancelButton(true)
                    .setCancelButtonIntent(stopPendingIntent),
            )

        val notification = notificationBuilder.build()

        if (state.isPlaying || (forceForegroundIfStarting && !isForegroundActive)) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                isForegroundActive = true
            } catch (e: Exception) {
                Log.w(TAG, "Unable to promote PlaybackService to foreground", e)
            }
        } else {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIFICATION_ID, notification)
            if (isForegroundActive) {
                stopForegroundInternal(removeNotification = false)
            }
        }
    }

    private fun serviceActionPendingIntent(
        requestCode: Int,
        action: String,
        foreground: Boolean,
    ): PendingIntent {
        val intent = Intent(this, PlaybackService::class.java).apply { this.action = action }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (foreground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(this, requestCode, intent, flags)
        } else {
            PendingIntent.getService(this, requestCode, intent, flags)
        }
    }

    private fun stopForegroundInternal(removeNotification: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(
                if (removeNotification) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH,
            )
        } else {
            @Suppress("DEPRECATION")
            stopForeground(removeNotification)
        }
        if (removeNotification) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(NOTIFICATION_ID)
        }
        isForegroundActive = false
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (playbackCoordinator.onTaskRemoved()) {
            stopForegroundInternal(removeNotification = true)
            stopSelf()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Note (D-11): playbackCoordinator.release() is intentionally NOT called here.
        // The coordinator and engine are process-lifetime singles; MainActivity may
        // still be alive and active after the background playback service stops.
        artworkLoadJob?.cancel()
        artworkLoadJob = null
        loadedArtworkKey = null
        loadedArtworkBitmap = null
        serviceJob.cancel()
        mediaSession.isActive = false
        mediaSession.release()
        stopForegroundInternal(removeNotification = true)
    }

    private fun artworkKeyFor(item: PlayableMedia): String =
        "${if (item.isVideo) "v" else "a"}|${item.id}|${item.filePath.orEmpty()}|${item.uri}"

    private fun ensureArtworkRequested(item: PlayableMedia) {
        val key = artworkKeyFor(item)
        if (key == loadedArtworkKey) return

        artworkLoadJob?.cancel()
        loadedArtworkKey = key
        val cached = toNotificationSafeBitmap(getCachedArtwork(item))
        loadedArtworkBitmap = cached
        if (cached != null) return

        artworkLoadJob = serviceScope.launch {
            val fetched = withContext(Dispatchers.IO) {
                toNotificationSafeBitmap(loadArtworkSync(item))
            }
            if (fetched != null && loadedArtworkKey == key) {
                loadedArtworkBitmap = fetched
                updateSessionAndNotification(playbackCoordinator.playbackState.value)
            }
        }
    }

    private fun getCachedArtwork(item: PlayableMedia): Bitmap? {
        val primaryPath = item.filePath?.takeIf { it.isNotBlank() } ?: item.uri
        return if (item.isVideo) {
            val videoId = item.id.toLongOrNull() ?: -1L
            ThumbnailLoader.getCached(ThumbnailLoader.videoCacheKey(this, videoId, primaryPath))
                ?: item.uri.takeIf { it != primaryPath }?.let { uri ->
                    ThumbnailLoader.getCached(ThumbnailLoader.videoCacheKey(this, videoId, uri))
                }
        } else {
            ThumbnailLoader.getCached(ThumbnailLoader.audioTrackCacheKey(this, item.id, primaryPath))
                ?: item.uri.takeIf { it != primaryPath }?.let { uri ->
                    ThumbnailLoader.getCached(ThumbnailLoader.audioTrackCacheKey(this, item.id, uri))
                }
        }
    }

    private fun loadArtworkSync(item: PlayableMedia): Bitmap? {
        val primaryPath = item.filePath?.takeIf { it.isNotBlank() } ?: item.uri
        return if (item.isVideo) {
            val videoId = item.id.toLongOrNull() ?: -1L
            ThumbnailLoader.loadVideoThumbnail(
                context = this,
                videoId = videoId,
                filePath = primaryPath,
                width = NOTIFICATION_ARTWORK_SIZE_PX,
                height = NOTIFICATION_ARTWORK_SIZE_PX,
            ) ?: item.uri.takeIf { it != primaryPath }?.let { uri ->
                ThumbnailLoader.loadVideoThumbnail(
                    context = this,
                    videoId = videoId,
                    filePath = uri,
                    width = NOTIFICATION_ARTWORK_SIZE_PX,
                    height = NOTIFICATION_ARTWORK_SIZE_PX,
                )
            }
        } else {
            ThumbnailLoader.loadAudioTrackThumbnail(
                context = this,
                trackId = item.id,
                trackPath = primaryPath,
                width = NOTIFICATION_ARTWORK_SIZE_PX,
                height = NOTIFICATION_ARTWORK_SIZE_PX,
            ) ?: item.uri.takeIf { it != primaryPath }?.let { uri ->
                ThumbnailLoader.loadAudioTrackThumbnail(
                    context = this,
                    trackId = item.id,
                    trackPath = uri,
                    width = NOTIFICATION_ARTWORK_SIZE_PX,
                    height = NOTIFICATION_ARTWORK_SIZE_PX,
                )
            }
        }
    }

    private fun toNotificationSafeBitmap(bitmap: Bitmap?): Bitmap? {
        if (bitmap == null || bitmap.isRecycled) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            try {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            } catch (_: Exception) {
                null
            }
        } else {
            bitmap
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Issue #284: the values the notification / MediaSession actually
     * display. [PlayableMedia] is a data class, so equality covers
     * title/subtitle/video-vs-audio; [positionBucketMs] is the position
     * in whole seconds — the MediaSession seek bar is extrapolated by
     * the system from the update time + speed, so 1-second granularity
     * is smooth while the 250 ms ticker no longer triggers a rebuild.
     */
    private fun updateMediaSessionPlaybackState(state: PlaybackState, nowElapsed: Long) {
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP

        val playbackStateCompat = PlaybackStateCompat.Builder()
            .setActions(actions)
            .setState(
                if (state.isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                state.currentPositionMs,
                if (state.isPlaying) state.speed else 0f,
                nowElapsed,
            )
            .build()
        mediaSession.setPlaybackState(playbackStateCompat)
        lastMediaSessionPositionMs = state.currentPositionMs
        lastMediaSessionElapsedMs = nowElapsed
    }

    private data class NotificationSnapshot(
        val item: PlayableMedia?,
        val isPlaying: Boolean,
        val speed: Float,
        val durationMs: Long,
        val artworkKey: String? = null,
        val hasArtwork: Boolean = false,
    )

    companion object {
        private const val TAG = "PlaybackService"
        private const val NOTIFICATION_ARTWORK_SIZE_PX = 512

        const val CHANNEL_ID = "mpx_playback_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.mpx.player.playback.ACTION_START"
        const val ACTION_PLAY = "com.mpx.player.playback.ACTION_PLAY"
        const val ACTION_PAUSE = "com.mpx.player.playback.ACTION_PAUSE"
        const val ACTION_TOGGLE = "com.mpx.player.playback.ACTION_TOGGLE"
        const val ACTION_NEXT = "com.mpx.player.playback.ACTION_NEXT"
        const val ACTION_PREVIOUS = "com.mpx.player.playback.ACTION_PREVIOUS"
        const val ACTION_SEEK_FORWARD_10 = "com.mpx.player.playback.ACTION_SEEK_FORWARD_10"
        const val ACTION_SEEK_BACKWARD_10 = "com.mpx.player.playback.ACTION_SEEK_BACKWARD_10"
        const val ACTION_STOP = "com.mpx.player.playback.ACTION_STOP"
        const val ACTION_OPEN_PLAYER = "com.mpx.player.ACTION_OPEN_PLAYER"
        const val EXTRA_OPEN_PLAYER = "open_player"

        fun start(
            context: Context,
            allowBackground: Boolean = SharedPrefsAppSettingsRepository(context).load().backgroundPlay,
        ) {
            if (!allowBackground) {
                return
            }
            try {
                val intent = Intent(context, PlaybackService::class.java).apply {
                    action = ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start PlaybackService", e)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, PlaybackService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
