package com.mpx.player.ui.screens.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.mpx.player.domain.settings.CardStyle
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

/** Grouped tonal container for related rows inside Settings drill-down screens. */
@Composable
fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val appearance = MpxTheme.appearance
    val containerColor = when (appearance.cardStyle) {
        CardStyle.FILLED -> MpxTheme.colors.surfaceVariant
        CardStyle.OUTLINED -> MpxTheme.colors.surfaceRaised
        CardStyle.MINIMAL -> Color.Transparent
    }
    val borderStroke = when (appearance.cardStyle) {
        CardStyle.FILLED -> null
        CardStyle.OUTLINED -> BorderStroke(MpxHairline, MpxTheme.colors.borderSubtle)
        CardStyle.MINIMAL -> null
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(appearance.cardCornerRadius),
        color = containerColor,
        border = borderStroke,
    ) {
        Column(content = content)
    }
}

/** Subtle inset hairline divider between rows inside a [SettingsGroupCard]. */
@Composable
fun SettingsGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MpxTheme.colors.borderSubtle,
        thickness = MpxHairline,
    )
}

/** Calm subheader above a [SettingsGroupCard] on drill-down screens. */
@Composable
fun SettingsSubheader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MpxTheme.colors.textMuted,
        modifier = modifier.padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 8.dp),
    )
}

/**
 * Compact horizontal pill selector for short discrete sets (e.g., playback
 * speeds or seek intervals), replacing tall stacks of radio buttons.
 */
@Composable
fun <T> SettingsChoicePillRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val shape = RoundedCornerShape(MpxTheme.appearance.pillCornerRadius)
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(shape)
                    .mpxFocusHighlight(shape)
                    .clickable(enabled = enabled) { onSelect(value) },
                shape = shape,
                color = if (isSelected) MpxTheme.colors.primary else MpxTheme.colors.surfaceVariant,
                border = if (isSelected) null else BorderStroke(MpxHairline, MpxTheme.colors.borderSubtle),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = when {
                            isSelected -> MpxTheme.colors.onPrimary
                            enabled -> MpxTheme.colors.textPrimary
                            else -> MpxTheme.colors.textMuted
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
fun ToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    subtitle: String? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .mpxFocusHighlight(MpxShapes.small)
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                label,
                color = if (enabled) MpxTheme.colors.textPrimary else MpxTheme.colors.textMuted,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = MpxTheme.colors.textMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MpxTheme.colors.onPrimary,
                checkedTrackColor = MpxTheme.colors.primary,
                uncheckedThumbColor = MpxTheme.colors.textMuted,
                uncheckedTrackColor = MpxTheme.colors.surfaceVariant,
                uncheckedBorderColor = MpxTheme.colors.border,
            ),
        )
    }
}

@Composable
fun ChoiceRow(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .mpxFocusHighlight(MpxShapes.small)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
            colors = RadioButtonDefaults.colors(
                selectedColor = MpxTheme.colors.primary,
                unselectedColor = MpxTheme.colors.textMuted,
            ),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            color = if (enabled) MpxTheme.colors.textPrimary else MpxTheme.colors.textMuted,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            ),
        )
    }
}

@Composable
fun ChoiceRowWithSubtitle(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .mpxFocusHighlight(MpxShapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = MpxTheme.colors.primary,
                unselectedColor = MpxTheme.colors.textMuted,
            ),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = MpxTheme.colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                color = MpxTheme.colors.textMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
