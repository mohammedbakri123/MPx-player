package com.mpx.player.ui.screens.player.components.playbacksheet

import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.material3.TextButton
import com.mpx.player.playback.PlaybackController
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.theme.MpxTheme

@Composable
internal fun PlaybackSheetZoomPage(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    playbackController: PlaybackController? = null,
) {
    var draftZoom by remember(currentSettings.videoZoom) {
        mutableFloatStateOf(currentSettings.videoZoom)
    }
    Column {
        Text(
            text = formatMultiplier(draftZoom),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MpxTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        Slider(
            value = draftZoom,
            onValueChange = { next ->
                draftZoom = next
                playbackController?.setVideoZoom(next)
            },
            onValueChangeFinished = {
                if (draftZoom != currentSettings.videoZoom) {
                    onSettingsChanged(currentSettings.copy(videoZoom = draftZoom))
                }
            },
            valueRange = 0.5f..2.0f,
            steps = 29,
            modifier = Modifier
                .fillMaxWidth()
                .mpxFocusHighlight(MpxShapes.large),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("0.5×", color = MpxTheme.colors.textSecondary, fontSize = 12.sp)
            if (kotlin.math.abs(draftZoom - 1.0f) > 0.01f) {
                TextButton(
                    onClick = {
                        draftZoom = 1.0f
                        playbackController?.setVideoZoom(1.0f)
                        onSettingsChanged(currentSettings.copy(videoZoom = 1.0f))
                    },
                    modifier = Modifier.mpxFocusHighlight(MpxShapes.medium),
                ) {
                    Text(stringResource(R.string.subtitle_timing_reset))
                }
            }
            Text("2×", color = MpxTheme.colors.textSecondary, fontSize = 12.sp)
        }
    }
}
