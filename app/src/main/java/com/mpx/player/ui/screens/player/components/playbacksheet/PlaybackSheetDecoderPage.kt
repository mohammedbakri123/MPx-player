package com.mpx.player.ui.screens.player.components.playbacksheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.DecoderMode
import com.mpx.player.playback.PlaybackController
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme

@Composable
internal fun PlaybackSheetDecoderPage(
    state: PlaybackState,
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    playbackController: PlaybackController,
    onDismiss: () -> Unit,
) {
    Column {
        DecoderMode.values().forEach { mode ->
            val supported = mode !in state.unsupportedDecoderModes
            PlaybackSheetRadioRow(
                title = stringResource(mode.titleRes),
                subtitle = if (supported) {
                    stringResource(mode.descriptionRes)
                } else {
                    stringResource(R.string.player_decoder_not_supported)
                },
                selected = state.decoderMode == mode && supported,
                enabled = supported,
                onClick = {
                    playbackController.setDecoderMode(mode)
                    onSettingsChanged(currentSettings.copy(decoderMode = mode.label))
                    onDismiss()
                },
            )
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MpxTheme.colors.borderSubtle, thickness = MpxHairline)
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                R.string.player_active_codec,
                state.activeDecoderName ?: stringResource(R.string.player_codec_initializing),
            ),
            color = MpxTheme.colors.primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
