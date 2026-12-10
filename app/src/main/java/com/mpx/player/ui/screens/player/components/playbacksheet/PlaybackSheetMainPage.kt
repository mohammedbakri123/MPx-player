package com.mpx.player.ui.screens.player.components.playbacksheet

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.network.LocalMediaServer
import com.mpx.player.playback.AspectRatioMode
import com.mpx.player.playback.PlaybackController
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.RepeatMode
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.util.ScreenshotHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Level-1 minimal playback dropdown list: 7 crisp, scannable rows covering the
 * core mid-playback controls without section headers or card-in-card clutter.
 */
@Composable
internal fun PlaybackSheetMainPage(
    state: PlaybackState,
    onPageChange: (PlaybackSheetPage?) -> Unit,
    playbackController: PlaybackController,
) {
    val isVideo = state.currentItem?.isVideo == true
    val selectedAudio = state.audioTracks.firstOrNull { it.isSelected }?.label
        ?: stringResource(R.string.player_state_off)
    val selectedSub = state.subtitleTracks.firstOrNull { it.isSelected }?.label
        ?: stringResource(R.string.player_state_off)

    Column(modifier = Modifier.fillMaxWidth()) {
        DropdownMenuRow(
            icon = Icons.Filled.Audiotrack,
            title = stringResource(R.string.playback_sheet_audio_track),
            value = if (state.audioTracks.isEmpty()) null else selectedAudio,
            active = state.audioTracks.any { it.isSelected },
            showChevron = true,
            onClick = { onPageChange(PlaybackSheetPage.AudioTracks) },
        )
        if (isVideo) {
            DropdownMenuRow(
                icon = Icons.Filled.Subtitles,
                title = stringResource(R.string.playback_sheet_subtitle_track),
                value = selectedSub,
                active = state.subtitleTracks.any { it.isSelected },
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.SubtitleTracks) },
            )
        }
        DropdownSpeedRow(
            speed = state.speed,
            onDecrease = {
                playbackController.setSpeed((state.speed - 0.25f).coerceIn(0.25f, 4.0f))
            },
            onIncrease = {
                playbackController.setSpeed((state.speed + 0.25f).coerceIn(0.25f, 4.0f))
            },
            onOpenPresets = { onPageChange(PlaybackSheetPage.Speed) },
        )
        if (isVideo) {
            DropdownMenuRow(
                icon = Icons.Filled.AspectRatio,
                title = stringResource(R.string.playback_sheet_aspect),
                value = stringResource(state.aspectRatio.labelRes),
                active = state.aspectRatio != AspectRatioMode.FIT,
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.AspectRatio) },
            )
            DropdownMenuRow(
                icon = Icons.Filled.Memory,
                title = stringResource(R.string.playback_sheet_decoder),
                value = state.decoderMode.label,
                active = false,
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.Decoder) },
            )
        }
        DropdownMenuRow(
            icon = Icons.Filled.Timer,
            title = stringResource(R.string.player_sleep_timer),
            value = state.sleepTimerRemainingSeconds?.let { formatTimeMs(it * 1000L) }
                ?: stringResource(R.string.player_sleep_timer_off),
            active = state.sleepTimerRemainingSeconds != null,
            showChevron = true,
            onClick = { onPageChange(PlaybackSheetPage.SleepTimer) },
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            color = MpxTheme.colors.border.copy(alpha = 0.45f),
            thickness = MpxHairline,
        )
        DropdownMenuRow(
            icon = Icons.Filled.MoreHoriz,
            title = stringResource(R.string.action_more),
            showChevron = true,
            onClick = { onPageChange(PlaybackSheetPage.More) },
        )
    }
}

/**
 * Level-2 secondary tools list inside the same minimal dropdown card.
 */
