package com.mpx.player.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import org.koin.compose.viewmodel.koinViewModel
import com.mpx.player.data.settings.SettingsBackup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.draw.clip
import com.mpx.player.playback.PlaybackController
import com.mpx.player.playback.engine.MpvConfigPreset
import com.mpx.player.playback.engine.MpvConfigPresets
import com.mpx.player.playback.engine.MpvConfigSync
import org.koin.compose.koinInject
import java.io.File
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.components.MpxDialog
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.MpxSpaceM
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Issue #431 (houses #430, #432, #433): the Advanced settings screen,
 * mirroring mpvEx's Advanced screen — Backup & Restore, MPV
 * Configuration, Scripts — in MPx's own Compose style, strings and
 * navigation. Reached from Settings > Advanced > Advanced settings.
 *
 * The mpv.conf / input.conf editors are hosted here as internal
 * state (same drill-down pattern SettingsScreen uses): opening one
 * replaces the list, back closes the editor first. The editors write
 * filesDir/mpv (what libmpv reads) plus the pref cache, so the rows
 * below show the cached text's first line.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedSettingsScreen(
    onNavigateBack: () -> Unit,
    // Issue #432: the mpv config folder picker — the launcher lives
    // on the Activity (MainActivity), this screen only supplies the
    // callback, same as the SD-card picker in SettingsScreen.
    mpvConfigFolderLauncher: ActivityResultLauncher<Uri?>? = null,
    mpvConfigFolderHandler: ActivityResultHandler<Uri?>? = null,
    // Issue #433: the full-settings XML export/import pickers — same
    // pattern (launchers on the Activity, callbacks here).
    settingsExportLauncher: ActivityResultLauncher<String>? = null,
    settingsExportHandler: ActivityResultHandler<Uri?>? = null,
    settingsImportLauncher: ActivityResultLauncher<Array<String>>? = null,
    settingsImportHandler: ActivityResultHandler<Uri?>? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Migration Phase 2e: settings load/save live in SettingsViewModel
    // now — the screen holds no repository.
    val viewModel: SettingsViewModel = koinViewModel()
    val playbackController: PlaybackController = koinInject()
    val settings by viewModel.settings.collectAsState()
    var customProfiles by remember { mutableStateOf(MpvConfigPresets.loadCustomProfiles(context)) }
    var showCreateProfileDialog by remember { mutableStateOf(false) }

    val importProfileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull().orEmpty()
                val imported = MpvConfigPresets.parseImportedProfiles(raw)
                if (imported.isNotEmpty()) {
                    var current = MpvConfigPresets.loadCustomProfiles(context)
                    for (p in imported) {
                        current = MpvConfigPresets.addOrUpdateCustomProfile(context, p.title, p.subtitle, p.conf)
                    }
                    withContext(Dispatchers.Main) {
                        customProfiles = current
                        Toast.makeText(
                            context,
                            context.getString(R.string.adv_profile_imported, imported.size),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.adv_profile_import_failed),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }
        }
    }

    val exportProfilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val toExport = customProfiles
                val ok = runCatching {
                    val json = MpvConfigPresets.exportProfilesBundleJson(toExport)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } != null
                }.getOrDefault(false)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        if (ok) context.getString(R.string.adv_profile_exported, toExport.size)
                        else context.getString(R.string.adv_export_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    // Issue #433: import stages the URI (the confirm dialog asks
    // first — import replaces all current settings); the result
    // dialogs report the counts.
    var showImportConfirm by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var exportStats by remember { mutableStateOf<SettingsBackup.ExportStats?>(null) }
    var importStats by remember { mutableStateOf<SettingsBackup.ImportStats?>(null) }

    fun update(next: AppSettings) {
        viewModel.updateSettings(next)
    }

    fun applyPreset(preset: MpvConfigPreset) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                File(MpvConfigSync.configDir(context), MpvConfigSync.MPV_CONF).writeText(preset.conf)
                val saved = viewModel.loadSettingsNow()
                viewModel.updateSettings(saved.copy(mpvConf = preset.conf))
                if (saved.mpvConfStorageUri.isNotBlank()) {
                    MpvConfigSync.writeConfigFile(context, saved.mpvConfStorageUri, MpvConfigSync.MPV_CONF, preset.conf)
                }
                playbackController.applyMpvConf(preset.conf)
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    context.getString(R.string.adv_preset_applied, preset.title),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun sharePreset(preset: MpvConfigPreset) {
        val json = MpvConfigPresets.exportSingleProfileJson(preset)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "MPx Player Profile: ${preset.title}")
            putExtra(Intent.EXTRA_TEXT, json)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.adv_profile_share)))
    }

    // Issue #432: the picked folder takes the persistable read/write
    // permission, saves the tree URI, and gets the standard mpv
    // subfolders + an empty mpv.conf created inside it. A cancelled
    // pick (null) changes nothing.
    SideEffect {
        mpvConfigFolderHandler?.callback = { uri: Uri? ->
            if (uri != null) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                } catch (_: Exception) {
                }
                update(settings.copy(mpvConfStorageUri = uri.toString()))
                scope.launch(Dispatchers.IO) {
                    MpvConfigSync.prepareConfigFolder(context, uri.toString())
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.adv_config_folder_ready),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
        }
    }

    SideEffect {
        settingsExportHandler?.callback = { uri ->
            if (uri != null) {
                scope.launch {
                    val result = SettingsBackup.exportSettings(context, uri)
                    withContext(Dispatchers.Main) {
                        result.fold(
                            onSuccess = { stats -> exportStats = stats },
                            onFailure = {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.adv_export_failed),
                                    Toast.LENGTH_LONG,
                                ).show()
                            },
                        )
                    }
                }
            }
        }
        settingsImportHandler?.callback = { uri ->
            if (uri != null) {
                pendingImportUri = uri
                showImportConfirm = true
            }
        }
    }

    // Issue #270 (same pattern as SettingsScreen): reload on resume —
    // the editor writes the pref directly, so coming back must refresh
    // the row subtitles.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.reloadSettings()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var editing by rememberSaveable { mutableStateOf<MpvConfigType?>(null) }
    BackHandler(enabled = editing != null) { editing = null }
    // The editor saves through the repo; reload when it closes so the
    // row subtitles show the saved text.
    LaunchedEffect(editing) {
        if (editing == null) {
            viewModel.reloadSettings()
            customProfiles = MpvConfigPresets.loadCustomProfiles(context)
        }
    }

    val editingType = editing
    if (editingType != null) {
        ConfigEditorScreen(
            configType = editingType,
            viewModel = viewModel,
            storageUri = settings.mpvConfStorageUri,
            onNavigateBack = { editing = null },
        )
        return
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MpxTheme.colors.black,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.pref_advanced_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp),
                        color = MpxTheme.colors.textPrimary,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            stringResource(R.string.action_back),
                            tint = MpxTheme.colors.textPrimary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MpxTheme.colors.black),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            // Issue #433: full-settings XML export / import — the whole
            // app's settings in one file.
            item { PreferenceSectionHeader(text = stringResource(R.string.adv_section_backup_restore)) }
            item {
                PreferenceCard {
                    PreferenceRow(
                        title = stringResource(R.string.adv_export_settings),
                        subtitle = stringResource(R.string.adv_export_settings_summary),
                        icon = Icons.Filled.Upload,
                        onClick = { settingsExportLauncher?.launch(SettingsBackup.defaultExportFilename()) },
                    )
                    PreferenceDivider()
                    PreferenceRow(
                        title = stringResource(R.string.adv_import_settings),
                        subtitle = stringResource(R.string.adv_import_settings_summary),
                        icon = Icons.Filled.Download,
                        onClick = { settingsImportLauncher?.launch(arrayOf("text/xml", "application/xml", "*/*")) },
                    )
                }
            }
            item { PreferenceSectionHeader(text = stringResource(R.string.adv_section_mpv_config)) }
            item {
                val allPresets = remember(customProfiles) { customProfiles + MpvConfigPresets.builtIn }
                val activePresetId = remember(settings.mpvConf, allPresets) {
                    MpvConfigPresets.findMatchingPresetId(settings.mpvConf, allPresets)
                }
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
                            onClick = { showCreateProfileDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.adv_profile_save_current), fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { importProfileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(stringResource(R.string.adv_profile_import), fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                if (customProfiles.isEmpty()) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.adv_profile_export_empty),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    exportProfilesLauncher.launch("mpx-mpv-profiles.json")
                                }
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
                            val selected = preset.id == activePresetId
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
                                    .clickable { applyPreset(preset) }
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
                                        onClick = { sharePreset(preset) },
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
                                            onClick = {
                                                customProfiles = MpvConfigPresets.deleteCustomProfile(context, preset.id)
                                            },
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
                    }
                }
            }
            item {
                PreferenceCard {
                    // Issue #432: the config folder picker (mpvEx shape) —
                    // row tap opens the SAF folder picker, the X clears
                    // the stored URI and stops the sync.
                    PreferenceRow(
                        title = stringResource(R.string.adv_config_folder_title),
                        subtitle = MpvConfigSync.folderDisplayName(context, settings.mpvConfStorageUri)
                            ?: stringResource(R.string.adv_config_folder_none),
                        icon = Icons.Filled.Folder,
                        onClick = { mpvConfigFolderLauncher?.launch(null) },
                        trailing = {
                            IconButton(
                                onClick = { update(settings.copy(mpvConfStorageUri = "")) },
                                enabled = settings.mpvConfStorageUri.isNotBlank(),
                                modifier = Modifier.mpxFocusHighlight(CircleShape),
                            ) {
                                Icon(
                                    Icons.Filled.Clear,
                                    contentDescription = stringResource(R.string.adv_config_folder_none),
                                    tint = MpxTheme.colors.textSecondary,
                                )
                            }
                        },
                    )
                    PreferenceDivider()
                    PreferenceRow(
                        title = stringResource(R.string.adv_edit_mpv_conf),
                        subtitle = settings.mpvConf.lines().firstOrNull { it.isNotBlank() }?.trim()
                            ?: stringResource(R.string.adv_edit_tap_hint),
                        icon = Icons.Filled.Description,
                        onClick = { editing = MpvConfigType.MPV_CONF },
                    )
                    PreferenceDivider()
                    PreferenceRow(
                        title = stringResource(R.string.adv_edit_input_conf),
                        subtitle = settings.inputConf.lines().firstOrNull { it.isNotBlank() }?.trim()
                            ?: stringResource(R.string.adv_edit_tap_hint),
                        icon = Icons.Filled.Description,
                        onClick = { editing = MpvConfigType.INPUT_CONF },
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item {
                Text(
                    text = stringResource(R.string.adv_editor_applies_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpxTheme.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
            }
            // Issue #430: Lua scripts toggle — scripts in
            // filesDir/mpv/scripts/ (populated by #432's sync) load at
            // player start unless the toggle is off.
            item { PreferenceSectionHeader(text = stringResource(R.string.adv_section_scripts)) }
            item {
                PreferenceCard {
                    AdvancedToggleRow(
                        title = stringResource(R.string.adv_lua_title),
                        summary = stringResource(R.string.adv_lua_summary),
                        checked = settings.enableLuaScripts,
                        onChange = { update(settings.copy(enableLuaScripts = it)) },
                    )
                }
            }
        }
    }

    // Issue #433: import asks first (it replaces all current
    // settings); the result dialogs report the counts, and the import
    // one says a restart is needed — the running app keeps its
    // in-memory copy until then.
    if (showCreateProfileDialog) {
        var profileName by remember { mutableStateOf("") }
        var profileDesc by remember { mutableStateOf("") }
        MpxDialog(
            title = stringResource(R.string.adv_profile_save_current),
            onDismiss = { showCreateProfileDialog = false },
            confirmText = stringResource(R.string.action_save),
            onConfirm = {
                val confText = settings.mpvConf.ifBlank {
                    runCatching { File(MpvConfigSync.configDir(context), MpvConfigSync.MPV_CONF).readText() }
                        .getOrDefault("")
                }
                val name = profileName.trim().ifBlank { "Custom Profile" }
                customProfiles = MpvConfigPresets.addOrUpdateCustomProfile(
                    context = context,
                    title = name,
                    subtitle = profileDesc.trim(),
                    conf = confText,
                )
                showCreateProfileDialog = false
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
            onDismiss = { showImportConfirm = false },
            confirmText = stringResource(R.string.adv_import_settings),
            onConfirm = {
                val uri = pendingImportUri
                showImportConfirm = false
                if (uri != null) {
                    scope.launch {
                        val result = SettingsBackup.importSettings(context, uri)
                        withContext(Dispatchers.Main) {
                            result.fold(
                                onSuccess = { importResult ->
                                    when (importResult) {
                                        is SettingsBackup.ImportResult.Success -> {
                                            importStats = importResult.stats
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
                }
            },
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
        MpxDialog(
            title = stringResource(R.string.adv_export_complete_title),
            onDismiss = { exportStats = null },
            confirmText = stringResource(R.string.action_ok),
            onConfirm = { exportStats = null },
        ) {
            Text(
                text = stringResource(R.string.adv_exported_message, stats.totalExported),
                style = MaterialTheme.typography.bodyMedium,
                color = MpxTheme.colors.textSecondary,
            )
        }
    }

    importStats?.let { stats ->
        MpxDialog(
            title = stringResource(R.string.adv_import_complete_title),
            onDismiss = { importStats = null },
            confirmText = stringResource(R.string.action_ok),
            onConfirm = { importStats = null },
        ) {
            Text(
                text = stringResource(R.string.adv_import_result, stats.imported, stats.failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MpxTheme.colors.textSecondary,
            )
        }
    }
}

/** A switch row with a title + summary, same shape as SettingsScreen's ToggleRow. */
@Composable
private fun AdvancedToggleRow(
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
