package com.mpx.player.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat as MediaNotificationCompat
import com.mpx.player.MainActivity
import com.mpx.player.R
import com.mpx.player.ui.screens.player.PlayerActivity

/**
 * Builds the MediaSession metadata/state and foreground notification for [PlaybackService].
 */
internal class PlaybackNotificationHelper(
    private val service: Service,
) {
    fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                PlaybackService.CHANNEL_ID,
                "MPx Media Playback",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "MPx Background Media Playback and Controls"
                setShowBadge(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            val manager = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun buildMinimalForegroundNotification(): Notification =
        NotificationCompat.Builder(service, PlaybackService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_small)
            .setContentTitle(service.getString(R.string.app_name))
            .setSilent(true)
            .build()

    fun updateMediaSessionMetadata(
        mediaSession: MediaSessionCompat,
        currentItem: PlayableMedia,
        durationMs: Long,
        artwork: Bitmap?,
    ) {
        val metadataBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentItem.title)
            .putString(
                MediaMetadataCompat.METADATA_KEY_ARTIST,
                currentItem.subtitle.ifBlank { service.getString(R.string.app_name) },
            )
            .putString(
                MediaMetadataCompat.METADATA_KEY_ALBUM,
                if (currentItem.isVideoPlayback) {
                    service.getString(R.string.media_session_album_video)
                } else {
                    service.getString(R.string.media_session_album_music)
                },
            )
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationMs)
        if (artwork != null) {
            metadataBuilder
                .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork)
                .putBitmap(MediaMetadataCompat.METADATA_KEY_ART, artwork)
                .putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, artwork)
        }
        mediaSession.setMetadata(metadataBuilder.build())
    }

    fun updateMediaSessionPlaybackState(
        mediaSession: MediaSessionCompat,
        state: PlaybackState,
        nowElapsed: Long,
    ) {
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
    }

    fun buildPlaybackNotification(
        mediaSession: MediaSessionCompat,
        currentItem: PlayableMedia,
        isPlaying: Boolean,
        artwork: Bitmap?,
    ): Notification {
        val openAppIntent = if (currentItem.isVideoPlayback) {
            Intent(service, PlayerActivity::class.java).apply {
                action = PlaybackService.ACTION_OPEN_PLAYER
                putExtra(PlaybackService.EXTRA_OPEN_PLAYER, true)
            }
        } else {
            Intent(service, MainActivity::class.java).apply {
                action = PlaybackService.ACTION_OPEN_PLAYER
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(PlaybackService.EXTRA_OPEN_PLAYER, true)
            }
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            service,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val prevPendingIntent = serviceActionPendingIntent(1, PlaybackService.ACTION_PREVIOUS, foreground = true)
        val togglePendingIntent = serviceActionPendingIntent(
            2,
            if (isPlaying) PlaybackService.ACTION_PAUSE else PlaybackService.ACTION_PLAY,
            foreground = !isPlaying,
        )
        val nextPendingIntent = serviceActionPendingIntent(3, PlaybackService.ACTION_NEXT, foreground = true)
        val stopPendingIntent = serviceActionPendingIntent(4, PlaybackService.ACTION_STOP, foreground = false)

        val honestSubtext = if (currentItem.isVideoPlayback) {
            service.getString(R.string.notification_subtext_bg_video)
        } else {
            service.getString(R.string.notification_subtext_music)
        }

        val fallbackContentText = if (currentItem.isVideoPlayback) {
            service.getString(R.string.notification_content_video_bg)
        } else {
            service.getString(R.string.notification_content_track)
        }

        return NotificationCompat.Builder(service, PlaybackService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_small)
            .setLargeIcon(artwork)
            .setContentTitle(currentItem.title)
            .setContentText(currentItem.subtitle.ifBlank { fallbackContentText })
            .setSubText(honestSubtext)
            .setContentIntent(openAppPendingIntent)
            .setDeleteIntent(stopPendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying)
            .addAction(
                NotificationCompat.Action(
                    R.drawable.ic_notification_prev,
                    service.getString(R.string.mini_player_prev),
                    prevPendingIntent,
                ),
            )
            .addAction(
                NotificationCompat.Action(
                    if (isPlaying) R.drawable.ic_notification_pause else R.drawable.ic_notification_play,
                    if (isPlaying) service.getString(R.string.mini_player_pause) else service.getString(R.string.mini_player_play),
                    togglePendingIntent,
                ),
            )
            .addAction(
                NotificationCompat.Action(
                    R.drawable.ic_notification_next,
                    service.getString(R.string.mini_player_next),
                    nextPendingIntent,
                ),
            )
            .addAction(
                NotificationCompat.Action(
                    R.drawable.ic_notification_close,
                    service.getString(R.string.mini_player_close),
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
            .build()
    }

    private fun serviceActionPendingIntent(
        requestCode: Int,
        action: String,
        foreground: Boolean,
    ): PendingIntent {
        val intent = Intent(service, PlaybackService::class.java).apply { this.action = action }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (foreground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(service, requestCode, intent, flags)
        } else {
            PendingIntent.getService(service, requestCode, intent, flags)
        }
    }
}
