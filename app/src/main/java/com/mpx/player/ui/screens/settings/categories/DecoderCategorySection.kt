package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.screens.settings.components.ChoiceRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.theme.MpxTheme

@Composable
fun DecoderCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val modes = listOf(
        "HW" to stringResource(R.string.decoder_hw),
        "HW+" to stringResource(R.string.decoder_hw_plus),
        "SW" to stringResource(R.string.decoder_sw),
    )

    Column(modifier = modifier) {
        SettingsSubheader(
            text = stringResource(R.string.decoder_mode_title),
            modifier = Modifier.padding(top = 0.dp),
        )
        SettingsGroupCard {
            modes.forEachIndexed { index, (mode, label) ->
                ChoiceRow(label, settings.decoderMode == mode) {
                    onUpdate(settings.copy(decoderMode = mode))
                }
                if (index < modes.lastIndex) SettingsGroupDivider()
            }
        }
        Text(
            stringResource(R.string.decoder_explanation),
            style = MaterialTheme.typography.bodySmall,
            color = MpxTheme.colors.textMuted,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
        )
    }
}
