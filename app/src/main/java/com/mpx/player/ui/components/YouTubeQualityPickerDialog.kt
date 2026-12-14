package com.mpx.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.network.ExtractedYouTubeMedia
import com.mpx.player.network.YouTubeQualityOption
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme

/**
 * Shared quality-selection dialog for extracted YouTube streams, used by both
 * [com.mpx.player.ui.screens.local.LocalScreen] and
 * [com.mpx.player.ui.screens.network.NetworkScreen].
 */
@Composable
fun YouTubeQualityPickerDialog(
    media: ExtractedYouTubeMedia,
    onSelectOption: (YouTubeQualityOption) -> Unit,
    onDismiss: () -> Unit,
    styledForNetwork: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (styledForNetwork) MpxTheme.colors.black else AlertDialogDefaults.containerColor,
        tonalElevation = if (styledForNetwork) 0.dp else AlertDialogDefaults.TonalElevation,
        modifier = if (styledForNetwork) {
            Modifier.border(MpxHairline, MpxTheme.colors.border, AlertDialogDefaults.shape)
        } else {
            Modifier
        },
        title = {
            Column {
                Text(
                    text = stringResource(R.string.network_youtube_quality_title),
                    style = if (styledForNetwork) {
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    },
                    color = if (styledForNetwork) MpxTheme.colors.textPrimary else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = media.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (styledForNetwork) MpxTheme.colors.textMuted else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                media.options.forEach { option ->
                    val rowBg = if (styledForNetwork) {
                        MpxTheme.colors.surfaceRaised
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    }
                    val rowModifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(rowBg)
                        .let { base ->
                            if (styledForNetwork) {
                                base.border(MpxHairline, MpxTheme.colors.borderSubtle, RoundedCornerShape(12.dp))
                            } else {
                                base
                            }
                        }
                        .clickable { onSelectOption(option) }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                    Row(
                        modifier = rowModifier,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = MpxTheme.colors.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (styledForNetwork) MpxTheme.colors.textPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
