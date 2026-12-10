package com.mpx.player.ui.screens.player.components.playbacksheet

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AvTimer
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.network.LocalMediaServer
import com.mpx.player.playback.AspectRatioMode
import com.mpx.player.playback.DecoderMode
import com.mpx.player.playback.PlaybackController
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.RepeatMode
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.screens.settings.parsePlaybackSheetSectionsLayout
import com.mpx.player.ui.screens.settings.parsePlaybackSheetTilesLayout
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.util.ScreenshotHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Composable
internal fun PlaybackSheetMainPage(
    state: PlaybackState,
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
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

    val sectionIds = remember(
        currentSettings.playbackSheetSectionsLayout,
        currentSettings.hiddenPlaybackSheetSectionIds,
    ) {
        parsePlaybackSheetSectionsLayout(
            currentSettings.playbackSheetSectionsLayout,
            currentSettings.hiddenPlaybackSheetSectionIds,
        )
    }

    val tileIds = remember(
        currentSettings.playbackSheetTilesLayout,
        currentSettings.hiddenPlaybackSheetTileIds,
        isVideo,
    ) {
        parsePlaybackSheetTilesLayout(
            currentSettings.playbackSheetTilesLayout,
            currentSettings.hiddenPlaybackSheetTileIds,
        ).filter { id ->
            when (id) {
                "ab_loop", "frame_back", "frame_forward", "screenshot" -> isVideo
                else -> true
            }
        }
    }

    Spacer(Modifier.height(10.dp))

    var hasRenderedSection = false
    sectionIds.forEach { sectionId ->
        when (sectionId) {
            "quick_tiles" -> if (tileIds.isNotEmpty()) {
                if (hasRenderedSection) Spacer(Modifier.height(12.dp))
                PlaybackSheetQuickTilesSection(
                    tileIds = tileIds,
                    isVideo = isVideo,
                    state = state,
                    currentSettings = currentSettings,
                    isFavourite = isFavourite,
                    onPageChange = onPageChange,
                    playbackController = playbackController,
                    onToggleFavourite = onToggleFavourite,
                    onEnterPip = onEnterPip,
                    onToggleBackgroundPlay = onToggleBackgroundPlay,
                    context = context,
                    scope = scope,
                )
                hasRenderedSection = true
            }
            "speed_bar" -> {
                if (hasRenderedSection) Spacer(Modifier.height(12.dp))
                PlaybackSheetSpeedBarSection(
                    state = state,
                    onPageChange = onPageChange,
                    playbackController = playbackController,
                )
                hasRenderedSection = true
            }
            "audio_subtitles" -> {
                if (hasRenderedSection) Spacer(Modifier.height(12.dp))
                PlaybackSheetAudioSubtitlesSection(
                    isVideo = isVideo,
                    state = state,
                    currentSettings = currentSettings,
                    onPageChange = onPageChange,
                )
                hasRenderedSection = true
            }
            "video_display" -> if (isVideo) {
                if (hasRenderedSection) Spacer(Modifier.height(12.dp))
                PlaybackSheetVideoDisplaySection(
                    state = state,
                    currentSettings = currentSettings,
                    onSettingsChanged = onSettingsChanged,
                    playbackController = playbackController,
                    onPageChange = onPageChange,
                )
                hasRenderedSection = true
            }
            "tools_library" -> {
                PlaybackSheetToolsLibrarySection(
                    isVideo = isVideo,
                    state = state,
                    isFavourite = isFavourite,
                    lanCastUrl = lanCastUrl,
                    onLanCastClick = {
                        val media = state.currentItem ?: return@PlaybackSheetToolsLibrarySection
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
                    onToggleFavourite = onToggleFavourite,
                    onAddToPlaylist = onAddToPlaylist,
                    onReplayTutorial = onReplayTutorial,
                )
                hasRenderedSection = true
            }
            "about" -> {
                if (hasRenderedSection) Spacer(Modifier.height(12.dp))
                PlaybackSheetAboutSection(state = state)
                hasRenderedSection = true
            }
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
private fun PlaybackSheetQuickTilesSection(
    tileIds: List<String>,
    isVideo: Boolean,
    state: PlaybackState,
    currentSettings: AppSettings,
    isFavourite: Boolean,
    onPageChange: (PlaybackSheetPage?) -> Unit,
    playbackController: PlaybackController,
    onToggleFavourite: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleBackgroundPlay: () -> Unit,
    context: Context,
    scope: CoroutineScope,
) {
    val rows = tileIds.chunked(4)
    rows.forEachIndexed { rowIndex, rowTileIds ->
        if (rowIndex > 0) Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            rowTileIds.forEach { tileId ->
                when (tileId) {
                    "pip" -> if (isVideo) {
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
                    "background" -> ExpressiveQuickTile(
                        icon = Icons.Filled.Headphones,
                        label = stringResource(R.string.playback_sheet_background_play),
                        active = currentSettings.backgroundPlay,
                        onClick = onToggleBackgroundPlay,
                        modifier = Modifier.weight(1f),
                    )
                    "repeat" -> ExpressiveQuickTile(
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
                    "shuffle" -> ExpressiveQuickTile(
                        icon = Icons.Filled.Shuffle,
                        label = stringResource(R.string.player_cd_shuffle),
                        active = state.shuffleEnabled,
                        onClick = { playbackController.setShuffleEnabled(!state.shuffleEnabled) },
                        modifier = Modifier.weight(1f),
                    )
                    "ab_loop" -> {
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
                    }
                    "frame_back" -> ExpressiveQuickTile(
                        icon = Icons.Filled.SkipPrevious,
                        label = stringResource(R.string.player_tool_frame_back),
                        active = false,
                        onClick = { playbackController.frameBackStep() },
                        modifier = Modifier.weight(1f),
                    )
                    "frame_forward" -> ExpressiveQuickTile(
                        icon = Icons.Filled.SkipNext,
                        label = stringResource(R.string.player_tool_frame_forward),
                        active = false,
                        onClick = { playbackController.frameStep() },
                        modifier = Modifier.weight(1f),
                    )
                    "screenshot" -> ExpressiveQuickTile(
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
        }
    }
}

@Composable
private fun PlaybackSheetSpeedBarSection(
    state: PlaybackState,
    onPageChange: (PlaybackSheetPage?) -> Unit,
    playbackController: PlaybackController,
) {
    ExpressiveGroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Speed,
                    contentDescription = null,
                    tint = MpxTheme.colors.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.playback_sheet_speed_title),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MpxTheme.colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatMultiplier(state.speed),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MpxTheme.colors.primary,
                )
                IconButton(
                    onClick = { onPageChange(PlaybackSheetPage.Speed) },
                    modifier = Modifier
                        .size(28.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = stringResource(R.string.playback_sheet_speed_title),
                        tint = MpxTheme.colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                    PlaybackSegmentPill(
                        label = formatMultiplier(speed),
                        selected = abs(state.speed - speed) < 0.01f,
                        onClick = { playbackController.setSpeed(speed) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaybackSheetAudioSubtitlesSection(
    isVideo: Boolean,
    state: PlaybackState,
    currentSettings: AppSettings,
    onPageChange: (PlaybackSheetPage?) -> Unit,
) {
    val selectedAudio = state.audioTracks.firstOrNull { it.isSelected }?.label
        ?: stringResource(R.string.player_state_off)
    val selectedSub = state.subtitleTracks.firstOrNull { it.isSelected }?.label
        ?: stringResource(R.string.player_state_off)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlaybackQuickSelectCard(
                icon = Icons.Filled.Audiotrack,
                label = stringResource(R.string.playback_sheet_audio_track),
                value = selectedAudio,
                active = state.audioTracks.any { it.isSelected },
                onClick = { onPageChange(PlaybackSheetPage.AudioTracks) },
                modifier = Modifier.weight(1f),
            )
            if (isVideo) {
                PlaybackQuickSelectCard(
                    icon = Icons.Filled.Subtitles,
                    label = stringResource(R.string.playback_sheet_subtitle_track),
                    value = selectedSub,
                    active = state.subtitleTracks.any { it.isSelected },
                    onClick = { onPageChange(PlaybackSheetPage.SubtitleTracks) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val audioDelayActive = currentSettings.audioDelayMs != 0
            PlaybackActionPill(
                icon = Icons.Filled.AvTimer,
                label = if (audioDelayActive) {
                    formatDelaySeconds(currentSettings.audioDelayMs)
                } else {
                    stringResource(R.string.playback_sheet_audio_delay)
                },
                active = audioDelayActive,
                onClick = { onPageChange(PlaybackSheetPage.AudioDelay) },
                modifier = Modifier.weight(1f),
            )
            if (isVideo) {
                val subDelayActive = currentSettings.subtitleDelayMs != 0
                PlaybackActionPill(
                    icon = Icons.Filled.AvTimer,
                    label = if (subDelayActive) {
                        formatDelaySeconds(currentSettings.subtitleDelayMs)
                    } else {
                        stringResource(R.string.subtitle_sync_header)
                    },
                    active = subDelayActive,
                    onClick = { onPageChange(PlaybackSheetPage.SubtitleDelay) },
                    modifier = Modifier.weight(1f),
                )
                PlaybackActionPill(
                    icon = Icons.Filled.Tune,
                    label = stringResource(R.string.playback_sheet_subtitle_settings),
                    active = false,
                    onClick = { onPageChange(PlaybackSheetPage.SubtitleSettings) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PlaybackSheetVideoDisplaySection(
    state: PlaybackState,
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    playbackController: PlaybackController,
    onPageChange: (PlaybackSheetPage?) -> Unit,
) {
    val quickAspects = remember {
        listOf(
            AspectRatioMode.FIT,
            AspectRatioMode.FILL,
            AspectRatioMode.ZOOM,
            AspectRatioMode.SIXTEEN_NINE,
        )
    }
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

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExpressiveGroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 1-tap Aspect Ratio row
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AspectRatio,
                            contentDescription = null,
                            tint = MpxTheme.colors.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.playback_sheet_aspect),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MpxTheme.colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(state.aspectRatio.labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MpxTheme.colors.primary,
                        )
                        IconButton(
                            onClick = { onPageChange(PlaybackSheetPage.AspectRatio) },
                            modifier = Modifier
                                .size(28.dp)
                                .mpxFocusHighlight(CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = stringResource(R.string.playback_sheet_aspect),
                                tint = MpxTheme.colors.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        quickAspects.forEach { mode ->
                            PlaybackSegmentPill(
                                label = stringResource(mode.labelRes),
                                selected = state.aspectRatio == mode,
                                onClick = { playbackController.setAspectRatio(mode) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = MpxTheme.colors.border.copy(alpha = 0.45f),
                    thickness = MpxHairline,
                )

                // 1-tap Decoder row (HW / HW+ / SW)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPageChange(PlaybackSheetPage.Decoder) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = null,
                            tint = MpxTheme.colors.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.playback_sheet_decoder),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MpxTheme.colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = state.activeDecoderName ?: state.decoderMode.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MpxTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DecoderMode.values().forEach { mode ->
                            val supported = mode !in state.unsupportedDecoderModes
                            PlaybackSegmentPill(
                                label = mode.label,
                                selected = state.decoderMode == mode && supported,
                                enabled = supported,
                                onClick = {
                                    playbackController.setDecoderMode(mode)
                                    onSettingsChanged(currentSettings.copy(decoderMode = mode.label))
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlaybackActionPill(
                icon = Icons.Filled.ZoomIn,
                label = if (zoomActive) {
                    "${stringResource(R.string.playback_sheet_zoom)} · ${formatMultiplier(currentSettings.videoZoom)}"
                } else {
                    stringResource(R.string.playback_sheet_zoom)
                },
                active = zoomActive,
                onClick = { onPageChange(PlaybackSheetPage.Zoom) },
                modifier = Modifier.weight(1f),
            )
            PlaybackActionPill(
                icon = Icons.Filled.Tune,
                label = if (hasFilters) {
                    "${stringResource(R.string.playback_sheet_video_filters)} · On"
                } else {
                    stringResource(R.string.playback_sheet_video_filters)
                },
                active = hasFilters,
                onClick = { onPageChange(PlaybackSheetPage.VideoFilters) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PlaybackSheetToolsLibrarySection(
    isVideo: Boolean,
    state: PlaybackState,
    isFavourite: Boolean,
    lanCastUrl: String?,
    onLanCastClick: () -> Unit,
    onPageChange: (PlaybackSheetPage?) -> Unit,
    onToggleFavourite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onReplayTutorial: () -> Unit,
) {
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
                onClick = onLanCastClick,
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
}

@Composable
private fun PlaybackSheetAboutSection(state: PlaybackState) {
    val durationText = formatTimeMs(
        if (state.durationMs > 0) state.durationMs
        else state.currentItem?.durationMs ?: 0L,
    )
    val codecText = state.activeDecoderName ?: stringResource(R.string.player_codec_initializing)
    ExpressiveGroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = state.currentItem?.title ?: stringResource(R.string.playback_sheet_about_title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MpxTheme.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$durationText · $codecText",
                style = MaterialTheme.typography.labelSmall,
                color = MpxTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 54.dp, end = 14.dp),
        color = MpxTheme.colors.border.copy(alpha = 0.5f),
        thickness = MpxHairline,
    )
}
