package com.mpx.player.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import com.mpx.player.data.settings.SettingsBackup
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.PlaybackController
import com.mpx.player.playback.engine.MpvConfigPresets
import com.mpx.player.playback.engine.MpvConfigSync
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsNavigationRow
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Issue #431 (houses #430, #432, #433): Advanced settings screen — Backup & Restore,
 * MPV Configuration presets/editors, and Lua Scripts toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedSettingsScreen(
    onNavigateBack: () -> Unit,
    mpvConfigFolderLauncher: ActivityResultLauncher<Uri?>? = null,
    mpvConfigFolderHandler: ActivityResultHandler<Uri?>? = null,
    settingsExportLauncher: ActivityResultLauncher<String>? = null,
    settingsExportHandler: ActivityResultHandler<Uri?>? = null,
    settingsImportLauncher: ActivityResultLauncher<Array<String>>? = null,
    settingsImportHandler: ActivityResultHandler<Uri?>? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel: SettingsViewModel = koinViewModel()
    val playbackController: PlaybackController = koinInject()
    val settings by viewModel.settings.collectAsState()
    var customProfiles by remember { mutableStateOf(MpvConfigPresets.loadCustomProfiles(context)) }
    var showCreateProfileDialog by remember { mutableStateOf(false) }

    val importProfileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val updated = importCustomProfilesFromUri(context, uri)
                if (updated != null) {
                    customProfiles = updated
                } else {
                    Toast.makeText(
                        context,
                        context.getString(R.string.adv_profile_import_failed),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    val exportProfilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                exportCustomProfilesToUri(context, uri, customProfiles)
            }
        }
    }

    var showImportConfirm by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var exportStats by remember { mutableStateOf<SettingsBackup.ExportStats?>(null) }
    var importStats by remember { mutableStateOf<SettingsBackup.ImportStats?>(null) }

    fun update(next: AppSettings) {
        viewModel.updateSettings(next)
    }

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
                scope.launch { prepareMpvConfigFolder(context, uri.toString()) }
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
            item { SettingsSubheader(modifier = Modifier.padding(horizontal = MpxSpaceL), text = stringResource(R.string.adv_section_backup_restore)) }
            item {
                SettingsGroupCard(modifier = Modifier.padding(horizontal = MpxSpaceL)) {
                    SettingsNavigationRow(
                        title = stringResource(R.string.adv_export_settings),
                        subtitle = stringResource(R.string.adv_export_settings_summary),
                        icon = Icons.Filled.Upload,
                        onClick = { settingsExportLauncher?.launch(SettingsBackup.defaultExportFilename()) },
                    )
                    SettingsGroupDivider()
                    SettingsNavigationRow(
                        title = stringResource(R.string.adv_import_settings),
                        subtitle = stringResource(R.string.adv_import_settings_summary),
                        icon = Icons.Filled.Download,
                        onClick = { settingsImportLauncher?.launch(arrayOf("text/xml", "application/xml", "*/*")) },
                    )
                }
            }
            item { SettingsSubheader(modifier = Modifier.padding(horizontal = MpxSpaceL), text = stringResource(R.string.adv_section_mpv_config)) }
            item {
                val allPresets = remember(customProfiles) { customProfiles + MpvConfigPresets.builtIn }
                val activePresetId = remember(settings.mpvConf, allPresets) {
                    MpvConfigPresets.findMatchingPresetId(settings.mpvConf, allPresets)
                }
                MpvPresetsSection(
                    allPresets = allPresets,
                    activePresetId = activePresetId,
                    hasCustomProfiles = customProfiles.isNotEmpty(),
                    onCreateProfileClick = { showCreateProfileDialog = true },
                    onImportProfilesClick = {
                        importProfileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onExportProfilesClick = { exportProfilesLauncher.launch("mpx-mpv-profiles.json") },
                    onEmptyExport = {
                        Toast.makeText(
                            context,
                            context.getString(R.string.adv_profile_export_empty),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onApplyPreset = { preset ->
                        scope.launch { applyMpvPreset(context, viewModel, playbackController, preset) }
                    },
                    onSharePreset = { preset -> shareMpvPreset(context, preset) },
                    onDeleteCustomPreset = { preset ->
                        customProfiles = MpvConfigPresets.deleteCustomProfile(context, preset.id)
                    },
                )
            }
            item {
                SettingsGroupCard(modifier = Modifier.padding(horizontal = MpxSpaceL)) {
                    SettingsNavigationRow(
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
                    SettingsGroupDivider()
                    SettingsNavigationRow(
                        title = stringResource(R.string.adv_edit_mpv_conf),
                        subtitle = settings.mpvConf.lines().firstOrNull { it.isNotBlank() }?.trim()
                            ?: stringResource(R.string.adv_edit_tap_hint),
                        icon = Icons.Filled.Description,
                        onClick = { editing = MpvConfigType.MPV_CONF },
                    )
                    SettingsGroupDivider()
                    SettingsNavigationRow(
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
            item { SettingsSubheader(modifier = Modifier.padding(horizontal = MpxSpaceL), text = stringResource(R.string.adv_section_scripts)) }
            item {
                SettingsGroupCard(modifier = Modifier.padding(horizontal = MpxSpaceL)) {
                    ToggleRow(
                        label = stringResource(R.string.adv_lua_title),
                        subtitle = stringResource(R.string.adv_lua_summary),
                        checked = settings.enableLuaScripts,
                        onChange = { update(settings.copy(enableLuaScripts = it)) },
                    )
                }
            }
        }
    }

    AdvancedSettingsDialogs(
        context = context,
        settings = settings,
        showCreateProfileDialog = showCreateProfileDialog,
        onDismissCreateProfile = { showCreateProfileDialog = false },
        onProfilesUpdated = { customProfiles = it },
        showImportConfirm = showImportConfirm,
        onDismissImportConfirm = { showImportConfirm = false },
        onConfirmImport = {
            val uri = pendingImportUri
            showImportConfirm = false
            if (uri != null) {
                scope.launch {
                    runSettingsImport(context, uri, viewModel) { stats -> importStats = stats }
                }
            }
        },
        exportStats = exportStats,
        onDismissExportStats = { exportStats = null },
        importStats = importStats,
        onDismissImportStats = { importStats = null },
    )
}
