package com.mpx.player.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.mpx.player.R
import com.mpx.player.data.settings.SettingsBackup
import com.mpx.player.playback.PlaybackController
import com.mpx.player.playback.engine.MpvConfigPreset
import com.mpx.player.playback.engine.MpvConfigPresets
import com.mpx.player.playback.engine.MpvConfigSync
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * IO and platform side-effect helpers for [AdvancedSettingsScreen], keeping file I/O,
 * ContentResolver streams, and intent sharing out of composable bodies.
 */
internal suspend fun importCustomProfilesFromUri(
    context: Context,
    uri: Uri,
): List<MpvConfigPreset>? = withContext(Dispatchers.IO) {
    val raw = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    }.getOrNull().orEmpty()
    val imported = MpvConfigPresets.parseImportedProfiles(raw)
    if (imported.isEmpty()) return@withContext null
    var current = MpvConfigPresets.loadCustomProfiles(context)
    for (p in imported) {
        current = MpvConfigPresets.addOrUpdateCustomProfile(context, p.title, p.subtitle, p.conf)
    }
    withContext(Dispatchers.Main) {
        Toast.makeText(
            context,
            context.getString(R.string.adv_profile_imported, imported.size),
            Toast.LENGTH_SHORT,
        ).show()
    }
    current
}

internal suspend fun exportCustomProfilesToUri(
    context: Context,
    uri: Uri,
    profiles: List<MpvConfigPreset>,
) {
    val ok = withContext(Dispatchers.IO) {
        runCatching {
            val json = MpvConfigPresets.exportProfilesBundleJson(profiles)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } != null
        }.getOrDefault(false)
    }
    Toast.makeText(
        context,
        if (ok) context.getString(R.string.adv_profile_exported, profiles.size)
        else context.getString(R.string.adv_export_failed),
        Toast.LENGTH_SHORT,
    ).show()
}

internal suspend fun applyMpvPreset(
    context: Context,
    viewModel: SettingsViewModel,
    playbackController: PlaybackController,
    preset: MpvConfigPreset,
) {
    withContext(Dispatchers.IO) {
        runCatching {
            File(MpvConfigSync.configDir(context), MpvConfigSync.MPV_CONF).writeText(preset.conf)
            val saved = viewModel.loadSettingsNow()
            viewModel.updateSettings(saved.copy(mpvConf = preset.conf))
            if (saved.mpvConfStorageUri.isNotBlank()) {
                MpvConfigSync.writeConfigFile(context, saved.mpvConfStorageUri, MpvConfigSync.MPV_CONF, preset.conf)
            }
            playbackController.applyMpvConf(preset.conf)
        }
    }
    Toast.makeText(
        context,
        context.getString(R.string.adv_preset_applied, preset.title),
        Toast.LENGTH_SHORT,
    ).show()
}

internal fun shareMpvPreset(
    context: Context,
    preset: MpvConfigPreset,
) {
    val json = MpvConfigPresets.exportSingleProfileJson(preset)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "MPx Player Profile: ${preset.title}")
        putExtra(Intent.EXTRA_TEXT, json)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.adv_profile_share)))
}

internal suspend fun prepareMpvConfigFolder(
    context: Context,
    uriString: String,
) {
    withContext(Dispatchers.IO) {
        MpvConfigSync.prepareConfigFolder(context, uriString)
    }
    Toast.makeText(
        context,
        context.getString(R.string.adv_config_folder_ready),
        Toast.LENGTH_SHORT,
    ).show()
}

internal suspend fun runSettingsImport(
    context: Context,
    uri: Uri,
    viewModel: SettingsViewModel,
    onSuccessStats: (SettingsBackup.ImportStats) -> Unit,
) {
    val result = SettingsBackup.importSettings(context, uri)
    withContext(Dispatchers.Main) {
        result.fold(
            onSuccess = { importResult ->
                when (importResult) {
                    is SettingsBackup.ImportResult.Success -> {
                        onSuccessStats(importResult.stats)
                        viewModel.reloadSettings()
                    }
                    SettingsBackup.ImportResult.InvalidFile -> {
                        Toast.makeText(
                            context,
                            context.getString(R.string.adv_import_invalid),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            },
            onFailure = {
                Toast.makeText(
                    context,
                    context.getString(R.string.adv_import_failed),
                    Toast.LENGTH_LONG,
                ).show()
            },
        )
    }
}
