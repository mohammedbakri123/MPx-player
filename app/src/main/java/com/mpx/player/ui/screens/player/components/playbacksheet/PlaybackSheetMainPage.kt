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
import androidx.compose.material.icons.filled.Settings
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
import com.mpx.player.domain.settings.PLAYER_DROPDOWN_ITEM_IDS
import com.mpx.player.domain.settings.orderedDropdownMainItems
import com.mpx.player.domain.settings.orderedDropdownMoreItems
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Level-1 minimal playback dropdown list driven by [AppSettings.playerDropdownMainItems].
 * Membership comes from the stored list; display order is the canonical
 * [PLAYER_DROPDOWN_ITEM_IDS] order (see [orderedDropdownMainItems]), so the
 * sheet list is identical on every opening in both the video and the music
 * player. The More ▸ footer shows only when there are unpromoted items
 * and [AppSettings.playerDropdownShowMore] is on (issue #665).
 */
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
    val mainIds = remember(currentSettings.playerDropdownMainItems) {
        orderedDropdownMainItems(currentSettings.playerDropdownMainItems)
    }
    val hasMoreItems = remember(mainIds) {
        PLAYER_DROPDOWN_ITEM_IDS.any { it !in mainIds }
    }
    PlaybackDropdownItemList(
        itemIds = mainIds,
        state = state,
        currentSettings = currentSettings,
        onPageChange = onPageChange,
        playbackController = playbackController,
        isFavourite = isFavourite,
        onToggleFavourite = onToggleFavourite,
        onEnterPip = onEnterPip,
        onToggleBackgroundPlay = onToggleBackgroundPlay,
        onReplayTutorial = onReplayTutorial,
        onAddToPlaylist = onAddToPlaylist,
        showMoreFooter = hasMoreItems && currentSettings.playerDropdownShowMore,
    )
}

