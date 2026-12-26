package com.mpx.player.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.DEFAULT_DROPDOWN_MAIN_ITEMS
import com.mpx.player.domain.settings.PLAYER_BOTTOM_SLOT_IDS
import com.mpx.player.domain.settings.PLAYER_DROPDOWN_ITEM_IDS
import com.mpx.player.domain.settings.PlayerControlsBackdrop
import com.mpx.player.domain.settings.PlayerLayoutPreset
import com.mpx.player.domain.settings.PlayerMenuPosition
import com.mpx.player.domain.settings.PlayerSeekBarPosition
import com.mpx.player.domain.settings.TransportClusterAlignment
import com.mpx.player.domain.settings.TransportClusterStyle
import com.mpx.player.domain.settings.applyPlayerLayoutPreset
import com.mpx.player.domain.settings.parseBottomSlots
import com.mpx.player.domain.settings.parseDropdownMainItems
import com.mpx.player.ui.components.MpxSecondaryButton
import com.mpx.player.ui.screens.settings.components.SettingsChoicePillRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.MpxTheme

private val BOTTOM_SLOT_LABELS = mapOf(
    "lock" to "Lock",
    "rotation" to "Rotate",
    "subtitles" to "Subtitles",
    "audio" to "Audio",
    "aspect" to "Aspect",
    "speed" to "Speed",
    "pip" to "PiP",
    "screenshot" to "Screenshot",
)

private val DROPDOWN_ITEM_LABELS = mapOf(
    "audio" to "Audio",
    "subtitles" to "Subtitles",
    "speed" to "Speed",
    "aspect" to "Aspect Ratio",
    "decoder" to "Decoder",
    "sleep" to "Sleep Timer",
    "music_settings" to "Music Settings",
    "filters" to "Video Filters",
    "zoom" to "Zoom",
    "pip" to "PiP",
    "background" to "Background Play",
    "repeat" to "Repeat",
    "shuffle" to "Shuffle",
    "ab_loop" to "A-B Loop",
    "screenshot" to "Screenshot",
    "favourite" to "Favourite",
    "playlist" to "Add to Playlist",
    "lan_cast" to "LAN Cast",
    "media_info" to "Media Info",
    "tutorial" to "Tutorial",
)

private fun toggleBoundedSlot(current: List<String>, id: String, maxSlots: Int = 2): List<String> = when {
    id in current -> current - id
    current.size < maxSlots -> current + id
    else -> current.drop(1) + id
}

