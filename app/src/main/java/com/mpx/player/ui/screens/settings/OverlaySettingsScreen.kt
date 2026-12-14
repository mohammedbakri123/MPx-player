package com.mpx.player.ui.screens.settings

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.ui.components.MpxSecondaryButton
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.util.PipUtils
import org.koin.compose.viewmodel.koinViewModel

/**
 * Settings screen for Picture-in-Picture (PiP) and floating pop-up play.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverlaySettingsScreen(
    onNavigateBack: () -> Unit,
    playbackCoordinator: PlaybackCoordinator,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Issue #198: LocalView.current.context is the real Activity (LocalContext is detached).
    val activity = LocalView.current.context as? Activity
    val viewModel: SettingsViewModel = koinViewModel()
    val settings by viewModel.settings.collectAsState()
    val isSupported = remember(context) { PipUtils.isPipSupported(context) }

    fun update(next: AppSettings) {
        viewModel.updateSettings(next)
        activity?.let { PipUtils.updatePipParams(it, next) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MpxTheme.colors.black,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.overlay_settings_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                        ),
                        color = MpxTheme.colors.textPrimary,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MpxTheme.colors.textPrimary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MpxTheme.colors.black),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        ) {
            item {
                PipCapabilityBanner(isSupported = isSupported)
                Spacer(Modifier.height(14.dp))
            }

            item {
                MpxSecondaryButton(
                    text = stringResource(R.string.pip_test_button),
                    icon = Icons.Filled.PictureInPictureAlt,
                    onClick = {
                        val isPlaying = playbackCoordinator.playbackState.value.isPlaying
                        val currentItem = playbackCoordinator.playbackState.value.currentItem
                        val entered = PipUtils.enterPip(
                            activity,
                            settings,
                            isPlaying,
                            playbackCoordinator.videoWidth,
                            playbackCoordinator.videoHeight,
                            currentItem?.isVideo == true,
                        )
                        if (!entered) {
                            val msg = if (!isSupported) {
                                context.getString(R.string.pip_not_supported)
                            } else {
                                context.getString(R.string.pip_test_fail_playing)
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(20.dp))
            }

            item {
                OverlaySectionHeader(stringResource(R.string.overlay_section_trigger))
                OverlayToggleRow(
                    title = stringResource(R.string.pip_auto_title),
                    subtitle = stringResource(R.string.pip_auto_desc),
                    checked = settings.popupPlayEnabled,
                    enabled = isSupported,
                    onCheckedChange = { update(settings.copy(popupPlayEnabled = it)) },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MpxTheme.colors.border,
                    thickness = MpxHairline,
                )
            }

            item {
                OverlayRadioSection(
                    title = stringResource(R.string.pip_window_controls_header),
                    description = stringResource(R.string.pip_window_controls_desc),
                    options = listOf(
                        Triple(
                            "PrevNext",
                            stringResource(R.string.pip_controls_prev_next),
                            stringResource(R.string.pip_controls_prev_next_desc),
                        ),
                        Triple(
                            "Seek10",
                            stringResource(R.string.pip_controls_seek10),
                            stringResource(R.string.pip_controls_seek10_desc),
                        ),
                        Triple(
                            "PlayPauseOnly",
                            stringResource(R.string.pip_controls_play_pause_only),
                            stringResource(R.string.pip_controls_play_pause_only_desc),
                        ),
                    ),
                    selectedKey = settings.popupPlayControls,
                    enabled = isSupported && settings.popupPlayEnabled,
                    onSelect = { update(settings.copy(popupPlayControls = it)) },
                )
            }

            item {
                OverlayRadioSection(
                    title = stringResource(R.string.pip_size_header),
                    description = stringResource(R.string.pip_size_desc),
                    options = listOf(
                        Triple(
                            "Medium",
                            stringResource(R.string.pip_size_medium),
                            stringResource(R.string.pip_size_medium_desc),
                        ),
                        Triple(
                            "Small",
                            stringResource(R.string.pip_size_small),
                            stringResource(R.string.pip_size_small_desc),
                        ),
                        Triple(
                            "Large",
                            stringResource(R.string.pip_size_large),
                            stringResource(R.string.pip_size_large_desc),
                        ),
                        Triple(
                            "Auto",
                            stringResource(R.string.pip_size_auto),
                            stringResource(R.string.pip_size_auto_desc),
                        ),
                    ),
                    selectedKey = settings.popupPlaySize,
                    enabled = isSupported && settings.popupPlayEnabled,
                    onSelect = { update(settings.copy(popupPlaySize = it)) },
                )
            }

            item {
                OverlayRadioSection(
                    title = stringResource(R.string.pip_position_header),
                    description = stringResource(R.string.pip_position_desc),
                    options = listOf(
                        Triple(
                            "BottomRight",
                            stringResource(R.string.pip_position_bottom_right),
                            stringResource(R.string.pip_position_bottom_right_desc),
                        ),
                        Triple(
                            "BottomLeft",
                            stringResource(R.string.pip_position_bottom_left),
                            stringResource(R.string.pip_position_bottom_left_desc),
                        ),
                        Triple(
                            "TopRight",
                            stringResource(R.string.pip_position_top_right),
                            stringResource(R.string.pip_position_top_right_desc),
                        ),
                        Triple(
                            "TopLeft",
                            stringResource(R.string.pip_position_top_left),
                            stringResource(R.string.pip_position_top_left_desc),
                        ),
                        Triple(
                            "Center",
                            stringResource(R.string.pip_position_center),
                            stringResource(R.string.pip_position_center_desc),
                        ),
                        Triple(
                            "RememberLast",
                            stringResource(R.string.pip_position_remember_last),
                            stringResource(R.string.pip_position_remember_last_desc),
                        ),
                    ),
                    selectedKey = settings.popupPlayPosition,
                    enabled = isSupported && settings.popupPlayEnabled,
                    onSelect = { key ->
                        val next = viewModel.updatePopupPlayPosition(key)
                        activity?.let { PipUtils.updatePipParams(it, next) }
                    },
                )
            }

            item {
                PipPlatformLimitsCard()
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}