/**
 * Level-2 secondary tools list containing all items not promoted into Level 1.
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
    val moreIds = remember(currentSettings.playerDropdownMainItems) {
        orderedDropdownMoreItems(currentSettings.playerDropdownMainItems)
    }
    PlaybackDropdownItemList(
        itemIds = moreIds,
        state = state,
        currentSettings = currentSettings,
        onPageChange = onPageChange,
        playbackController = playbackController,
        isFavourite = isFavourite,
        onToggleFavourite = onToggleFavourite,
        onEnterPip = onEnterPip,
        onToggleBackgroundPlay = onToggleBackgroundPlay,
        onReplayTutorial = onReplayTutorial,
        onAddToPlaylist = onAddToPlaylist,
        showMoreFooter = false,
    )
}

@Composable
private fun PlaybackDropdownItemList(
    itemIds: List<String>,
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
    showMoreFooter: Boolean,
) {
    val isVideo = state.currentItem?.isVideoPlayback == true
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lanCastUrl by remember { mutableStateOf(LocalMediaServer.currentStreamUrl) }
    var showLanCastDialog by remember { mutableStateOf(false) }

    val selectedAudio = state.audioTracks.firstOrNull { it.isSelected }?.label
        ?: stringResource(R.string.player_state_off)
    val selectedSub = state.subtitleTracks.firstOrNull { it.isSelected }?.label
        ?: stringResource(R.string.player_state_off)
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
    val isLocalMedia = state.currentItem != null &&
        !state.currentItem.uri.startsWith("http://", ignoreCase = true) &&
        !state.currentItem.uri.startsWith("https://", ignoreCase = true)

    Column(modifier = Modifier.fillMaxWidth()) {
        itemIds.forEach { id ->
            RenderDropdownItem(
                id = id,
                isVideo = isVideo,
                isLocalMedia = isLocalMedia,
                state = state,
                currentSettings = currentSettings,
                selectedAudio = selectedAudio,
                selectedSub = selectedSub,
                hasFilters = hasFilters,
                zoomActive = zoomActive,
                isFavourite = isFavourite,
                lanCastUrl = lanCastUrl,
                onLanCastClick = {
                    val media = state.currentItem ?: return@RenderDropdownItem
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
                onPageChange = onPageChange,
                playbackController = playbackController,
                onToggleFavourite = onToggleFavourite,
                onEnterPip = onEnterPip,
                onToggleBackgroundPlay = onToggleBackgroundPlay,
                onReplayTutorial = onReplayTutorial,
                onAddToPlaylist = onAddToPlaylist,
                context = context,
                scope = scope,
            )
        }
        if (showMoreFooter) {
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
private fun RenderDropdownItem(
    id: String,
    isVideo: Boolean,
    isLocalMedia: Boolean,
    state: PlaybackState,
    currentSettings: AppSettings,
    selectedAudio: String,
    selectedSub: String,
    hasFilters: Boolean,
    zoomActive: Boolean,
    isFavourite: Boolean,
    lanCastUrl: String?,
    onLanCastClick: () -> Unit,
    onPageChange: (PlaybackSheetPage?) -> Unit,
    playbackController: PlaybackController,
    onToggleFavourite: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleBackgroundPlay: () -> Unit,
    onReplayTutorial: () -> Unit,
    onAddToPlaylist: () -> Unit,
    context: Context,
    scope: CoroutineScope,
) {
    when (id) {
        "audio" -> DropdownMenuRow(
            icon = Icons.Filled.Audiotrack,
            title = stringResource(R.string.playback_sheet_audio_track),
            value = if (state.audioTracks.isEmpty()) null else selectedAudio,
            active = state.audioTracks.any { it.isSelected },
            showChevron = true,
            onClick = { onPageChange(PlaybackSheetPage.AudioTracks) },
        )
        "subtitles" -> if (isVideo) {
            DropdownMenuRow(
                icon = Icons.Filled.Subtitles,
                title = stringResource(R.string.playback_sheet_subtitle_track),
                value = selectedSub,
                active = state.subtitleTracks.any { it.isSelected },
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.SubtitleTracks) },
            )
        }
        "speed" -> DropdownSpeedRow(
            speed = state.speed,
            onDecrease = {
                playbackController.setSpeed((state.speed - 0.25f).coerceIn(0.25f, 4.0f))
            },
            onIncrease = {
                playbackController.setSpeed((state.speed + 0.25f).coerceIn(0.25f, 4.0f))
            },
            onOpenPresets = { onPageChange(PlaybackSheetPage.Speed) },
        )
        "aspect" -> if (isVideo) {
            DropdownMenuRow(
                icon = Icons.Filled.AspectRatio,
                title = stringResource(R.string.playback_sheet_aspect),
                value = stringResource(state.aspectRatio.labelRes),
                active = state.aspectRatio != AspectRatioMode.FIT,
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.AspectRatio) },
            )
        }
        "decoder" -> if (isVideo) {
            DropdownMenuRow(
                icon = Icons.Filled.Memory,
                title = stringResource(R.string.playback_sheet_decoder),
                value = state.decoderMode.label,
                active = false,
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.Decoder) },
            )
        }
        "sleep" -> DropdownMenuRow(
            icon = Icons.Filled.Timer,
            title = stringResource(R.string.player_sleep_timer),
            value = state.sleepTimerRemainingSeconds?.let { formatTimeMs(it * 1000L) }
                ?: stringResource(R.string.player_sleep_timer_off),
            active = state.sleepTimerRemainingSeconds != null,
            showChevron = true,
            onClick = { onPageChange(PlaybackSheetPage.SleepTimer) },
        )
        "music_settings" -> if (!isVideo) {
            DropdownMenuRow(
                icon = Icons.Filled.Tune,
                title = stringResource(R.string.player_menu_music_settings),
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.MusicSettings) },
            )
        }
        "filters" -> if (isVideo) {
            DropdownMenuRow(
                icon = Icons.Filled.Tune,
                title = stringResource(R.string.playback_sheet_video_filters),
                value = if (hasFilters) "On" else null,
                active = hasFilters,
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.VideoFilters) },
            )
        }
        "zoom" -> if (isVideo) {
            DropdownMenuRow(
                icon = Icons.Filled.ZoomIn,
                title = stringResource(R.string.playback_sheet_zoom),
                value = formatMultiplier(currentSettings.videoZoom),
                active = zoomActive,
                showChevron = true,
                onClick = { onPageChange(PlaybackSheetPage.Zoom) },
            )
        }
        "pip" -> if (isVideo) {
            DropdownMenuRow(
                icon = Icons.Filled.PictureInPictureAlt,
                title = stringResource(R.string.player_menu_popup_play),
                onClick = {
                    onPageChange(null)
                    onEnterPip()
                },
            )
        }
        "background" -> DropdownMenuRow(
            icon = Icons.Filled.Headphones,
            title = stringResource(R.string.playback_sheet_background_play),
            value = if (currentSettings.backgroundPlay) "On" else stringResource(R.string.player_state_off),
            active = currentSettings.backgroundPlay,
            onClick = onToggleBackgroundPlay,
        )
        "repeat" -> DropdownMenuRow(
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
        "shuffle" -> DropdownMenuRow(
            icon = Icons.Filled.Shuffle,
            title = stringResource(R.string.player_cd_shuffle),
            value = if (state.shuffleEnabled) "On" else stringResource(R.string.player_state_off),
            active = state.shuffleEnabled,
            onClick = { playbackController.setShuffleEnabled(!state.shuffleEnabled) },
        )
        "ab_loop" -> {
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
        }
        "screenshot" -> if (isVideo) {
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
        "favourite" -> DropdownMenuRow(
            icon = if (isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            title = stringResource(
                if (isFavourite) R.string.player_cd_favourite_remove else R.string.player_cd_favourite_add,
            ),
            active = isFavourite,
            onClick = onToggleFavourite,
        )
        "playlist" -> DropdownMenuRow(
            icon = Icons.AutoMirrored.Filled.PlaylistAdd,
            title = stringResource(R.string.player_menu_add_playlist),
            onClick = {
                onPageChange(null)
                onAddToPlaylist()
            },
        )
        "lan_cast" -> if (isLocalMedia) {
            DropdownMenuRow(
                icon = Icons.Filled.Cast,
                title = stringResource(R.string.player_lan_cast_title),
                value = if (lanCastUrl != null) "Live" else null,
                active = lanCastUrl != null,
                onClick = onLanCastClick,
            )
        }
        "media_info" -> DropdownMenuRow(
            icon = Icons.Filled.Info,
            title = stringResource(R.string.media_info_title),
            showChevron = true,
            onClick = { onPageChange(PlaybackSheetPage.MediaInfo) },
        )
        "tutorial" -> DropdownMenuRow(
            icon = Icons.Filled.Info,
            title = stringResource(R.string.player_menu_tutorial),
            onClick = {
                onPageChange(null)
                onReplayTutorial()
            },
        )
    }
}