@Composable
internal fun PlaybackSheetMorePage(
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

    val hasFilters = currentSettings.videoBrightness != 0 ||
        currentSettings.videoContrast != 0 ||
        currentSettings.videoSaturation != 0 ||
        currentSettings.videoGamma != 0 ||
        currentSettings.videoDeband ||
        currentSettings.videoMirror ||
        currentSettings.videoFlipVertical ||
        currentSettings.ambientModeEnabled ||
        !currentSettings.hdrToneMapping.equals("auto", ignoreCase = true)
    val zoomActive = abs(currentSettings.videoZoom - 1f) > 0.01f

    Column(modifier = Modifier.fillMaxWidth()) {
        if (isVideo) {
            DropdownMenuRow(
                icon = Icons.Filled.Tune,
                title = stringResource(R.string.playback_sheet_video_filters),
                value = if (hasFilters) "On" else null,
                active = hasFilters,
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.VideoFilters) },
            )
            DropdownMenuRow(
                icon = Icons.Filled.ZoomIn,
                title = stringResource(R.string.playback_sheet_zoom),
                value = formatMultiplier(currentSettings.videoZoom),
                active = zoomActive,
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.Zoom) },
            )
            DropdownMenuRow(
                icon = Icons.Filled.PictureInPictureAlt,
                title = stringResource(R.string.player_menu_popup_play),
                onClick = {
                    onPageChange(null)
                    onEnterPip()
                },
            )
        }
        DropdownMenuRow(
            icon = Icons.Filled.Headphones,
            title = stringResource(R.string.playback_sheet_background_play),
            value = if (currentSettings.backgroundPlay) "On" else stringResource(R.string.player_state_off),
            active = currentSettings.backgroundPlay,
            onClick = onToggleBackgroundPlay,
        )
        DropdownMenuRow(
            icon = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
            title = stringResource(R.string.playback_sheet_repeat),
            value = when (state.repeatMode) {
                RepeatMode.ONE -> stringResource(R.string.player_cd_repeat_one)
                RepeatMode.ALL -> stringResource(R.string.player_cd_repeat_all)
                else -> stringResource(R.string.player_state_off)
            },
            active = state.repeatMode != RepeatMode.OFF,
            onClick = { playbackController.cycleRepeatMode() },
        )
        DropdownMenuRow(
            icon = Icons.Filled.Shuffle,
            title = stringResource(R.string.player_cd_shuffle),
            value = if (state.shuffleEnabled) "On" else stringResource(R.string.player_state_off),
            active = state.shuffleEnabled,
            onClick = { playbackController.setShuffleEnabled(!state.shuffleEnabled) },
        )
        if (isVideo) {
            val abValue = when {
                state.abLoopAMs != null && state.abLoopBMs != null -> "A↔B"
                state.abLoopAMs != null -> "A → ?"
                else -> stringResource(R.string.player_state_off)
            }
            DropdownMenuRow(
                icon = Icons.Filled.Loop,
                title = stringResource(R.string.player_tool_ab_loop),
                value = abValue,
                active = state.abLoopAMs != null,
                onClick = { playbackController.cycleAbLoop() },
            )
            DropdownMenuRow(
                icon = Icons.Filled.CameraAlt,
                title = stringResource(R.string.player_tool_screenshot),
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
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            color = MpxTheme.colors.border.copy(alpha = 0.45f),
            thickness = MpxHairline,
        )
        DropdownMenuRow(
            icon = if (isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            title = stringResource(
                if (isFavourite) R.string.player_cd_favourite_remove else R.string.player_cd_favourite_add,
            ),
            active = isFavourite,
            onClick = onToggleFavourite,
        )
        DropdownMenuRow(
            icon = Icons.AutoMirrored.Filled.PlaylistAdd,
            title = stringResource(R.string.player_menu_add_playlist),
            onClick = {
                onPageChange(null)
                onAddToPlaylist()
            },
        )
        val isLocalMedia = state.currentItem != null &&
            !state.currentItem.uri.startsWith("http://", ignoreCase = true) &&
            !state.currentItem.uri.startsWith("https://", ignoreCase = true)
        if (isLocalMedia) {
            DropdownMenuRow(
                icon = Icons.Filled.Cast,
                title = stringResource(R.string.player_lan_cast_title),
                value = if (lanCastUrl != null) "Live" else null,
                active = lanCastUrl != null,
                onClick = {
                    val media = state.currentItem ?: return@DropdownMenuRow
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
            DropdownMenuRow(
                icon = Icons.Filled.Info,
                title = stringResource(R.string.media_info_title),
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.MediaInfo) },
            )
        }
        DropdownMenuRow(
            icon = Icons.Filled.Info,
            title = stringResource(R.string.player_menu_tutorial),
            onClick = {
                onPageChange(null)
                onReplayTutorial()
            },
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
