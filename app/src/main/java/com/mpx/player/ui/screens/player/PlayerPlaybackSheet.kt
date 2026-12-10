package com.mpx.player.ui.screens.player

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.MediaInfo
import com.mpx.player.playback.PlaybackController
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.components.MpxBottomSheet
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetAspectPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetAudioDelayPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetAudioTracksPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetDecoderPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetMainPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetMediaInfoPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetSleepPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetSpeedPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetSubtitleBrowsePage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetSubtitleDelayPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetSubtitleSettingsPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetSubtitleTracksPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetVideoFiltersPage
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetZoomPage
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

/**
 * Playback quick menu (issue #153, redesigned for fast 1-tap ergonomics):
 * presents as a sleek right-side drawer in landscape so the playing video
 * stays visible on the left, and as an [MpxBottomSheet] in portrait.
 *
 * The player is always dark (issue #152), so this surface is always dark too:
 * it relies on the MpxTheme(theme = "Dark") wrapper MainActivity puts around
 * the Player route — no theme handling of its own.
 */
enum class PlaybackSheetPage {
    Main,
    Speed,
    SleepTimer,
    Decoder,
    AspectRatio,
    Zoom,
    VideoFilters,
    AudioTracks,
    AudioDelay,
    SubtitleTracks,
    SubtitleBrowse,
    SubtitleDelay,
    SubtitleSettings,
    MediaInfo,
}

/**
 * Parameter object for [PlayerPlaybackSheet], collapsing the 14 parameters
 * into a single data class (§6, Step 5.5).
 */
@OptIn(ExperimentalMaterial3Api::class)
data class PlaybackSheetState(
    val page: PlaybackSheetPage,
    val onPageChange: (PlaybackSheetPage?) -> Unit,
    val state: PlaybackState,
    val currentSettings: AppSettings,
    val onSettingsChanged: (AppSettings) -> Unit,
    val playbackController: PlaybackController,
    val subtitleLauncher: ActivityResultLauncher<Array<String>>,
    val isFavourite: Boolean,
    val onToggleFavourite: () -> Unit,
    val onEnterPip: () -> Unit,
    val onToggleBackgroundPlay: () -> Unit,
    val onReplayTutorial: () -> Unit,
    val onAddToPlaylist: () -> Unit,
    val sheetState: SheetState,
    val getMediaInfo: () -> MediaInfo? = { null },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerPlaybackSheet(
    sheetState: PlaybackSheetState,
) {
    val dismiss = { sheetState.onPageChange(null) }
    val titleRes = when (sheetState.page) {
        PlaybackSheetPage.Main -> R.string.playback_sheet_title
        PlaybackSheetPage.Speed -> R.string.playback_sheet_speed_title
        PlaybackSheetPage.SleepTimer -> R.string.player_sleep_timer_dialog_title
        PlaybackSheetPage.Decoder -> R.string.player_dialog_decoder_selection
        PlaybackSheetPage.AspectRatio -> R.string.playback_sheet_aspect
        PlaybackSheetPage.Zoom -> R.string.playback_sheet_zoom
        PlaybackSheetPage.VideoFilters -> R.string.playback_sheet_video_filters
        PlaybackSheetPage.AudioTracks -> R.string.player_dialog_audio_tracks
        PlaybackSheetPage.AudioDelay -> R.string.playback_sheet_audio_delay
        PlaybackSheetPage.SubtitleTracks -> R.string.player_dialog_subtitle_selection
        PlaybackSheetPage.SubtitleBrowse -> R.string.player_subtitle_browse_title
        PlaybackSheetPage.SubtitleDelay -> R.string.subtitle_sync_header
        PlaybackSheetPage.SubtitleSettings -> R.string.playback_sheet_subtitle_settings
        PlaybackSheetPage.MediaInfo -> R.string.media_info_title
    }
    val subtitleReturnPage = remember {
        mutableStateOf(PlaybackSheetPage.Main)
    }
    val navigateBack: () -> Unit = {
        when (sheetState.page) {
            PlaybackSheetPage.SubtitleBrowse -> sheetState.onPageChange(PlaybackSheetPage.SubtitleTracks)
            PlaybackSheetPage.SubtitleSettings,
            PlaybackSheetPage.SubtitleDelay,
            -> {
                val target = subtitleReturnPage.value
                subtitleReturnPage.value = PlaybackSheetPage.Main
                sheetState.onPageChange(target)
            }
            PlaybackSheetPage.Main -> dismiss()
            else -> sheetState.onPageChange(PlaybackSheetPage.Main)
        }
    }
    BackHandler(enabled = sheetState.page != PlaybackSheetPage.Main, onBack = navigateBack)

    val scrollState = rememberScrollState()
    LaunchedEffect(sheetState.page) {
        if (sheetState.page == PlaybackSheetPage.Main || sheetState.page == PlaybackSheetPage.SubtitleTracks) {
            subtitleReturnPage.value = PlaybackSheetPage.Main
        }
        scrollState.scrollTo(0)
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val sheetBody: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            PlaybackSheetHeader(
                title = stringResource(titleRes),
                showBack = sheetState.page != PlaybackSheetPage.Main,
                onBack = navigateBack,
                onDismiss = dismiss,
                isSideDrawer = isLandscape,
            )
            HorizontalDivider(
                color = MpxTheme.colors.border.copy(alpha = 0.45f),
                thickness = MpxHairline,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = if (isLandscape) 16.dp else 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                PlaybackSheetPageContent(
                    sheetState = sheetState,
                    dismiss = dismiss,
                    onSetSubtitleReturnPage = { subtitleReturnPage.value = it },
                )
            }
        }
    }

    if (isLandscape) {
        var drawerVisible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { drawerVisible = true }
        Dialog(
            onDismissRequest = {
                if (sheetState.page != PlaybackSheetPage.Main) {
                    navigateBack()
                } else {
                    dismiss()
                }
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = dismiss,
                    ),
                contentAlignment = Alignment.CenterEnd,
            ) {
                AnimatedVisibility(
                    visible = drawerVisible,
                    enter = slideInHorizontally(animationSpec = tween(220)) { it } + fadeIn(tween(180)),
                    exit = slideOutHorizontally(animationSpec = tween(180)) { it } + fadeOut(tween(150)),
                ) {
                    val drawerShape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
                    Box(
                        modifier = Modifier
                            .width(368.dp)
                            .fillMaxHeight()
                            .clip(drawerShape)
                            .background(MpxTheme.colors.black.copy(alpha = 0.96f))
                            .border(
                                width = MpxHairline,
                                color = MpxTheme.colors.border.copy(alpha = 0.55f),
                                shape = drawerShape,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            )
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Vertical + WindowInsetsSides.End,
                                ),
                            ),
                    ) {
                        sheetBody()
                    }
                }
            }
        }
    } else {
        MpxBottomSheet(
            onDismiss = dismiss,
            sheetState = sheetState.sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .align(Alignment.CenterHorizontally),
            ) {
                sheetBody()
            }
        }
    }
}

