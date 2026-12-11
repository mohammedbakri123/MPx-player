package com.mpx.player.ui.screens.player

import androidx.activity.compose.BackHandler
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.PlayerMenuPosition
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
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetMorePage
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
 * Minimal anchored floating dropdown menu for in-playback controls.
 *
 * Keeps the video unobstructed in both landscape and portrait by floating
 * a compact 280dp popover in the top-end corner (mirroring automatically in
 * RTL) with a light dismiss scrim. Heavy slider/preview screens like
 * [PlaybackSheetPage.SubtitleSettings] open in a compact [MpxBottomSheet].
 */
enum class PlaybackSheetPage {
    Main,
    More,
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
    val initialPage = remember { sheetState.page }
    val openedDirectlyOnSubPage = initialPage != PlaybackSheetPage.Main

    val titleRes = when (sheetState.page) {
        PlaybackSheetPage.Main -> R.string.playback_sheet_title
        PlaybackSheetPage.More -> R.string.action_more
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
                if (target == PlaybackSheetPage.Main && openedDirectlyOnSubPage) {
                    dismiss()
                } else {
                    sheetState.onPageChange(target)
                }
            }
            PlaybackSheetPage.Zoom,
            PlaybackSheetPage.MediaInfo,
            -> sheetState.onPageChange(PlaybackSheetPage.More)
            PlaybackSheetPage.Main -> dismiss()
            else -> {
                if (openedDirectlyOnSubPage && sheetState.page == initialPage) {
                    dismiss()
                } else {
                    sheetState.onPageChange(PlaybackSheetPage.Main)
                }
            }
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

