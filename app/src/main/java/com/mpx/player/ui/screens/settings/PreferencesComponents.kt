package com.mpx.player.ui.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsNavigationRow
import com.mpx.player.ui.theme.MpxSpaceL

/**
 * Compatibility delegates for non-Settings callers (Me, Network) that share
 * the Settings card and navigation row styling. Settings screens use
 * [SettingsGroupCard] and [SettingsNavigationRow] directly.
 */
@Composable
fun PreferenceCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SettingsGroupCard(modifier = modifier.padding(horizontal = MpxSpaceL)) {
        content()
    }
}

@Composable
fun PreferenceRow(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    SettingsNavigationRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        onClick = onClick,
        modifier = modifier,
        trailing = trailing,
    )
}
