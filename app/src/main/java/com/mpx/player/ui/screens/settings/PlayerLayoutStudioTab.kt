package com.mpx.player.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/**
 * Live 16:9 miniature player wireframe preview showing the active layout configuration.
 */
@Composable
internal fun PlayerLayoutPreviewCard(
    settings: AppSettings,
    modifier: Modifier = Modifier,
) {
    val menuPos = PlayerMenuPosition.fromId(settings.playerMenuPosition)
    val clusterStyle = TransportClusterStyle.fromId(settings.transportClusterStyle)
    val clusterAlign = TransportClusterAlignment.fromId(settings.transportClusterAlignment)
    val seekBarPos = PlayerSeekBarPosition.fromId(settings.playerSeekBarPosition)
    val backdrop = PlayerControlsBackdrop.fromId(settings.playerControlsBackdrop)
    val leftSlots = buildList {
        if (menuPos == PlayerMenuPosition.BOTTOM_LEFT) add("more")
        addAll(parseBottomSlots(settings.playerBottomLeftSlots))
    }.distinct().take(2)
    val rightSlots = buildList {
        addAll(parseBottomSlots(settings.playerBottomRightSlots))
        if (menuPos == PlayerMenuPosition.BOTTOM_RIGHT) add("more")
    }.distinct().take(2)

    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF141519),
                        Color(0xFF0A0B0E),
                        Color(0xFF121318),
                    ),
                ),
            )
            .border(MpxHairline, MpxTheme.colors.border.copy(alpha = 0.65f), shape),
    ) {
        // Optional gradient scrim
        if (backdrop == PlayerControlsBackdrop.GRADIENT && !settings.hidePlayerControlsBackground) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent))),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar preview
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Episode 01 · 1080p",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (!settings.minimalPlayerUi && "decoder" !in settings.hiddenPlayerHeaderIds) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            Text("HW", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (menuPos == PlayerMenuPosition.TOP_RIGHT) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                if (settings.showPlayerStripMenu && !settings.minimalPlayerUi) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Audio", "Sub", "1×", "Fit").forEach { label ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 8.sp)
                            }
                        }
                    }
                }
            }

            // Bottom area preview
            val previewSeekRow: @Composable () -> Unit = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("08:24", color = Color.White.copy(alpha = 0.85f), fontSize = 8.sp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.25f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.42f)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(MpxTheme.colors.primary),
                        )
                    }
                    Text("24:10", color = Color.White.copy(alpha = 0.6f), fontSize = 8.sp)
                }
            }

            val previewCluster: @Composable () -> Unit = {
                val isPill = clusterStyle == TransportClusterStyle.FLOATING_PILL
                Row(
                    modifier = if (isPill) {
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(MpxHairline, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    } else {
                        Modifier
                    },
                    horizontalArrangement = Arrangement.spacedBy(if (isPill) 4.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Box(
                        modifier = Modifier
                            .size(if (isPill) 22.dp else 26.dp)
                            .clip(CircleShape)
                            .background(MpxTheme.colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MpxTheme.colors.onPrimary, modifier = Modifier.size(14.dp))
                    }
                    Icon(Icons.Filled.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                }
            }

            @Composable
            fun PreviewSlotIcon(id: String) {
                Box(
                    modifier = if (backdrop == PlayerControlsBackdrop.PILLS) {
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                    } else {
                        Modifier.size(20.dp)
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = bottomSlotIcon(id),
                        contentDescription = null,
                        tint = if (id == "more") MpxTheme.colors.primary else Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(13.dp),
                    )
                }
            }

            val previewTransportRow: @Composable () -> Unit = {
                when (clusterAlign) {
                    TransportClusterAlignment.CENTER -> Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            modifier = Modifier.align(Alignment.CenterStart),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) { leftSlots.forEach { PreviewSlotIcon(it) } }
                        Box(Modifier.align(Alignment.Center)) { previewCluster() }
                        Row(
                            modifier = Modifier.align(Alignment.CenterEnd),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) { rightSlots.forEach { PreviewSlotIcon(it) } }
                    }
                    TransportClusterAlignment.LEFT -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        previewCluster()
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            (leftSlots + rightSlots).distinct().take(4).forEach { PreviewSlotIcon(it) }
                        }
                    }
                    TransportClusterAlignment.RIGHT -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            (leftSlots + rightSlots).distinct().take(4).forEach { PreviewSlotIcon(it) }
                        }
                        previewCluster()
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (seekBarPos == PlayerSeekBarPosition.BELOW_CONTROLS) {
                    previewTransportRow()
                    previewSeekRow()
                } else {
                    previewSeekRow()
                    previewTransportRow()
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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

        // One-tap presets
        SettingsSubheader(text = "Layout Presets")
        val presetRows = PlayerLayoutPreset.entries.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            presetRows.forEach { rowPresets ->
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

        // Transport cluster style & alignment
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

        // Three-dot menu button position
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

        // Bottom Left & Bottom Right slots
        val currentLeft = parseBottomSlots(settings.playerBottomLeftSlots)
        SettingsSubheader(text = "Bottom Left Slots (up to 2)")
        SettingsGroupCard {
            SlotPickerFlowRow(
                selectedIds = currentLeft,
                onToggle = { id ->
                    val updated = if (id in currentLeft) {
                        currentLeft - id
                    } else if (currentLeft.size < 2) {
                        currentLeft + id
                    } else {
                        currentLeft.drop(1) + id
                    }
                    onUpdate(settings.copy(playerBottomLeftSlots = updated.joinToString(",")))
                },
            )
        }

        val currentRight = parseBottomSlots(settings.playerBottomRightSlots)
        SettingsSubheader(text = "Bottom Right Slots (up to 2)")
        SettingsGroupCard {
            SlotPickerFlowRow(
                selectedIds = currentRight,
                onToggle = { id ->
                    val updated = if (id in currentRight) {
                        currentRight - id
                    } else if (currentRight.size < 2) {
                        currentRight + id
                    } else {
                        currentRight.drop(1) + id
                    }
                    onUpdate(settings.copy(playerBottomRightSlots = updated.joinToString(",")))
                },
            )
        }

        // Chrome & ergonomics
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
                onCheckedChange = { onUpdate(settings.copy(showPlayerStripMenu = it)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PLAYER_DROPDOWN_ITEM_IDS.forEach { id ->
                    val selected = id in mainIds
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val updated = if (selected) {
                                if (mainIds.size > 1) mainIds - id else mainIds
                            } else {
                                mainIds + id
                            }
                            onUpdate(settings.copy(playerDropdownMainItems = updated.joinToString(",")))
                        },
                        label = { Text(dropdownItemLabel(id), style = MaterialTheme.typography.labelMedium) },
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
private fun SlotPickerFlowRow(
    selectedIds: List<String>,
    onToggle: (String) -> Unit,
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PLAYER_BOTTOM_SLOT_IDS.forEach { id ->
            val selected = id in selectedIds
            FilterChip(
                selected = selected,
                onClick = { onToggle(id) },
                label = { Text(bottomSlotLabel(id), style = MaterialTheme.typography.labelMedium) },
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

private fun bottomSlotIcon(id: String): ImageVector = when (id) {
    "lock" -> Icons.Filled.LockOpen
    "rotation" -> Icons.Filled.ScreenRotation
    "more" -> Icons.Filled.MoreVert
    "subtitles" -> Icons.Filled.Subtitles
    "audio" -> Icons.Filled.Audiotrack
    "aspect" -> Icons.Filled.AspectRatio
    "speed" -> Icons.Filled.Speed
    "pip" -> Icons.Filled.PictureInPictureAlt
    "screenshot" -> Icons.Filled.CameraAlt
    else -> Icons.Filled.MoreVert
}

private fun bottomSlotLabel(id: String): String = when (id) {
    "lock" -> "Lock"
    "rotation" -> "Rotate"
    "subtitles" -> "Subtitles"
    "audio" -> "Audio"
    "aspect" -> "Aspect"
    "speed" -> "Speed"
    "pip" -> "PiP"
    "screenshot" -> "Screenshot"
    else -> id
}

private fun dropdownItemLabel(id: String): String = when (id) {
    "audio" -> "Audio"
    "subtitles" -> "Subtitles"
    "speed" -> "Speed"
    "aspect" -> "Aspect Ratio"
    "decoder" -> "Decoder"
    "sleep" -> "Sleep Timer"
    "filters" -> "Video Filters"
    "zoom" -> "Zoom"
    "pip" -> "PiP"
    "background" -> "Background Play"
    "repeat" -> "Repeat"
    "shuffle" -> "Shuffle"
    "ab_loop" -> "A-B Loop"
    "screenshot" -> "Screenshot"
    "favourite" -> "Favourite"
    "playlist" -> "Add to Playlist"
    "lan_cast" -> "LAN Cast"
    "media_info" -> "Media Info"
    "tutorial" -> "Tutorial"
    else -> id
}
