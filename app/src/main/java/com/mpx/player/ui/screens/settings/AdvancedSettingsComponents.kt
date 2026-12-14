package com.mpx.player.ui.screens.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.data.settings.SettingsBackup
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.engine.MpvConfigPreset
import com.mpx.player.playback.engine.MpvConfigPresets
import com.mpx.player.playback.engine.MpvConfigSync
import com.mpx.player.ui.components.MpxDialog
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.MpxSpaceM
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import java.io.File

@Composable
internal fun MpvPresetsSection(
    allPresets: List<MpvConfigPreset>,
    activePresetId: String?,
    hasCustomProfiles: Boolean,
    onCreateProfileClick: () -> Unit,
    onImportProfilesClick: () -> Unit,
    onExportProfilesClick: () -> Unit,
    onEmptyExport: () -> Unit,
    onApplyPreset: (MpvConfigPreset) -> Unit,
    onSharePreset: (MpvConfigPreset) -> Unit,
    onDeleteCustomPreset: (MpvConfigPreset) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.adv_presets_title),
                style = MaterialTheme.typography.labelMedium,
                color = MpxTheme.colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = onCreateProfileClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.adv_profile_save_current), fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = onImportProfilesClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(stringResource(R.string.adv_profile_import), fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = {
                    if (!hasCustomProfiles) onEmptyExport() else onExportProfilesClick()
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(stringResource(R.string.adv_profile_export), fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(allPresets, key = { it.id }) { preset ->
                MpvPresetCard(
                    preset = preset,
                    selected = preset.id == activePresetId,
                    onClick = { onApplyPreset(preset) },
                    onShare = { onSharePreset(preset) },
                    onDelete = { onDeleteCustomPreset(preset) },
                )
            }
        }
    }
}

@Composable
private fun MpvPresetCard(
    preset: MpvConfigPreset,
    selected: Boolean,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(184.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) MpxTheme.colors.primary.copy(alpha = 0.18f)
                else MpxTheme.colors.surfaceRaised,
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) MpxTheme.colors.primary else MpxTheme.colors.border.copy(alpha = 0.5f),
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = preset.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (preset.isCustom) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MpxTheme.colors.primary.copy(alpha = 0.2f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = stringResource(R.string.adv_profile_custom_badge),
                        color = MpxTheme.colors.primary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = preset.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MpxTheme.colors.textSecondary,
            maxLines = 2,
            lineHeight = 15.sp,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            IconButton(
                onClick = onShare,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.adv_profile_share),
                    tint = MpxTheme.colors.textSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }
            if (preset.isCustom) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MpxTheme.colors.textSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AdvancedSettingsDialogs(
    context: Context,
    settings: AppSettings,
    showCreateProfileDialog: Boolean,
    onDismissCreateProfile: () -> Unit,
    onProfilesUpdated: (List<MpvConfigPreset>) -> Unit,
    showImportConfirm: Boolean,
    onDismissImportConfirm: () -> Unit,
    onConfirmImport: () -> Unit,
    exportStats: SettingsBackup.ExportStats?,
    onDismissExportStats: () -> Unit,
    importStats: SettingsBackup.ImportStats?,
    onDismissImportStats: () -> Unit,
) {
    if (showCreateProfileDialog) {
        var profileName by remember { mutableStateOf("") }
        var profileDesc by remember { mutableStateOf("") }
        MpxDialog(
            title = stringResource(R.string.adv_profile_save_current),
            onDismiss = onDismissCreateProfile,
            confirmText = stringResource(R.string.action_save),
            onConfirm = {
                val confText = settings.mpvConf.ifBlank {
                    runCatching { File(MpvConfigSync.configDir(context), MpvConfigSync.MPV_CONF).readText() }
                        .getOrDefault("")
                }
                val name = profileName.trim().ifBlank { "Custom Profile" }
                val updated = MpvConfigPresets.addOrUpdateCustomProfile(
                    context = context,
                    title = name,
                    subtitle = profileDesc.trim(),
                    conf = confText,
                )
                onProfilesUpdated(updated)
                onDismissCreateProfile()
                Toast.makeText(
                    context,
                    context.getString(R.string.adv_profile_saved, name),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            dismissText = stringResource(R.string.action_cancel),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it },
                    placeholder = { Text(stringResource(R.string.adv_profile_name_hint), fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = profileDesc,
                    onValueChange = { profileDesc = it },
                    placeholder = { Text(stringResource(R.string.adv_profile_desc_hint), fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showImportConfirm) {
        MpxDialog(
            title = stringResource(R.string.adv_import_confirm_title),
            onDismiss = onDismissImportConfirm,
            confirmText = stringResource(R.string.adv_import_settings),
            onConfirm = onConfirmImport,
            dismissText = stringResource(R.string.action_cancel),
        ) {
            Text(
                text = stringResource(R.string.adv_import_confirm_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MpxTheme.colors.textSecondary,
            )
        }
    }

    exportStats?.let { stats ->
        AdvancedInfoDialog(
            title = stringResource(R.string.adv_export_complete_title),
            message = stringResource(R.string.adv_exported_message, stats.totalExported),
            onDismiss = onDismissExportStats,
        )
    }

    importStats?.let { stats ->
        AdvancedInfoDialog(
            title = stringResource(R.string.adv_import_complete_title),
            message = stringResource(R.string.adv_import_result, stats.imported, stats.failed),
            onDismiss = onDismissImportStats,
        )
    }
}

@Composable
private fun AdvancedInfoDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
) {
    MpxDialog(
        title = title,
        onDismiss = onDismiss,
        confirmText = stringResource(R.string.action_ok),
        onConfirm = onDismiss,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MpxTheme.colors.textSecondary,
        )
    }
}

@Composable
internal fun AdvancedToggleRow(
    title: String,
    summary: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .mpxFocusHighlight(MpxShapes.small)
            .clickable { onChange(!checked) }
            .padding(horizontal = MpxSpaceL, vertical = MpxSpaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MpxTheme.colors.textPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textMuted,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MpxTheme.colors.primary,
                checkedTrackColor = MpxTheme.colors.primary.copy(alpha = 0.4f),
            ),
        )
    }
}
