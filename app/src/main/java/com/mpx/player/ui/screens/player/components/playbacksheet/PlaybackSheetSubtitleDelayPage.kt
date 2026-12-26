package com.mpx.player.ui.screens.player.components.playbacksheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.screens.settings.categories.SubtitleDelayStepperRow
import com.mpx.player.ui.theme.MpxTheme

@Composable
internal fun PlaybackSheetSubtitleDelayPage(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
) {
    Column {
        SubtitleDelayStepperRow(
            settings = currentSettings,
            onUpdate = onSettingsChanged,
        )
        // Same unconditional note the old dialog carried: sync/speed are
        // mpv-only, so the disclosure stays even when mpv is active.
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.subtitle_timing_mpv_note),
            style = MaterialTheme.typography.bodySmall,
            color = MpxTheme.colors.textSecondary,
        )
    }
}
