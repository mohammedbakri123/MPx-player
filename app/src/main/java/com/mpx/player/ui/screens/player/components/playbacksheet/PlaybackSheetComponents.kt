package com.mpx.player.ui.screens.player.components.playbacksheet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.components.StepperRow
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Minimal 48dp dropdown menu row: leading icon, concise label, right-aligned
 * current value, and subtle chevron for drill-in rows.
 */
@Composable
internal fun DropdownMenuRow(
    icon: ImageVector,
    title: String,
    value: String? = null,
    active: Boolean = false,
    showChevron: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .mpxFocusHighlight(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            color = MpxTheme.colors.textPrimary,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = value,
                color = if (active) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 108.dp),
            )
        }
        if (showChevron) {
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MpxTheme.colors.textMuted,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Compact 1-row inline speed stepper for the top-level dropdown:
 * tap − / + for instant ±0.25× nudges, or tap the center speed pill to open
 * the full speed preset & slider sub-list.
 */
@Composable
internal fun DropdownSpeedRow(
    speed: Float,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onOpenPresets: () -> Unit,
) {
    val active = abs(speed - 1.0f) > 0.01f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .mpxFocusHighlight(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenPresets)
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Speed,
            contentDescription = null,
            tint = if (active) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.playback_sheet_speed_title),
            color = MpxTheme.colors.textPrimary,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MpxTheme.colors.surfaceVariant.copy(alpha = 0.85f))
                    .mpxFocusHighlight(CircleShape)
                    .clickable(onClick = onDecrease),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = null,
                    tint = MpxTheme.colors.textPrimary,
                    modifier = Modifier.size(15.dp),
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (active) MpxTheme.colors.primary.copy(alpha = 0.16f)
                        else MpxTheme.colors.surfaceVariant.copy(alpha = 0.55f),
                    )
                    .clickable(onClick = onOpenPresets)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formatMultiplier(speed),
                    color = if (active) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MpxTheme.colors.surfaceVariant.copy(alpha = 0.85f))
                    .mpxFocusHighlight(CircleShape)
                    .clickable(onClick = onIncrease),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    tint = MpxTheme.colors.textPrimary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

/** Radio row used by the selection sub-lists (decoder/aspect/tracks). */
@Composable
internal fun PlaybackSheetRadioRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    enabled: Boolean = true,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.42f)
            .clip(RoundedCornerShape(12.dp))
            .mpxFocusHighlight(MpxShapes.small)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
            colors = RadioButtonDefaults.colors(selectedColor = MpxTheme.colors.primary),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (selected) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = MpxTheme.colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingContent != null) {
            Spacer(Modifier.width(8.dp))
            trailingContent()
            Spacer(Modifier.width(4.dp))
        }
    }
}

/**
 * "1×" / "1.25×" / "0.75×" — rounds to 2 decimals (pinch produces
 * long floats) and trims the trailing ".0" off whole values, matching
 * the player HUD's formatMultiplier in PlayerScreen (#261).
 */
internal fun formatMultiplier(value: Float): String {
    val rounded = (value * 100).roundToInt() / 100f
    return rounded.toString().removeSuffix(".0") + "×"
}

/** "+0.50s" / "-0.20s" / "0.00s", same format the old subtitle dialog used. */
internal fun formatDelaySeconds(delayMs: Int): String =
    if (delayMs == 0) "0.00s" else String.format(Locale.US, "%+.2fs", delayMs / 1000.0)

/** Audio delay stepper, shared by the Audio Tracks page and the Audio Delay page. */
@Composable
internal fun AudioDelayStepper(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
) {
    val delayMs = currentSettings.audioDelayMs
    StepperRow(
        label = stringResource(R.string.playback_sheet_audio_delay),
        valueText = formatDelaySeconds(delayMs),
        minusContentDescription = stringResource(R.string.audio_delay_decrease),
        plusContentDescription = stringResource(R.string.audio_delay_increase),
        onMinus = {
            onSettingsChanged(
                currentSettings.copy(audioDelayMs = (delayMs - 100).coerceIn(-10000, 10000)),
            )
        },
        onPlus = {
            onSettingsChanged(
                currentSettings.copy(audioDelayMs = (delayMs + 100).coerceIn(-10000, 10000)),
            )
        },
        onReset = if (delayMs != 0) {
            { onSettingsChanged(currentSettings.copy(audioDelayMs = 0)) }
        } else {
            null
        },
    )
}

/** Uppercase labelSmall section title used by Media Info sub-page. */
@Composable
internal fun PlaybackSheetSectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        color = MpxTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp),
    )
}