    // Subtitle Styling has color swatches, sliders, and a live preview card:
    // render it in a roomy bottom sheet instead of squeezing into a 280dp popover.
    if (sheetState.page == PlaybackSheetPage.SubtitleSettings) {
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
                DropdownSubHeader(
                    title = stringResource(titleRes),
                    showBack = true,
                    onBack = navigateBack,
                    onDismiss = dismiss,
                )
                HorizontalDivider(
                    color = MpxTheme.colors.border.copy(alpha = 0.45f),
                    thickness = MpxHairline,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    PlaybackSheetSubtitleSettingsPage(
                        currentSettings = sheetState.currentSettings,
                        onSettingsChanged = sheetState.onSettingsChanged,
                    )
                }
            }
        }
        return
    }

    val maxPopoverHeight = (LocalConfiguration.current.screenHeightDp * 0.80f).dp.coerceAtMost(460.dp)
    val menuPosition = PlayerMenuPosition.fromId(sheetState.currentSettings.playerMenuPosition)
    val popoverAlignment = when (menuPosition) {
        PlayerMenuPosition.TOP_RIGHT -> Alignment.TopEnd
        PlayerMenuPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
        PlayerMenuPosition.BOTTOM_LEFT -> Alignment.BottomStart
    }
    val popoverOrigin = when (menuPosition) {
        PlayerMenuPosition.TOP_RIGHT -> TransformOrigin(1f, 0f)
        PlayerMenuPosition.BOTTOM_RIGHT -> TransformOrigin(1f, 1f)
        PlayerMenuPosition.BOTTOM_LEFT -> TransformOrigin(0f, 1f)
    }
    var popoverVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { popoverVisible = true }

    Dialog(
        onDismissRequest = {
            if (sheetState.page != PlaybackSheetPage.Main &&
                !(openedDirectlyOnSubPage && sheetState.page == initialPage)
            ) {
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
                .background(Color.Black.copy(alpha = 0.20f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismiss,
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 10.dp, end = 12.dp, start = 12.dp, bottom = 12.dp),
            contentAlignment = popoverAlignment,
        ) {
            AnimatedVisibility(
                visible = popoverVisible,
                enter = scaleIn(
                    initialScale = 0.92f,
                    transformOrigin = popoverOrigin,
                    animationSpec = tween(150),
                ) + fadeIn(tween(140)),
                exit = scaleOut(
                    targetScale = 0.94f,
                    transformOrigin = popoverOrigin,
                    animationSpec = tween(110),
                ) + fadeOut(tween(110)),
            ) {
                val popoverShape = RoundedCornerShape(20.dp)
                Column(
                    modifier = Modifier
                        .width(280.dp)
                        .heightIn(max = maxPopoverHeight)
                        .shadow(elevation = 16.dp, shape = popoverShape, clip = false)
                        .clip(popoverShape)
                        .background(MpxTheme.colors.surfaceElevated.copy(alpha = 0.97f))
                        .border(
                            width = MpxHairline,
                            color = MpxTheme.colors.border.copy(alpha = 0.65f),
                            shape = popoverShape,
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ),
                ) {
                    if (sheetState.page != PlaybackSheetPage.Main) {
                        val showBack = !(openedDirectlyOnSubPage && sheetState.page == initialPage)
                        DropdownSubHeader(
                            title = stringResource(titleRes),
                            showBack = showBack,
                            onBack = navigateBack,
                            onDismiss = dismiss,
                        )
                        HorizontalDivider(
                            color = MpxTheme.colors.border.copy(alpha = 0.45f),
                            thickness = MpxHairline,
                        )
                    }

                    val contentPadding = if (sheetState.page == PlaybackSheetPage.Main || sheetState.page == PlaybackSheetPage.More) {
                        6.dp
                    } else {
                        12.dp
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(contentPadding),
                    ) {
                        PlaybackSheetPageContent(
                            sheetState = sheetState,
                            dismiss = dismiss,
                            onSetSubtitleReturnPage = { subtitleReturnPage.value = it },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DropdownSubHeader(
    title: String,
    showBack: Boolean,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (showBack) 4.dp else 14.dp,
                end = 8.dp,
                top = 4.dp,
                bottom = 4.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(36.dp)
                    .mpxFocusHighlight(CircleShape),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MpxTheme.colors.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MpxTheme.colors.textPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .size(32.dp)
                .mpxFocusHighlight(CircleShape),
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.action_close),
                tint = MpxTheme.colors.textSecondary,
                modifier = Modifier.size(16.dp),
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
                !(initialState == PlaybackSheetPage.SubtitleBrowse && targetState == PlaybackSheetPage.SubtitleTracks) &&
                !(initialState == PlaybackSheetPage.Zoom && targetState == PlaybackSheetPage.More) &&
                !(initialState == PlaybackSheetPage.MediaInfo && targetState == PlaybackSheetPage.More)
            val dir = if (forward) 1 else -1
            (slideInHorizontally(animationSpec = tween(160)) { it / 6 * dir } + fadeIn(tween(150)))
                .togetherWith(
                    slideOutHorizontally(animationSpec = tween(130)) { -it / 6 * dir } + fadeOut(tween(120)),
                )
        },
        label = "playbackDropdownPageTransition",
    ) { currentPage ->
        Column(modifier = Modifier.fillMaxWidth()) {
            when (currentPage) {
                PlaybackSheetPage.Main -> PlaybackSheetMainPage(
                    state = sheetState.state,
                    currentSettings = sheetState.currentSettings,
                    onPageChange = sheetState.onPageChange,
                    playbackController = sheetState.playbackController,
                    isFavourite = sheetState.isFavourite,
                    onToggleFavourite = sheetState.onToggleFavourite,
                    onEnterPip = sheetState.onEnterPip,
                    onToggleBackgroundPlay = sheetState.onToggleBackgroundPlay,
                    onReplayTutorial = sheetState.onReplayTutorial,
                    onAddToPlaylist = sheetState.onAddToPlaylist,
                )
                PlaybackSheetPage.More -> PlaybackSheetMorePage(
                    state = sheetState.state,
                    currentSettings = sheetState.currentSettings,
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
