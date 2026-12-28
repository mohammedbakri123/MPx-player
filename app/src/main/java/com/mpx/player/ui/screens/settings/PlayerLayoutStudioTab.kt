package com.mpx.player.ui.screens.settings

import androidx.annotation.StringRes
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mpx.player.R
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

private val BOTTOM_SLOT_LABEL_RES = mapOf(
    "lock" to R.string.pref_layout_slot_lock,
    "rotation" to R.string.pref_layout_slot_rotate,
    "subtitles" to R.string.pref_layout_slot_subtitles,
    "audio" to R.string.pref_layout_slot_audio,
    "aspect" to R.string.pref_layout_slot_aspect,
    "speed" to R.string.pref_layout_slot_speed,
    "pip" to R.string.pref_layout_slot_pip,
    "screenshot" to R.string.pref_layout_slot_screenshot,
)

private val DROPDOWN_ITEM_LABEL_RES = mapOf(
    "audio" to R.string.pref_layout_slot_audio,
    "subtitles" to R.string.pref_layout_slot_subtitles,
    "speed" to R.string.pref_layout_slot_speed,
    "aspect" to R.string.pref_layout_dropdown_aspect,
    "decoder" to R.string.pref_layout_dropdown_decoder,
    "sleep" to R.string.pref_layout_dropdown_sleep,
    "music_settings" to R.string.pref_layout_dropdown_music_settings,
    "filters" to R.string.pref_layout_dropdown_filters,
    "zoom" to R.string.pref_layout_dropdown_zoom,
    "pip" to R.string.pref_layout_slot_pip,
    "background" to R.string.pref_layout_dropdown_background,
    "repeat" to R.string.pref_layout_dropdown_repeat,
    "shuffle" to R.string.pref_layout_dropdown_shuffle,
    "ab_loop" to R.string.pref_layout_dropdown_ab_loop,
    "screenshot" to R.string.pref_layout_slot_screenshot,
    "favourite" to R.string.pref_layout_dropdown_favourite,
    "playlist" to R.string.pref_layout_dropdown_playlist,
    "lan_cast" to R.string.pref_layout_dropdown_lan_cast,
    "media_info" to R.string.pref_layout_dropdown_media_info,
    "tutorial" to R.string.pref_layout_dropdown_tutorial,
)

@StringRes
private fun presetLabelRes(preset: PlayerLayoutPreset): Int = when (preset) {
    PlayerLayoutPreset.MINIMAL -> R.string.pref_layout_preset_minimal
    PlayerLayoutPreset.THUMB_FIRST -> R.string.pref_layout_preset_thumb_first
    PlayerLayoutPreset.POWER -> R.string.pref_layout_preset_power
    PlayerLayoutPreset.CINEMA -> R.string.pref_layout_preset_cinema
}

@StringRes
private fun presetSubtitleRes(preset: PlayerLayoutPreset): Int = when (preset) {
    PlayerLayoutPreset.MINIMAL -> R.string.pref_layout_preset_minimal_sub
    PlayerLayoutPreset.THUMB_FIRST -> R.string.pref_layout_preset_thumb_first_sub
    PlayerLayoutPreset.POWER -> R.string.pref_layout_preset_power_sub
    PlayerLayoutPreset.CINEMA -> R.string.pref_layout_preset_cinema_sub
}

@StringRes
private fun clusterStyleLabelRes(style: TransportClusterStyle): Int = when (style) {
    TransportClusterStyle.FLOATING_PILL -> R.string.pref_layout_cluster_floating_pill
    TransportClusterStyle.CLASSIC -> R.string.pref_layout_cluster_classic
}

@StringRes
private fun clusterAlignmentLabelRes(alignment: TransportClusterAlignment): Int = when (alignment) {
    TransportClusterAlignment.LEFT -> R.string.pref_layout_align_left
    TransportClusterAlignment.CENTER -> R.string.pref_layout_align_center
    TransportClusterAlignment.RIGHT -> R.string.pref_layout_align_right
}

@StringRes
private fun menuPositionLabelRes(position: PlayerMenuPosition): Int = when (position) {
    PlayerMenuPosition.TOP_RIGHT -> R.string.pref_layout_menu_pos_top_right
    PlayerMenuPosition.BOTTOM_RIGHT -> R.string.pref_layout_menu_pos_bottom_right
    PlayerMenuPosition.BOTTOM_LEFT -> R.string.pref_layout_menu_pos_bottom_left
}

@StringRes
private fun seekBarPositionLabelRes(position: PlayerSeekBarPosition): Int = when (position) {
    PlayerSeekBarPosition.ABOVE_CONTROLS -> R.string.pref_layout_seekbar_above
    PlayerSeekBarPosition.BELOW_CONTROLS -> R.string.pref_layout_seekbar_below
}

