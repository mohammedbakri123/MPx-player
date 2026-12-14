package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.parseSeekBarStyle
import com.mpx.player.domain.settings.parseSeekBarThickness
import com.mpx.player.domain.settings.parseSeekBarThumbStyle
import com.mpx.player.ui.screens.player.components.WavySeekBar
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme

@Composable
internal fun AppearanceLivePreviewCard(
    settings: AppSettings,
    progress: Float,
    isScrubbing: Boolean,
    onProgressChange: (Float) -> Unit,
    onProgressFinished: () -> Unit,
) {
    val appearance = MpxTheme.appearance
    val pillShape = RoundedCornerShape(appearance.pillCornerRadius)
    val thumbShape = RoundedCornerShape(appearance.pillCornerRadius)

    SettingsGroupCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = appearance.rowVerticalPadding + 2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.appearance_preview_header),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MpxTheme.colors.textMuted,
                )
                Surface(
                    shape = pillShape,
                    color = MpxTheme.colors.primary,
                ) {
                    Text(
                        text = stringResource(R.string.appearance_preview_badge),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MpxTheme.colors.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 42.dp)
                        .clip(thumbShape)
                        .background(MpxTheme.colors.surfaceVariant)
                        .border(MpxHairline, MpxTheme.colors.borderSubtle, thumbShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MpxTheme.colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = MpxTheme.colors.onPrimary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.appearance_preview_sample_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MpxTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.appearance_preview_sample_meta),
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            WavySeekBar(
                value = progress,
                onValueChange = onProgressChange,
                onValueChangeFinished = onProgressFinished,
                isPlaying = true,
                isScrubbing = isScrubbing,
                activeColor = MpxTheme.colors.primary,
                inactiveColor = MpxTheme.colors.textPrimary.copy(alpha = 0.22f),
                bufferedFraction = 0.74f,
                chapterFractions = listOf(0.28f, 0.68f),
                barStyle = parseSeekBarStyle(settings.seekBarStyle),
                thumbStyle = parseSeekBarThumbStyle(settings.seekBarThumbStyle),
                thickness = parseSeekBarThickness(settings.seekBarThickness),
            )
        }
    }
}
