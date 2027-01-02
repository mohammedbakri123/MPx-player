package com.mpx.player.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mpx.player.BuildConfig
import com.mpx.player.R
import com.mpx.player.data.repository.releaseUsbTreePermission
import com.mpx.player.domain.model.SettingCategory
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.DecoderMode
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.playback.PlaybackService
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.screens.settings.categories.AboutCategorySection
import com.mpx.player.ui.screens.settings.categories.AdvancedCategorySection
import com.mpx.player.ui.screens.settings.categories.AppearanceCategorySection
import com.mpx.player.ui.screens.settings.categories.GesturesCategorySection
import com.mpx.player.ui.screens.settings.categories.ListCategorySection
import com.mpx.player.ui.screens.settings.categories.MusicPlayerCategorySection
import com.mpx.player.ui.screens.settings.categories.PipCategorySection
import com.mpx.player.ui.screens.settings.categories.PlayerCategorySection
import com.mpx.player.ui.screens.settings.categories.SubtitleCategorySection
import com.mpx.player.ui.screens.settings.categories.TabsCategorySection
import com.mpx.player.ui.screens.settings.components.DevDiagnosticsData
import com.mpx.player.ui.screens.settings.components.SettingsCategoryList
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxDrillTransform
import com.mpx.player.ui.theme.mpxFastFadeTransform
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.ui.theme.mpxPaletteFor
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    initialCategoryId: String? = null,
    onOpenOverlaySettings: (() -> Unit)? = null,
    onOpenAppIconSettings: (() -> Unit)? = null,
    onOpenAdvancedSettings: (() -> Unit)? = null,
    onOpenAboutBeta: (() -> Unit)? = null,
    // USB OTG storage: the drive-root picker lives on the Activity (see
    // MainActivity) — the List section only supplies the callback below.
    usbFolderLauncher: ActivityResultLauncher<Uri?>? = null,
    usbFolderHandler: ActivityResultHandler<Uri?>? = null,
    currentLanguage: String = "system",
    onLanguageChanged: ((String) -> Unit)? = null,
    onThemeChanged: ((String) -> Unit)? = null,
    onPaletteChanged: ((String) -> Unit)? = null,
    onThemeColorChanged: ((String) -> Unit)? = null,
    onAppearanceChanged: ((AppSettings) -> Unit)? = null,
    playbackCoordinator: PlaybackCoordinator,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val viewModel: SettingsViewModel = koinViewModel()
    val settings by viewModel.settings.collectAsState()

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

    androidx.compose.runtime.LaunchedEffect(initialCategoryId) {
        if (!initialCategoryId.isNullOrBlank()) {
            viewModel.selectCategory(initialCategoryId)
        }
    }

    val selectedId by viewModel.selectedCategoryId.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val settingsSearchQuery by viewModel.searchQuery.collectAsState()
    var showFoldersBlacklist by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = isSearching || showFoldersBlacklist || selectedId != null) {
        if (showFoldersBlacklist) {
            showFoldersBlacklist = false
        } else {
            viewModel.handleBack()
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var devDiagnostics by remember { mutableStateOf<DevDiagnosticsData?>(null) }

    fun update(next: AppSettings, commit: Boolean = false) {
        val prev = viewModel.settings.value
        val oldLanguage = prev.appLanguage
        val oldTheme = prev.appTheme
        val oldPalette = prev.colorPalette
        val oldThemeColor = prev.themeColor
        val oldDecoder = prev.decoderMode
        viewModel.updateSettings(next, commit = commit)
        if (next.appLanguage != oldLanguage) {
            onLanguageChanged?.invoke(next.appLanguage)
        }
        if (next.appTheme != oldTheme) {
            onThemeChanged?.invoke(next.appTheme)
        }
        if (next.colorPalette != oldPalette) {
            onPaletteChanged?.invoke(next.colorPalette)
        }
        if (next.themeColor != oldThemeColor) {
            onThemeColorChanged?.invoke(next.themeColor)
        }
        if (shouldNotifyAppearanceChanged(prev, next)) {
            onAppearanceChanged?.invoke(next)
        }
        if (next.decoderMode != oldDecoder) {
            val decMode = DecoderMode.values().find { it.label == next.decoderMode } ?: DecoderMode.HW
            playbackCoordinator.setDecoderMode(decMode)
        }
        if (next.replayGainMode != prev.replayGainMode) {
            playbackCoordinator.applyPlaybackTweaks(next)
        }
    }

    // USB OTG storage: the picker result — persist the read AND write
    // grants and the tree URI, then drop the cached scan so Local picks
    // the drive up on its next refresh. The write grant is what lets
    // the file actions (delete / rename / move) work on the drive; a
    // tree picked read-only before that (Settings took read only)
    // fails those actions until it is re-picked here.
    SideEffect {
        usbFolderHandler?.callback = { uri: Uri? ->
            if (uri != null) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                } catch (_: Exception) {
                }
                update(settings.copy(usbStorageUri = uri.toString()), commit = true)
                viewModel.invalidateMediaCache()
            }
        }
    }

    fun removeUsbStorage() {
        releaseUsbTreePermission(context, settings.usbStorageUri)
        update(settings.copy(usbStorageUri = ""), commit = true)
        viewModel.invalidateMediaCache()
    }

    fun stopBackgroundPlayback() {
        PlaybackService.stop(context)
        playbackCoordinator.setVideoBackgroundActive(false)
        playbackCoordinator.setBackgroundPlaying(false)
    }

    fun toggleMusicTab(tabId: String, currentVal: Boolean) {
        if (!viewModel.toggleMusicTab(tabId, currentVal)) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.settings_tab_min_one_required),
                )
            }
        }
    }

    fun toggleMainTab(route: String, currentVal: Boolean) {
        if (!viewModel.toggleMainTab(route, currentVal)) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.settings_tab_min_one_required),
                )
            }
        }
    }

    val activeLanguage = viewModel.activeLanguage(currentLanguage)

    val themeSubtitle = when (settings.appTheme) {
        "Light" -> stringResource(R.string.theme_option_light)
        "Dark" -> stringResource(R.string.theme_option_dark)
        else -> stringResource(R.string.theme_option_system)
    }
    val paletteName = stringResource(mpxPaletteFor(settings.colorPalette).nameRes)
    val appearanceSubtitle = "$paletteName · $themeSubtitle"

    val categories = listOf(
        SettingCategory(SettingsDestination.APPEARANCE, stringResource(R.string.pref_appearance_title), appearanceSubtitle, Icons.Filled.ColorLens),
        SettingCategory(SettingsDestination.LAYOUT, stringResource(R.string.pref_layout_title), stringResource(R.string.pref_layout_summary), Icons.Filled.DashboardCustomize),
        SettingCategory(SettingsDestination.TABS, stringResource(R.string.settings_category_tabs), stringResource(R.string.settings_category_tabs_sub), Icons.Filled.Tab),
        SettingCategory(SettingsDestination.PLAYER, stringResource(R.string.settings_category_player), stringResource(R.string.pref_player_summary), Icons.Filled.PlayCircleOutline),
        SettingCategory(SettingsDestination.MUSIC_PLAYER, stringResource(R.string.settings_category_music_player), stringResource(R.string.settings_category_music_player_sub), Icons.Filled.MusicNote),
        SettingCategory(SettingsDestination.GESTURES, stringResource(R.string.pref_gestures_title), stringResource(R.string.pref_gestures_summary), Icons.Filled.TouchApp),
        SettingCategory(SettingsDestination.PIP, stringResource(R.string.settings_category_pip), stringResource(R.string.settings_category_pip_sub), Icons.Filled.PictureInPictureAlt),
        SettingCategory(SettingsDestination.LIST, stringResource(R.string.settings_category_list), stringResource(R.string.settings_category_list_sub), Icons.AutoMirrored.Filled.FormatListBulleted),
        SettingCategory(SettingsDestination.SUBTITLE, stringResource(R.string.settings_category_subtitle), stringResource(R.string.settings_category_subtitle_sub), Icons.Filled.Subtitles),
        SettingCategory(SettingsDestination.ADVANCED, stringResource(R.string.pref_advanced_title), stringResource(R.string.settings_category_development_sub), Icons.Filled.DeveloperMode),
        SettingCategory(SettingsDestination.ABOUT, stringResource(R.string.settings_category_about), stringResource(R.string.settings_category_about_sub, BuildConfig.VERSION_NAME), Icons.Filled.Info),
    )

    val selectedCategory = categories.find { it.id == selectedId }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MpxTheme.colors.black,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    val topBarTitle = if (showFoldersBlacklist) {
                        stringResource(R.string.pref_folders_title)
                    } else {
                        selectedCategory?.title ?: stringResource(R.string.pref_preferences)
                    }
                    AnimatedContent(
                        targetState = topBarTitle,
                        transitionSpec = { mpxFastFadeTransform() },
                        label = "settingsTopBarTitle",
                    ) { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp),
                            color = MpxTheme.colors.textPrimary,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (showFoldersBlacklist) {
                                showFoldersBlacklist = false
                            } else if (!viewModel.handleBack()) {
                                onNavigateBack()
                            }
                        },
                        modifier = Modifier.mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), tint = MpxTheme.colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MpxTheme.colors.black),
            )
        },
    ) { padding ->
        val density = LocalDensity.current
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val slide24Px = with(density) { 24.dp.roundToPx() }
        val paneState: SettingsPaneState = when {
            isSearching -> SettingsPaneState.Search
            showFoldersBlacklist -> SettingsPaneState.FoldersBlacklist
            selectedCategory == null -> SettingsPaneState.Root
            else -> SettingsPaneState.Category(selectedCategory.id)
        }
        AnimatedContent(
            targetState = paneState,
            contentKey = { state ->
                when (state) {
                    SettingsPaneState.Search -> "search"
                    SettingsPaneState.Root -> "root"
                    SettingsPaneState.FoldersBlacklist -> "folders_blacklist"
                    is SettingsPaneState.Category -> "cat:${state.categoryId}"
                }
            },
            transitionSpec = {
                if (initialState is SettingsPaneState.Search || targetState is SettingsPaneState.Search) {
                    mpxFastFadeTransform()
                } else {
                    val forward = when {
                        targetState is SettingsPaneState.FoldersBlacklist -> true
                        initialState is SettingsPaneState.FoldersBlacklist -> false
                        else -> targetState is SettingsPaneState.Category
                    }
                    mpxDrillTransform(
                        forward = forward,
                        slidePx = slide24Px,
                        isRtl = isRtl,
                    )
                }
            },
            label = "settingsScreenPane",
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) { activePane ->
            when (activePane) {
                SettingsPaneState.Search -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PreferencesSearchScreen(
                            query = settingsSearchQuery,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                            onOpenCategory = { id ->
                                viewModel.setSearching(false)
                                when (id) {
                                    SettingsDestination.ADVANCED_SETTINGS -> onOpenAdvancedSettings?.invoke()
                                    SettingsDestination.APP_ICON_SETTINGS -> onOpenAppIconSettings?.invoke()
                                    SettingsDestination.OVERLAY_SETTINGS ->
                                        onOpenOverlaySettings?.invoke() ?: viewModel.selectCategory(SettingsDestination.PIP)
                                    else -> viewModel.selectCategory(id)
                                }
                            },
                        )
                    }
                }
                SettingsPaneState.Root -> {
                    SettingsCategoryList(
                        categories = categories,
                        onSelectCategory = viewModel::selectCategory,
                        onOpenSearch = { viewModel.setSearching(true) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                SettingsPaneState.FoldersBlacklist -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        FoldersBlacklistScreen(viewModel = viewModel)
                    }
                }
                is SettingsPaneState.Category -> when (activePane.categoryId) {
                    SettingsDestination.LAYOUT -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            PlayerLayoutScreen(viewModel = viewModel)
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
                        ) {
                            item {
                                when (activePane.categoryId) {
                                    SettingsDestination.APPEARANCE -> AppearanceCategorySection(
                                        activeLanguage = activeLanguage,
                                        settings = settings,
                                        onUpdate = ::update,
                                        snackbarHostState = snackbarHostState,
                                        scope = scope,
                                        onOpenAppIconSettings = onOpenAppIconSettings,
                                    )
                                    SettingsDestination.GESTURES -> GesturesCategorySection(
                                        settings = settings,
                                        onUpdate = ::update,
                                    )
                                    SettingsDestination.PIP -> PipCategorySection(
                                        onOpenOverlaySettings = onOpenOverlaySettings,
                                    )
                                    SettingsDestination.TABS -> TabsCategorySection(
                                        settings = settings,
                                        onToggleMainTab = ::toggleMainTab,
                                        onToggleTab = ::toggleMusicTab,
                                    )
                                    SettingsDestination.LIST -> ListCategorySection(
                                        settings = settings,
                                        onUpdate = ::update,
                                        onOpenFoldersBlacklist = { showFoldersBlacklist = true },
                                        usbFolderLauncher = usbFolderLauncher,
                                        onRemoveUsbStorage = ::removeUsbStorage,
                                    )
                                    SettingsDestination.PLAYER -> PlayerCategorySection(
                                        settings = settings,
                                        onUpdate = ::update,
                                        onStopBackgroundPlayback = ::stopBackgroundPlayback,
                                    )
                                    SettingsDestination.MUSIC_PLAYER -> MusicPlayerCategorySection(
                                        settings = settings,
                                        onUpdate = ::update,
                                    )
                                    SettingsDestination.SUBTITLE -> SubtitleCategorySection(
                                        settings = settings,
                                        onUpdate = ::update,
                                    )
                                    SettingsDestination.ADVANCED -> {
                                        val playbackState by playbackCoordinator.playbackState.collectAsState()
                                        AdvancedCategorySection(
                                            settings = settings,
                                            onUpdate = ::update,
                                            onStopBackgroundPlayback = ::stopBackgroundPlayback,
                                            onOpenAdvancedSettings = onOpenAdvancedSettings,
                                            playbackState = playbackState,
                                            cachedDiagnostics = devDiagnostics,
                                            onDiagnosticsLoaded = { devDiagnostics = it },
                                            onLoadRecordCounts = viewModel::loadRecordCounts,
                                            onLoadMediaCounts = viewModel::loadDiagnosticsMediaCounts,
                                            snackbarHostState = snackbarHostState,
                                            scope = scope,
                                        )
                                    }
                                    SettingsDestination.ABOUT -> AboutCategorySection(
                                        viewModel = viewModel,
                                        onOpenAboutBeta = onOpenAboutBeta,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private sealed interface SettingsPaneState {
    data object Search : SettingsPaneState
    data object Root : SettingsPaneState
    data object FoldersBlacklist : SettingsPaneState
    data class Category(val categoryId: String) : SettingsPaneState
}

internal fun shouldNotifyAppearanceChanged(current: AppSettings, next: AppSettings): Boolean =
    next.customAccentHex != current.customAccentHex ||
        next.cornerStyle != current.cornerStyle ||
        next.cardStyle != current.cardStyle ||
        next.bottomDockStyle != current.bottomDockStyle ||
        next.dockSurfaceStyle != current.dockSurfaceStyle ||
        next.playerPillStyle != current.playerPillStyle ||
        next.fontFamily != current.fontFamily ||
        next.uiDensity != current.uiDensity