@StringRes
private fun controlsBackdropLabelRes(backdrop: PlayerControlsBackdrop): Int = when (backdrop) {
    PlayerControlsBackdrop.MINIMAL -> R.string.pref_layout_backdrop_minimal
    PlayerControlsBackdrop.GRADIENT -> R.string.pref_layout_backdrop_gradient
    PlayerControlsBackdrop.PILLS -> R.string.pref_layout_backdrop_pills
}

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

        SettingsSubheader(text = stringResource(R.string.pref_layout_studio_presets_header))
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
                                text = stringResource(presetLabelRes(preset)),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MpxTheme.colors.textPrimary,
                                maxLines = 1,
                            )
                            Text(
                                text = stringResource(presetSubtitleRes(preset)),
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

        SettingsSubheader(text = stringResource(R.string.pref_layout_studio_transport_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = TransportClusterStyle.entries.map { it.id to stringResource(clusterStyleLabelRes(it)) },
                selected = TransportClusterStyle.fromId(settings.transportClusterStyle).id,
                onSelect = { onUpdate(settings.copy(transportClusterStyle = it)) },
            )
            SettingsGroupDivider()
            SettingsChoicePillRow(
                options = TransportClusterAlignment.entries.map { it.id to stringResource(clusterAlignmentLabelRes(it)) },
                selected = TransportClusterAlignment.fromId(settings.transportClusterAlignment).id,
                onSelect = { onUpdate(settings.copy(transportClusterAlignment = it)) },
            )
        }

        SettingsSubheader(text = stringResource(R.string.pref_layout_studio_menu_pos_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = PlayerMenuPosition.entries.map { it.id to stringResource(menuPositionLabelRes(it)) },
                selected = PlayerMenuPosition.fromId(settings.playerMenuPosition).id,
                onSelect = { onUpdate(settings.copy(playerMenuPosition = it)) },
            )
            Text(
                text = stringResource(R.string.pref_layout_studio_menu_pos_note),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            )
        }

        val currentLeft = parseBottomSlots(settings.playerBottomLeftSlots)
        SettingsSubheader(text = stringResource(R.string.pref_layout_studio_bottom_left_header))
        SettingsGroupCard {
            StudioChipFlowRow(
                ids = PLAYER_BOTTOM_SLOT_IDS,
                isSelected = { it in currentLeft },
                labelFor = { id -> BOTTOM_SLOT_LABEL_RES[id]?.let { stringResource(it) } ?: id },
                verticalPaddingDp = 8,
                onClick = { id ->
                    val updated = toggleBoundedSlot(currentLeft, id)
                    onUpdate(settings.copy(playerBottomLeftSlots = updated.joinToString(",")))
                },
            )
        }

        val currentRight = parseBottomSlots(settings.playerBottomRightSlots)
        SettingsSubheader(text = stringResource(R.string.pref_layout_studio_bottom_right_header))
        SettingsGroupCard {
            StudioChipFlowRow(
                ids = PLAYER_BOTTOM_SLOT_IDS,
                isSelected = { it in currentRight },
                labelFor = { id -> BOTTOM_SLOT_LABEL_RES[id]?.let { stringResource(it) } ?: id },
                verticalPaddingDp = 8,
                onClick = { id ->
                    val updated = toggleBoundedSlot(currentRight, id)
                    onUpdate(settings.copy(playerBottomRightSlots = updated.joinToString(",")))
                },
            )
        }

        SettingsSubheader(text = stringResource(R.string.pref_layout_studio_chrome_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = PlayerSeekBarPosition.entries.map { it.id to stringResource(seekBarPositionLabelRes(it)) },
                selected = PlayerSeekBarPosition.fromId(settings.playerSeekBarPosition).id,
                onSelect = { onUpdate(settings.copy(playerSeekBarPosition = it)) },
            )
            SettingsGroupDivider()
            SettingsChoicePillRow(
                options = PlayerControlsBackdrop.entries.map { it.id to stringResource(controlsBackdropLabelRes(it)) },
                selected = PlayerControlsBackdrop.fromId(settings.playerControlsBackdrop).id,
                onSelect = { onUpdate(settings.copy(playerControlsBackdrop = it)) },
            )
            SettingsGroupDivider()
            SettingsChoicePillRow(
                options = listOf(
                    "2" to stringResource(R.string.pref_layout_studio_auto_hide_2s),
                    "3" to stringResource(R.string.pref_layout_studio_auto_hide_3s),
                    "5" to stringResource(R.string.pref_layout_studio_auto_hide_5s),
                    "0" to stringResource(R.string.pref_layout_studio_auto_hide_manual),
                ),
                selected = settings.controlsAutoHideSeconds.toString(),
                onSelect = { raw ->
                    onUpdate(settings.copy(controlsAutoHideSeconds = raw.toIntOrNull() ?: 3))
                },
            )
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.pref_layout_studio_show_quick_strip),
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
            text = stringResource(R.string.pref_layout_dropdown_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MpxTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(12.dp))
        SettingsGroupCard {
            StudioChipFlowRow(
                ids = PLAYER_DROPDOWN_ITEM_IDS,
                isSelected = { it in mainIds },
                labelFor = { id -> DROPDOWN_ITEM_LABEL_RES[id]?.let { stringResource(it) } ?: id },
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
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.pref_layout_dropdown_show_more),
                subtitle = stringResource(R.string.pref_layout_dropdown_show_more_desc),
                checked = settings.playerDropdownShowMore,
                onChange = { onUpdate(settings.copy(playerDropdownShowMore = it)) },
            )
        }
        Spacer(Modifier.height(16.dp))
        MpxSecondaryButton(
            text = stringResource(R.string.pref_layout_dropdown_reset),
            onClick = {
                onUpdate(
                    settings.copy(
                        playerDropdownMainItems = DEFAULT_DROPDOWN_MAIN_ITEMS,
                        playerDropdownShowMore = true,
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioChipFlowRow(
    ids: List<String>,
    isSelected: (String) -> Boolean,
    labelFor: @Composable (String) -> String,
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
