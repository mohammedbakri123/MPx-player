package com.mpx.player.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

@Composable
internal fun PipCapabilityBanner(isSupported: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MpxShapes.medium)
            .background(MpxTheme.colors.primary.copy(alpha = 0.12f))
            .border(MpxHairline, MpxTheme.colors.primary.copy(alpha = 0.35f), MpxShapes.medium)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (isSupported) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = MpxTheme.colors.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(
                        if (isSupported) R.string.pip_banner_supported else R.string.pip_banner_unsupported,
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MpxTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (isSupported) {
                        stringResource(
                            R.string.pip_banner_supported_details,
                            Build.VERSION.RELEASE,
                            Build.VERSION.SDK_INT,
                        )
                    } else {
                        stringResource(R.string.pip_banner_unsupported_reason)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MpxTheme.colors.textSecondary,
                )
            }
        }
    }
}

@Composable
internal fun OverlayRadioSection(
    title: String,
    description: String,
    options: List<Triple<String, String, String>>,
    selectedKey: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    OverlaySectionHeader(title)
    Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MpxTheme.colors.textSecondary,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    options.forEach { (key, optionTitle, subtitle) ->
        OverlayRadioRow(
            title = optionTitle,
            subtitle = subtitle,
            selected = selectedKey == key,
            enabled = enabled,
            onClick = { onSelect(key) },
        )
    }
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 12.dp),
        color = MpxTheme.colors.border,
        thickness = MpxHairline,
    )
}

@Composable
internal fun PipPlatformLimitsCard() {
    val limits = listOf(
        R.string.pip_limit_window_manager_title to R.string.pip_limit_window_manager_desc,
        R.string.pip_limit_sandboxing_title to R.string.pip_limit_sandboxing_desc,
        R.string.pip_limit_actions_title to R.string.pip_limit_actions_desc,
        R.string.pip_limit_hardware_title to R.string.pip_limit_hardware_desc,
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MpxShapes.medium)
            .background(MpxTheme.colors.surfaceElevated.copy(alpha = 0.6f))
            .border(1.dp, MpxTheme.colors.border.copy(alpha = 0.4f), MpxShapes.medium)
            .padding(16.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MpxTheme.colors.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.pip_limits_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MpxTheme.colors.textPrimary,
                )
            }
            limits.forEachIndexed { index, (titleRes, descRes) ->
                Spacer(Modifier.height(if (index == 0) 10.dp else 8.dp))
                PlatformLimitItem(
                    number = (index + 1).toString(),
                    title = stringResource(titleRes),
                    description = stringResource(descRes),
                )
            }
        }
    }
}

@Composable
internal fun OverlaySectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
        ),
        color = MpxTheme.colors.primary,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
internal fun OverlayToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .mpxFocusHighlight(MpxShapes.small)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MpxTheme.colors.textPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textSecondary,
                lineHeight = 16.sp,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MpxTheme.colors.primary,
                checkedTrackColor = MpxTheme.colors.primary.copy(alpha = 0.4f),
            ),
        )
    }
}

@Composable
private fun OverlayRadioRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .mpxFocusHighlight(MpxShapes.small)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp),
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
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MpxTheme.colors.textPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textSecondary,
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun PlatformLimitItem(
    number: String,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "$number.",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = MpxTheme.colors.primary,
            modifier = Modifier.width(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MpxTheme.colors.textPrimary,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textSecondary,
                lineHeight = 16.sp,
            )
        }
    }
}
