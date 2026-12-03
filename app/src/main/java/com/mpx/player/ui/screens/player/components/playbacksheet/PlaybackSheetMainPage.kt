package com.mpx.player.ui.screens.player.components.playbacksheet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AvTimer
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.mpx.player.network.LocalMediaServer
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.mpx.player.util.ScreenshotHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.PlaybackController
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.RepeatMode
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlin.math.abs

@Composable
internal fun PlaybackSheetMainPage(
    state: PlaybackState,
    currentSettings: AppSettings,
    onPageChange: (PlaybackSheetPage?) -> Unit,
    playbackController: PlaybackController,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleBackgroundPlay: () -> Unit,
    onReplayTutorial: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    val isVideo = state.currentItem?.isVideo == true
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lanCastUrl by remember { mutableStateOf(LocalMediaServer.currentStreamUrl) }
    var showLanCastDialog by remember { mutableStateOf(false) }

    Spacer(Modifier.height(12.dp))

    // 1. Expressive Quick-Action Tile Row (1-tap toggles, zero scrolling)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isVideo) {
            ExpressiveQuickTile(
                icon = Icons.Filled.PictureInPictureAlt,
                label = stringResource(R.string.player_menu_popup_play),
                active = false,
                onClick = {
                    onPageChange(null)
                    onEnterPip()
                },
                modifier = Modifier.weight(1f),
            )
        } else {
            ExpressiveQuickTile(
                icon = if (isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                label = stringResource(
                    if (isFavourite) R.string.player_cd_favourite_remove else R.string.player_cd_favourite_add,
                ),
                active = isFavourite,
                onClick = onToggleFavourite,
                modifier = Modifier.weight(1f),
            )
        }

        ExpressiveQuickTile(
            icon = Icons.Filled.Headphones,
            label = stringResource(R.string.playback_sheet_background_play),
            active = currentSettings.backgroundPlay,
            onClick = onToggleBackgroundPlay,
            modifier = Modifier.weight(1f),
        )

        ExpressiveQuickTile(
            icon = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
            label = when (state.repeatMode) {
                RepeatMode.ONE -> stringResource(R.string.player_cd_repeat_one)
                RepeatMode.ALL -> stringResource(R.string.player_cd_repeat_all)
                else -> stringResource(R.string.playback_sheet_repeat)
            },
            active = state.repeatMode != RepeatMode.OFF,
            onClick = { playbackController.cycleRepeatMode() },
            modifier = Modifier.weight(1f),
        )

        ExpressiveQuickTile(
            icon = Icons.Filled.Shuffle,
            label = stringResource(R.string.player_cd_shuffle),
            active = state.shuffleEnabled,
            onClick = { playbackController.setShuffleEnabled(!state.shuffleEnabled) },
            modifier = Modifier.weight(1f),
        )
    }

    if (isVideo) {
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val abLabel = when {
                state.abLoopAMs != null && state.abLoopBMs != null -> "A↔B"
                state.abLoopAMs != null -> "A → ?"
                else -> stringResource(R.string.player_tool_ab_loop)
            }
            ExpressiveQuickTile(
                icon = Icons.Filled.Loop,
                label = abLabel,
                active = state.abLoopAMs != null,
                onClick = { playbackController.cycleAbLoop() },
                modifier = Modifier.weight(1f),
            )
            ExpressiveQuickTile(
                icon = Icons.Filled.SkipPrevious,
                label = stringResource(R.string.player_tool_frame_back),
                active = false,
                onClick = { playbackController.frameBackStep() },
                modifier = Modifier.weight(1f),
            )
            ExpressiveQuickTile(
                icon = Icons.Filled.SkipNext,
                label = stringResource(R.string.player_tool_frame_forward),
                active = false,
                onClick = { playbackController.frameStep() },
                modifier = Modifier.weight(1f),
            )
            ExpressiveQuickTile(
                icon = Icons.Filled.CameraAlt,
                label = stringResource(R.string.player_tool_screenshot),
                active = false,
                onClick = {
                    onPageChange(null)
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            ScreenshotHelper.captureAndSave(context) { path ->
                                playbackController.takeScreenshot(path)
                            }
                        }
                        Toast.makeText(
                            context,
                            context.getString(
                                if (saved) R.string.player_screenshot_saved else R.string.player_screenshot_failed,
                            ),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }

    Spacer(Modifier.height(14.dp))

    // 2. Inline Expressive Speed Segmented Pill Bar
    ExpressiveGroupedCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Speed,
                contentDescription = stringResource(R.string.playback_sheet_speed_title),
                tint = MpxTheme.colors.primary,
                modifier = Modifier.size(20.dp),
            )
            listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                val selected = abs(state.speed - speed) < 0.01f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) MpxTheme.colors.primary
                            else MpxTheme.colors.surfaceElevated.copy(alpha = 0.7f),
                        )
                        .mpxFocusHighlight(RoundedCornerShape(14.dp))
                        .clickable { playbackController.setSpeed(speed) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = formatMultiplier(speed),
                        color = if (selected) Color.White else MpxTheme.colors.textPrimary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp,
                        maxLines = 1,
                    )
                }
            }
            IconButton(
                onClick = { onPageChange(PlaybackSheetPage.Speed) },
                modifier = Modifier
                    .size(36.dp)
                    .mpxFocusHighlight(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = stringResource(R.string.playback_sheet_speed_title),
                    tint = MpxTheme.colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    // 3. Audio & Subtitles Group
    PlaybackSheetSectionTitle(stringResource(R.string.playback_sheet_audio_track))
    ExpressiveGroupedCard {
        PlaybackSheetRow(
            icon = Icons.Filled.Audiotrack,
            title = stringResource(R.string.playback_sheet_audio_track),
            value = if (state.audioTracks.isEmpty()) {
                null
            } else {
                state.audioTracks.firstOrNull { it.isSelected }?.label
                    ?: stringResource(R.string.player_state_off)
            },
            onClick = { onPageChange(PlaybackSheetPage.AudioTracks) },
            showChevron = true,
        )
        GroupDivider()
        PlaybackSheetRow(
            icon = Icons.Filled.AvTimer,
            title = stringResource(R.string.playback_sheet_audio_delay),
            value = formatDelaySeconds(currentSettings.audioDelayMs),
            onClick = { onPageChange(PlaybackSheetPage.AudioDelay) },
            showChevron = true,
        )
        if (isVideo) {
            GroupDivider()
            PlaybackSheetRow(
                icon = Icons.Filled.Subtitles,
                title = stringResource(R.string.playback_sheet_subtitle_track),
                value = state.subtitleTracks.firstOrNull { it.isSelected }?.label
                    ?: stringResource(R.string.player_state_off),
                onClick = { onPageChange(PlaybackSheetPage.SubtitleTracks) },
                showChevron = true,
            )
            GroupDivider()
            PlaybackSheetRow(
                icon = Icons.Filled.AvTimer,
                title = stringResource(R.string.subtitle_sync_header),
                value = formatDelaySeconds(currentSettings.subtitleDelayMs),
                onClick = { onPageChange(PlaybackSheetPage.SubtitleDelay) },
                showChevron = true,
            )
            GroupDivider()
            PlaybackSheetRow(
                icon = Icons.Filled.Tune,
                title = stringResource(R.string.playback_sheet_subtitle_settings),
                value = null,
                onClick = { onPageChange(PlaybackSheetPage.SubtitleSettings) },
                showChevron = true,
            )
        }
    }

    // 4. Video & Display Group (video only)
    if (isVideo) {
        PlaybackSheetSectionTitle(stringResource(R.string.playback_sheet_aspect))
        ExpressiveGroupedCard {
            PlaybackSheetRow(
                icon = Icons.Filled.AspectRatio,
                title = stringResource(R.string.playback_sheet_aspect),
                value = stringResource(state.aspectRatio.labelRes),
                onClick = { onPageChange(PlaybackSheetPage.AspectRatio) },
                showChevron = true,
            )
            GroupDivider()
            PlaybackSheetRow(
                icon = Icons.Filled.ZoomIn,
                title = stringResource(R.string.playback_sheet_zoom),
                value = formatMultiplier(currentSettings.videoZoom),
                onClick = { onPageChange(PlaybackSheetPage.Zoom) },
                showChevron = true,
            )
            GroupDivider()
            val hasFilters = currentSettings.videoBrightness != 0 ||
                currentSettings.videoContrast != 0 ||
                currentSettings.videoSaturation != 0 ||
                currentSettings.videoGamma != 0 ||
                currentSettings.videoDeband ||
                currentSettings.videoMirror ||
                currentSettings.videoFlipVertical ||
                currentSettings.ambientModeEnabled ||
                !currentSettings.hdrToneMapping.equals("auto", ignoreCase = true)
            PlaybackSheetRow(
                icon = Icons.Filled.Tune,
                title = stringResource(R.string.playback_sheet_video_filters),
                value = if (hasFilters) "On" else null,
                onClick = { onPageChange(PlaybackSheetPage.VideoFilters) },
                showChevron = true,
            )
            GroupDivider()
            PlaybackSheetRow(
                icon = Icons.Filled.Memory,
                title = stringResource(R.string.playback_sheet_decoder),
                value = state.decoderMode.label,
                onClick = { onPageChange(PlaybackSheetPage.Decoder) },
                showChevron = true,
            )
        }
    }

    // 5. Tools & Library Group
    PlaybackSheetSectionTitle(stringResource(R.string.playback_sheet_title))
    ExpressiveGroupedCard {
        PlaybackSheetRow(
            icon = Icons.Filled.Timer,
            title = stringResource(R.string.player_sleep_timer),
            value = state.sleepTimerRemainingSeconds?.let { formatTimeMs(it * 1000L) }
                ?: stringResource(R.string.player_sleep_timer_off),
            onClick = { onPageChange(PlaybackSheetPage.SleepTimer) },
            showChevron = true,
        )
        if (isVideo) {
            GroupDivider()
            PlaybackSheetRow(
                icon = if (isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                title = if (isFavourite) {
                    stringResource(R.string.player_cd_favourite_remove)
                } else {
                    stringResource(R.string.player_cd_favourite_add)
                },
                value = null,
                onClick = onToggleFavourite,
            )
        }
        GroupDivider()
        PlaybackSheetRow(
            icon = Icons.AutoMirrored.Filled.PlaylistAdd,
            title = stringResource(R.string.player_menu_add_playlist),
            value = null,
            onClick = {
                onPageChange(null)
                onAddToPlaylist()
            },
        )
        val isLocalMedia = state.currentItem != null &&
            !state.currentItem.uri.startsWith("http://", ignoreCase = true) &&
            !state.currentItem.uri.startsWith("https://", ignoreCase = true)
        if (isLocalMedia) {
            GroupDivider()
            PlaybackSheetRow(
                icon = Icons.Filled.Cast,
                title = stringResource(R.string.player_lan_cast_title),
                value = if (lanCastUrl != null) "Live" else null,
                onClick = {
                    val media = state.currentItem ?: return@PlaybackSheetRow
                    val url = LocalMediaServer.currentStreamUrl ?: LocalMediaServer.start(context, media)
                    if (url != null) {
                        lanCastUrl = url
                        showLanCastDialog = true
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.player_lan_cast_unavailable),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
            )
        }
        if (isVideo) {
            GroupDivider()
            PlaybackSheetRow(
                icon = Icons.Filled.Info,
                title = stringResource(R.string.media_info_title),
                value = null,
                onClick = { onPageChange(PlaybackSheetPage.MediaInfo) },
                showChevron = true,
            )
        }
        GroupDivider()
        PlaybackSheetRow(
            icon = Icons.Filled.Info,
            title = stringResource(R.string.player_menu_tutorial),
            value = null,
            onClick = {
                onPageChange(null)
                onReplayTutorial()
            },
        )
    }

    // 6. Compact About Card
    PlaybackSheetSectionTitle(stringResource(R.string.playback_sheet_section_about))
    ExpressiveGroupedCard {
        PlaybackSheetRow(
            icon = Icons.Filled.Info,
            title = stringResource(R.string.playback_sheet_about_title),
            value = state.currentItem?.title,
            onClick = null,
        )
        GroupDivider()
        PlaybackSheetRow(
            icon = Icons.Filled.Timer,
            title = stringResource(R.string.playback_sheet_about_duration),
            value = formatTimeMs(
                if (state.durationMs > 0) state.durationMs
                else state.currentItem?.durationMs ?: 0L,
            ),
            onClick = null,
        )
        GroupDivider()
        PlaybackSheetRow(
            icon = Icons.Filled.Memory,
            title = stringResource(R.string.playback_sheet_about_codec),
            value = state.activeDecoderName ?: stringResource(R.string.player_codec_initializing),
            onClick = null,
        )
    }

    if (showLanCastDialog && lanCastUrl != null) {
        val activeUrl = lanCastUrl!!
        AlertDialog(
            onDismissRequest = { showLanCastDialog = false },
            title = { Text(stringResource(R.string.player_lan_cast_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.player_lan_cast_desc),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = activeUrl,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MpxTheme.colors.primary,
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("MPx Stream URL", activeUrl))
                            Toast.makeText(context, context.getString(R.string.player_lan_cast_copied), Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Text(stringResource(R.string.player_lan_cast_copy))
                    }
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, activeUrl)
                                putExtra(Intent.EXTRA_SUBJECT, state.currentItem?.title ?: "MPx Stream")
                            }
                            context.startActivity(Intent.createChooser(intent, context.getString(R.string.player_lan_cast_share)))
                        },
                    ) {
                        Text(stringResource(R.string.player_lan_cast_share))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        LocalMediaServer.stop()
                        lanCastUrl = null
                        showLanCastDialog = false
                    },
                ) {
                    Text(stringResource(R.string.player_lan_cast_stop))
                }
            },
        )
    }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 60.dp, end = 16.dp),
        color = MpxTheme.colors.border.copy(alpha = 0.55f),
        thickness = MpxHairline,
    )
}
