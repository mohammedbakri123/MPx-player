package com.mpx.player.ui.screens.player.components.playbacksheet

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.components.StepperRow
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import java.util.Locale
import kotlin.math.roundToInt

/** Uppercase labelSmall section title with subtle tracking. */
@Composable
internal fun PlaybackSheetSectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        color = MpxTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp),
    )
}

/**
 * Material 3 Expressive quick-action tile with spring corner morphing when active.
 */
@Composable
internal fun ExpressiveQuickTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val corner by animateDpAsState(
        targetValue = if (active) 20.dp else 14.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "quickTileCorner",
    )
    val shape = RoundedCornerShape(corner)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (active) MpxTheme.colors.primary.copy(alpha = 0.2f)
                else MpxTheme.colors.surfaceVariant.copy(alpha = 0.85f),
            )
            .border(
                width = MpxHairline,
                color = if (active) MpxTheme.colors.primary.copy(alpha = 0.55f) else MpxTheme.colors.border.copy(alpha = 0.55f),
                shape = shape,
            )
            .mpxFocusHighlight(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            color = if (active) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Side-by-side quick-select card for primary track pickers (Audio / Subtitles).
 */
@Composable
internal fun PlaybackQuickSelectCard(
    icon: ImageVector,
    label: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (active) MpxTheme.colors.primary.copy(alpha = 0.14f)
                else MpxTheme.colors.surfaceVariant.copy(alpha = 0.78f),
            )
            .border(
                width = MpxHairline,
                color = if (active) MpxTheme.colors.primary.copy(alpha = 0.45f) else MpxTheme.colors.border.copy(alpha = 0.55f),
                shape = shape,
            )
            .mpxFocusHighlight(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MpxTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MpxTheme.colors.textMuted,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (active) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Compact tonal pill button for secondary quick tools (Sync, Style, Zoom, Filters).
 */
@Composable
internal fun PlaybackActionPill(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                if (active) MpxTheme.colors.primary.copy(alpha = 0.16f)
                else MpxTheme.colors.surfaceVariant.copy(alpha = 0.72f),
            )
            .border(
                width = MpxHairline,
                color = if (active) MpxTheme.colors.primary.copy(alpha = 0.48f) else MpxTheme.colors.border.copy(alpha = 0.5f),
                shape = shape,
            )
            .mpxFocusHighlight(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Inline segmented pill button used for 1-tap Speed, Aspect Ratio, and Decoder selection.
 */
@Composable
internal fun PlaybackSegmentPill(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.38f)
            .clip(shape)
            .background(
                if (selected) MpxTheme.colors.primary
                else MpxTheme.colors.surfaceElevated.copy(alpha = 0.65f),
            )
            .mpxFocusHighlight(shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) MpxTheme.colors.onPrimary else MpxTheme.colors.textPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Material 3 Expressive rounded container for grouped sheet settings rows.
 */
@Composable
internal fun ExpressiveGroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MpxTheme.colors.surfaceVariant.copy(alpha = 0.72f))
            .border(MpxHairline, MpxTheme.colors.border.copy(alpha = 0.52f), shape),
        content = content,
    )
}

/**
 * One MX-style row: leading icon, title, current value on the right,
 * chevron for drill-in rows. Rows with [onClick] null are plain info rows.
 */
@Composable
internal fun PlaybackSheetRow(
    icon: ImageVector,
    title: String,
    value: String?,
    onClick: (() -> Unit)?,
    subtitle: String? = null,
    showChevron: Boolean = false,
    iconTint: Color = MpxTheme.colors.primary,
) {
    val rowModifier = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .mpxFocusHighlight(MpxShapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    } else {
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
    }
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MpxTheme.colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = MpxTheme.colors.textSecondary,
                    fontSize = 11.sp,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = value,
                color = MpxTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
        }
        if (showChevron) {
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MpxTheme.colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Radio row used by the selection sub-sheets (decoder/aspect/rotation/tracks). */
@Composable
internal fun PlaybackSheetRadioRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.42f)
            .mpxFocusHighlight(MpxShapes.small)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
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
                color = MpxTheme.colors.textPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = MpxTheme.colors.textSecondary,
                    fontSize = 12.sp,
                )
            }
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