@Composable
private fun PlaybackSheetHeader(
    title: String,
    showBack: Boolean,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    isSideDrawer: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (showBack) 6.dp else if (isSideDrawer) 16.dp else 20.dp,
                end = if (isSideDrawer) 10.dp else 12.dp,
                top = if (isSideDrawer) 10.dp else 2.dp,
                bottom = 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.mpxFocusHighlight(CircleShape),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MpxTheme.colors.textPrimary,
                )
            }
        }
        Text(
            text = title,
            style = if (isSideDrawer) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.titleLarge
            },
            fontWeight = FontWeight.Bold,
            color = MpxTheme.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MpxTheme.colors.surfaceVariant.copy(alpha = 0.85f))
                .mpxFocusHighlight(CircleShape)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.action_close),
                tint = MpxTheme.colors.textPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaybackSheetPageContent(
    sheetState: PlaybackSheetState,
    dismiss: () -> Unit,
    onSetSubtitleReturnPage: (PlaybackSheetPage) -> Unit,
) {
    AnimatedContent(
        targetState = sheetState.page,
        transitionSpec = {
            val forward = targetState != PlaybackSheetPage.Main &&
                !(initialState == PlaybackSheetPage.SubtitleBrowse && targetState == PlaybackSheetPage.SubtitleTracks)
            val dir = if (forward) 1 else -1
            (slideInHorizontally(animationSpec = tween(200)) { it / 4 * dir } + fadeIn(tween(200)))
                .togetherWith(
                    slideOutHorizontally(animationSpec = tween(160)) { -it / 4 * dir } + fadeOut(tween(140)),
                )
        },
        label = "playbackSheetPageTransition",
    ) { currentPage ->
        Column(modifier = Modifier.fillMaxWidth()) {
            when (currentPage) {
                PlaybackSheetPage.Main -> PlaybackSheetMainPage(
                    state = sheetState.state,
                    currentSettings = sheetState.currentSettings,
                    onSettingsChanged = sheetState.onSettingsChanged,
                    onPageChange = sheetState.onPageChange,
                    playbackController = sheetState.playbackController,
                    isFavourite = sheetState.isFavourite,
                    onToggleFavourite = sheetState.onToggleFavourite,
                    onEnterPip = sheetState.onEnterPip,
                    onToggleBackgroundPlay = sheetState.onToggleBackgroundPlay,
                    onReplayTutorial = sheetState.onReplayTutorial,
                    onAddToPlaylist = sheetState.onAddToPlaylist,
                )
                PlaybackSheetPage.Speed -> PlaybackSheetSpeedPage(
                    state = sheetState.state,
                    playbackController = sheetState.playbackController,
                )
                PlaybackSheetPage.SleepTimer -> PlaybackSheetSleepPage(
                    state = sheetState.state,
                    playbackController = sheetState.playbackController,
                )
                PlaybackSheetPage.Decoder -> PlaybackSheetDecoderPage(
                    state = sheetState.state,
                    currentSettings = sheetState.currentSettings,
                    onSettingsChanged = sheetState.onSettingsChanged,
                    playbackController = sheetState.playbackController,
                    onDismiss = dismiss,
                )
                PlaybackSheetPage.AspectRatio -> PlaybackSheetAspectPage(
                    state = sheetState.state,
                    playbackController = sheetState.playbackController,
                    onDismiss = dismiss,
                )
                PlaybackSheetPage.Zoom -> PlaybackSheetZoomPage(
                    currentSettings = sheetState.currentSettings,
                    onSettingsChanged = sheetState.onSettingsChanged,
                    playbackController = sheetState.playbackController,
                )
                PlaybackSheetPage.VideoFilters -> PlaybackSheetVideoFiltersPage(
                    currentSettings = sheetState.currentSettings,
                    onSettingsChanged = sheetState.onSettingsChanged,
                )
                PlaybackSheetPage.AudioTracks -> PlaybackSheetAudioTracksPage(
                    state = sheetState.state,
                    playbackController = sheetState.playbackController,
                    currentSettings = sheetState.currentSettings,
                    onSettingsChanged = sheetState.onSettingsChanged,
                    onDismiss = dismiss,
                )
                PlaybackSheetPage.AudioDelay -> PlaybackSheetAudioDelayPage(
                    currentSettings = sheetState.currentSettings,
                    onSettingsChanged = sheetState.onSettingsChanged,
                )
                PlaybackSheetPage.SubtitleTracks -> PlaybackSheetSubtitleTracksPage(
                    state = sheetState.state,
                    playbackController = sheetState.playbackController,
                    subtitleLauncher = sheetState.subtitleLauncher,
                    onDismiss = dismiss,
                    onOpenBrowse = { sheetState.onPageChange(PlaybackSheetPage.SubtitleBrowse) },
                    onOpenSubtitleSettings = {
                        onSetSubtitleReturnPage(PlaybackSheetPage.SubtitleTracks)
                        sheetState.onPageChange(PlaybackSheetPage.SubtitleSettings)
                    },
                    onOpenSubtitleDelay = {
                        onSetSubtitleReturnPage(PlaybackSheetPage.SubtitleTracks)
                        sheetState.onPageChange(PlaybackSheetPage.SubtitleDelay)
                    },
                )
                PlaybackSheetPage.SubtitleBrowse -> PlaybackSheetSubtitleBrowsePage(
                    state = sheetState.state,
                    playbackController = sheetState.playbackController,
                    subtitleLauncher = sheetState.subtitleLauncher,
                    onDismiss = dismiss,
                )
                PlaybackSheetPage.SubtitleDelay -> PlaybackSheetSubtitleDelayPage(
                    currentSettings = sheetState.currentSettings,
                    onSettingsChanged = sheetState.onSettingsChanged,
                )
                PlaybackSheetPage.SubtitleSettings -> PlaybackSheetSubtitleSettingsPage(
                    currentSettings = sheetState.currentSettings,
                    onSettingsChanged = sheetState.onSettingsChanged,
                )
                PlaybackSheetPage.MediaInfo -> PlaybackSheetMediaInfoPage(
                    mediaKey = "${sheetState.state.currentItem?.id}|${sheetState.state.activeDecoderName}",
                    getMediaInfo = sheetState.getMediaInfo,
                )
            }
        }
    }
}

/**
 * Backward-compatible overload accepting individual parameters.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerPlaybackSheet(
    page: PlaybackSheetPage,
    onPageChange: (PlaybackSheetPage?) -> Unit,
    state: PlaybackState,
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    playbackController: PlaybackController,
    subtitleLauncher: ActivityResultLauncher<Array<String>>,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleBackgroundPlay: () -> Unit,
    onReplayTutorial: () -> Unit,
    onAddToPlaylist: () -> Unit,
    sheetState: SheetState,
) = PlayerPlaybackSheet(
    sheetState = PlaybackSheetState(
        page = page,
        onPageChange = onPageChange,
        state = state,
        currentSettings = currentSettings,
        onSettingsChanged = onSettingsChanged,
        playbackController = playbackController,
        subtitleLauncher = subtitleLauncher,
        isFavourite = isFavourite,
        onToggleFavourite = onToggleFavourite,
        onEnterPip = onEnterPip,
        onToggleBackgroundPlay = onToggleBackgroundPlay,
        onReplayTutorial = onReplayTutorial,
        onAddToPlaylist = onAddToPlaylist,
        sheetState = sheetState,
    ),
)
