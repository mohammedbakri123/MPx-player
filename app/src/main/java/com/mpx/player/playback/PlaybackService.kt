package com.mpx.player.playback

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.support.v4.media.session.MediaSessionCompat
import android.util.Log
import androidx.media.session.MediaButtonReceiver
import com.mpx.player.data.settings.SharedPrefsAppSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * MediaSession foreground service for background audio playback and video
 * audio-only continuation.
 */
class PlaybackService : Service(), KoinComponent {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private val playbackCoordinator: PlaybackCoordinator by inject()
    private lateinit var mediaSession: MediaSessionCompat
    private val notificationHelper by lazy { PlaybackNotificationHelper(this) }
    private lateinit var artworkLoader: PlaybackArtworkLoader

    private var isForegroundActive = false
    private var lastNotificationSnapshot: NotificationSnapshot? = null
    private var lastMediaSessionPositionMs: Long = -1L
    private var lastMediaSessionElapsedMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        artworkLoader = PlaybackArtworkLoader(this, serviceScope) {
            updateSessionAndNotification(playbackCoordinator.playbackState.value)
        }
        notificationHelper.createNotificationChannel()
        initMediaSession()
        observePlaybackState()
    }

    private fun initMediaSession() {
        mediaSession = MediaSessionCompat(this, "MPxMediaSession").apply {
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS,
            )
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = playbackCoordinator.play()
                override fun onPause() = playbackCoordinator.pause()
                override fun onSkipToNext() = playbackCoordinator.skipNext()
                override fun onSkipToPrevious() = playbackCoordinator.skipPrevious()
                override fun onSeekTo(pos: Long) = playbackCoordinator.seekTo(pos)
                override fun onStop() = stopPlaybackAndService()
            })
            isActive = true
        }
    }

    private fun stopPlaybackAndService() {
        playbackCoordinator.stop()
        stopForegroundInternal(removeNotification = true)
        stopSelf()
    }

    private fun promoteToForegroundIfNeeded() {
        if (!isForegroundActive) {
            updateSessionAndNotification(
                playbackCoordinator.playbackState.value,
                forceForegroundIfStarting = true,
            )
        }
    }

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
                promoteToForegroundIfNeeded()
            }
            ACTION_PAUSE -> playbackCoordinator.pause()
            ACTION_TOGGLE -> {
                playbackCoordinator.togglePlayPause()
                promoteToForegroundIfNeeded()
            }
            ACTION_NEXT -> {
                playbackCoordinator.skipNext()
                promoteToForegroundIfNeeded()
            }
            ACTION_PREVIOUS -> {
                playbackCoordinator.skipPrevious()
                promoteToForegroundIfNeeded()
            }
            ACTION_SEEK_FORWARD_10 ->
                playbackCoordinator.skipForward(playbackCoordinator.getDoubleTapSeekDurationMs())
            ACTION_SEEK_BACKWARD_10 ->
                playbackCoordinator.skipBackward(playbackCoordinator.getDoubleTapSeekDurationMs())
            ACTION_STOP -> stopPlaybackAndService()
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
            startForegroundWithMediaType(notificationHelper.buildMinimalForegroundNotification())
            isForegroundActive = true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to promote minimal PlaybackService before stop", e)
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

        val artwork = artworkLoader.ensureArtworkRequested(currentItem)
        val snapshot = NotificationSnapshot(
            item = currentItem,
            isPlaying = state.isPlaying,
            speed = state.speed,
            durationMs = state.durationMs,
            artworkKey = artworkLoader.loadedArtworkKey,
            hasArtwork = artwork != null,
        )
        val nowElapsed = SystemClock.elapsedRealtime()
        val needsFullRebuild = snapshot != lastNotificationSnapshot || (forceForegroundIfStarting && !isForegroundActive)

        if (!needsFullRebuild) {
            val expectedPosMs = if (lastMediaSessionPositionMs >= 0L && state.isPlaying) {
                lastMediaSessionPositionMs + ((nowElapsed - lastMediaSessionElapsedMs) * state.speed).toLong()
            } else {
                lastMediaSessionPositionMs
            }
            if (lastMediaSessionPositionMs < 0L || kotlin.math.abs(state.currentPositionMs - expectedPosMs) > POSITION_DRIFT_THRESHOLD_MS) {
                updateMediaSessionState(state, nowElapsed)
            }
            return
        }
        lastNotificationSnapshot = snapshot

        updateMediaSessionState(state, nowElapsed)
        notificationHelper.updateMediaSessionMetadata(mediaSession, currentItem, state.durationMs, artwork)
        val notification = notificationHelper.buildPlaybackNotification(mediaSession, currentItem, state.isPlaying, artwork)

        if (state.isPlaying || (forceForegroundIfStarting && !isForegroundActive)) {
            try {
                startForegroundWithMediaType(notification)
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

    private fun startForegroundWithMediaType(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateMediaSessionState(state: PlaybackState, nowElapsed: Long) {
        notificationHelper.updateMediaSessionPlaybackState(mediaSession, state, nowElapsed)
        lastMediaSessionPositionMs = state.currentPositionMs
        lastMediaSessionElapsedMs = nowElapsed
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
        artworkLoader.clear()
        serviceJob.cancel()
        mediaSession.isActive = false
        mediaSession.release()
        stopForegroundInternal(removeNotification = true)
    }

    override fun onBind(intent: Intent?): IBinder? = null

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
        private const val POSITION_DRIFT_THRESHOLD_MS = 2_500L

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
            if (!allowBackground) return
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
            } catch (e: Exception) {
                Log.w(TAG, "Unable to stop PlaybackService", e)
            }
        }

        /**
         * Marks background playback state (video-background vs audio-only) on
         * [coordinator] and promotes [PlaybackService] for active playback.
         */
        fun startForActivePlayback(
            context: Context,
            coordinator: PlaybackCoordinator,
            isVideo: Boolean,
        ) {
            if (isVideo) {
                coordinator.setVideoBackgroundActive(true)
            } else {
                coordinator.setBackgroundPlaying(true)
            }
            start(context, allowBackground = true)
        }
    }
}
