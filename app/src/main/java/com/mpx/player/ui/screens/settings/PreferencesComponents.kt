package com.mpx.player.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.mpx.player.domain.model.SettingCategory
import com.mpx.player.domain.settings.CardStyle
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.MpxSpaceM
import com.mpx.player.ui.theme.MpxSpaceXxs
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

/**
 * Shared Preferences-page atoms (#158). Calm muted section headers with
 * asymmetric Gestalt spacing, 24dp tonal cards with subtle hairline borders,
 * and icon-badged drill-down rows aligned cleanly across Dark, Light, and Mono.
 */

/** Calm section header with asymmetric top/bottom rhythm for clear grouping. */
@Composable
fun PreferenceSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MpxTheme.colors.textMuted,
    )
}

/** Tonal preference card: 24dp corners, raised surface, crisp hairline border. */
@Composable
fun PreferenceCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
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
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MpxSpaceL),
        shape = RoundedCornerShape(appearance.preferenceCardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) { content() }
}

/**
 * One drill-down row inside a [PreferenceCard]: 36dp tonal icon badge,
 * medium-weight title + muted single-line subtitle, and subtle trailing chevron.
 */
@Composable
fun PreferenceRow(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MpxTheme.appearance.rowMinHeight)
            .mpxFocusHighlight(MpxShapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = MpxSpaceL, vertical = MpxTheme.appearance.rowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MpxTheme.colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MpxTheme.colors.primary,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(MpxSpaceXxs))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MpxTheme.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.size(MpxSpaceM))
            trailing()
        } else {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MpxTheme.colors.textMuted.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Divider between rows inside a [PreferenceCard]: aligned with row text (16 + 36 + 14 = 66dp). */
@Composable
fun PreferenceDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
        color = MpxTheme.colors.borderSubtle,
        thickness = MpxHairline,
    )
}

/** A card holding several drill-down [SettingCategory] rows with dividers. */
@Composable
fun PreferenceCategoryCard(
    categories: List<SettingCategory>,
    onSelect: (String) -> Unit,
) {
    PreferenceCard {
        categories.forEachIndexed { index, category ->
            PreferenceRow(
                title = category.title,
                subtitle = category.subtitle,
                icon = category.icon,
                onClick = { onSelect(category.id) },
            )
            if (index < categories.lastIndex) PreferenceDivider()
        }
    }
}