@Composable
internal fun PlayerLayoutStudioTab(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MpxSpaceL),
    ) {
        PlayerLayoutPreviewCard(settings = settings)

        SettingsSubheader(text = "Layout Presets")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerLayoutPreset.entries.chunked(2).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowPresets.forEach { preset ->
                        val shape = RoundedCornerShape(16.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(MpxTheme.colors.surfaceVariant.copy(alpha = 0.72f))
                                .border(MpxHairline, MpxTheme.colors.border.copy(alpha = 0.55f), shape)
                                .clickable { onUpdate(settings.applyPlayerLayoutPreset(preset)) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MpxTheme.colors.textPrimary,
                                maxLines = 1,
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MpxTheme.colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        SettingsSubheader(text = "Transport Cluster (Prev · Play · Next)")
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = TransportClusterStyle.entries.map { it.id to it.label },
                selected = TransportClusterStyle.fromId(settings.transportClusterStyle).id,
                onSelect = { onUpdate(settings.copy(transportClusterStyle = it)) },
            )
            SettingsGroupDivider()
            SettingsChoicePillRow(
                options = TransportClusterAlignment.entries.map { it.id to it.label },
                selected = TransportClusterAlignment.fromId(settings.transportClusterAlignment).id,
                onSelect = { onUpdate(settings.copy(transportClusterAlignment = it)) },
            )
        }

        SettingsSubheader(text = "Menu Button (⋮) Position")
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = PlayerMenuPosition.entries.map { it.id to it.label },
                selected = PlayerMenuPosition.fromId(settings.playerMenuPosition).id,
                onSelect = { onUpdate(settings.copy(playerMenuPosition = it)) },
            )
            Text(
                text = "The floating dropdown menu automatically anchors to whichever corner holds ⋮.",
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            )
        }

        val currentLeft = parseBottomSlots(settings.playerBottomLeftSlots)
        SettingsSubheader(text = "Bottom Left Slots (up to 2)")
        SettingsGroupCard {
            StudioChipFlowRow(
                ids = PLAYER_BOTTOM_SLOT_IDS,
                isSelected = { it in currentLeft },
                labelFor = { BOTTOM_SLOT_LABELS[it] ?: it },
                verticalPaddingDp = 8,
                onClick = { id ->
                    val updated = toggleBoundedSlot(currentLeft, id)
                    onUpdate(settings.copy(playerBottomLeftSlots = updated.joinToString(",")))
                },
            )
        }

        val currentRight = parseBottomSlots(settings.playerBottomRightSlots)
        SettingsSubheader(text = "Bottom Right Slots (up to 2)")
        SettingsGroupCard {
            StudioChipFlowRow(
                ids = PLAYER_BOTTOM_SLOT_IDS,
                isSelected = { it in currentRight },
                labelFor = { BOTTOM_SLOT_LABELS[it] ?: it },
                verticalPaddingDp = 8,
                onClick = { id ->
                    val updated = toggleBoundedSlot(currentRight, id)
                    onUpdate(settings.copy(playerBottomRightSlots = updated.joinToString(",")))
                },
            )
        }

        SettingsSubheader(text = "Chrome & Ergonomics")
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = PlayerSeekBarPosition.entries.map { it.id to it.label },
                selected = PlayerSeekBarPosition.fromId(settings.playerSeekBarPosition).id,
                onSelect = { onUpdate(settings.copy(playerSeekBarPosition = it)) },
            )
            SettingsGroupDivider()
            SettingsChoicePillRow(
                options = PlayerControlsBackdrop.entries.map { it.id to it.label },
                selected = PlayerControlsBackdrop.fromId(settings.playerControlsBackdrop).id,
                onSelect = { onUpdate(settings.copy(playerControlsBackdrop = it)) },
            )
            SettingsGroupDivider()
            SettingsChoicePillRow(
                options = listOf(
                    "2" to "2s hide",
                    "3" to "3s hide",
                    "5" to "5s hide",
                    "0" to "Manual",
                ),
                selected = settings.controlsAutoHideSeconds.toString(),
                onSelect = { raw ->
                    onUpdate(settings.copy(controlsAutoHideSeconds = raw.toIntOrNull() ?: 3))
                },
            )
            SettingsGroupDivider()
            ToggleRow(
                label = "Show quick action strip",
                checked = settings.showPlayerStripMenu,
                onChange = { onUpdate(settings.copy(showPlayerStripMenu = it)) },
            )
        }
    }
}

@Composable
internal fun PlayerDropdownEditorTab(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
) {
    val mainIds = parseDropdownMainItems(settings.playerDropdownMainItems)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MpxSpaceL),
    ) {
        Text(
            text = "Choose which controls appear directly in the main dropdown list. Unselected items stay neatly tucked inside More ▸.",
            style = MaterialTheme.typography.bodySmall,
            color = MpxTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(12.dp))
        SettingsGroupCard {
            StudioChipFlowRow(
                ids = PLAYER_DROPDOWN_ITEM_IDS,
                isSelected = { it in mainIds },
                labelFor = { DROPDOWN_ITEM_LABELS[it] ?: it },
                verticalPaddingDp = 10,
                onClick = { id ->
                    val updated = if (id in mainIds) {
                        if (mainIds.size > 1) mainIds - id else mainIds
                    } else {
                        mainIds + id
                    }
                    onUpdate(settings.copy(playerDropdownMainItems = updated.joinToString(",")))
                },
            )
        }
        Spacer(Modifier.height(16.dp))
        MpxSecondaryButton(
            text = "Reset dropdown defaults",
            onClick = { onUpdate(settings.copy(playerDropdownMainItems = DEFAULT_DROPDOWN_MAIN_ITEMS)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioChipFlowRow(
    ids: List<String>,
    isSelected: (String) -> Boolean,
    labelFor: (String) -> String,
    verticalPaddingDp: Int,
    onClick: (String) -> Unit,
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = verticalPaddingDp.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ids.forEach { id ->
            FilterChip(
                selected = isSelected(id),
                onClick = { onClick(id) },
                label = { Text(labelFor(id), style = MaterialTheme.typography.labelMedium) },
                shape = RoundedCornerShape(MpxTheme.appearance.pillCornerRadius),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MpxTheme.colors.primary,
                    selectedLabelColor = MpxTheme.colors.onPrimary,
                    containerColor = MpxTheme.colors.surfaceVariant,
                    labelColor = MpxTheme.colors.textSecondary,
                ),
            )
        }
    }
}
