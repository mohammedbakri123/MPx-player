package com.mpx.player.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.repository.MediaRepository
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.update.AppUpdateChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Issue #414: manual update check state for About page. */
enum class UpdateCheckStatus { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, FAILED }

/**
 * Shared ViewModel for the Settings, Overlay, Advanced, Folders Blacklist,
 * Player Layout, and Config Editor screens.
 */
class SettingsViewModel(
    private val settingsRepository: AppSettingsRepository,
    private val persistence: MediaPersistenceRepository,
    private val mediaRepository: MediaRepository,
) : ViewModel() {

    // -- Settings ---------------------------------------------------------

    private val _settings = MutableStateFlow(settingsRepository.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun reloadSettings() {
        _settings.value = settingsRepository.load()
    }

    fun loadSettingsNow(): AppSettings = settingsRepository.load()

    fun updateSettings(settings: AppSettings, commit: Boolean = false) {
        settingsRepository.save(settings, commit = commit)
        _settings.value = settings
    }

    fun activeLanguage(externalLanguage: String): String =
        externalLanguage.ifBlank { _settings.value.appLanguage }

    // -- Search + drill-down navigation (#158, #303) ----------------------

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    fun setSearching(searching: Boolean) {
        _isSearching.value = searching
    }

    private val _selectedCategoryId = MutableStateFlow<String?>(null)
    val selectedCategoryId: StateFlow<String?> = _selectedCategoryId.asStateFlow()

    fun selectCategory(categoryId: String) {
        _selectedCategoryId.value = categoryId
    }

    fun clearSelectedCategory() {
        _selectedCategoryId.value = null
    }

    fun handleBack(): Boolean {
        if (_isSearching.value) {
            _isSearching.value = false
            return true
        }
        if (_selectedCategoryId.value != null) {
            _selectedCategoryId.value = null
            return true
        }
        return false
    }

    // -- Music & bottom navigation tabs -----------------------------------

    fun toggleMusicTab(tabId: String, currentVal: Boolean): Boolean {
        val next = _settings.value.withMusicTabToggled(tabId, !currentVal)
        if (next == _settings.value) return false
        updateSettings(next)
        return true
    }

    fun toggleMainTab(route: String, currentVal: Boolean): Boolean {
        val next = _settings.value.withMainTabToggled(route, !currentVal)
        if (next == _settings.value) return false
        updateSettings(next, commit = true)
        return true
    }

    // -- Customizable player layouts (#158, #201, #540) --------------------

    private fun layoutController(
        allIds: List<String>,
        parse: (raw: String, hiddenRaw: String) -> List<String>,
        readRaw: (AppSettings) -> Pair<String, String>,
        writeRaw: (AppSettings, visibleRaw: String, hiddenRaw: String) -> AppSettings,
        canHide: (currentVisible: List<String>, id: String) -> Boolean = { _, _ -> true },
        guardShowMembership: Boolean = true,
        normalizeBeforeSave: Boolean = false,
    ): SettingsLayoutController = SettingsLayoutController(
        allIds = allIds,
        parse = parse,
        readRaw = readRaw,
        writeRaw = writeRaw,
        canHide = canHide,
        guardShowMembership = guardShowMembership,
        normalizeBeforeSave = normalizeBeforeSave,
        settingsFlow = _settings,
        scope = viewModelScope,
        currentSettings = { _settings.value },
        saveSettings = { updated -> updateSettings(updated, commit = true) },
    )

    private val menuLayout = layoutController(
        allIds = PLAYER_MENU_IDS,
        parse = ::parsePlayerMenuLayout,
        readRaw = { it.playerMenuLayout to it.hiddenPlayerMenuIds },
        writeRaw = { s, v, h -> s.copy(playerMenuLayout = v, hiddenPlayerMenuIds = h) },
        guardShowMembership = false,
    )

    val visibleMenuItems: StateFlow<List<String>> = menuLayout.visibleItems
    val hiddenMenuItems: StateFlow<List<String>> = menuLayout.hiddenItems
    fun moveMenuItemUp(id: String) = menuLayout.moveUp(id)
    fun moveMenuItemDown(id: String) = menuLayout.moveDown(id)
    fun hideMenuItem(id: String) = menuLayout.hide(id)
    fun showMenuItem(id: String) = menuLayout.show(id)
    fun resetMenuLayout() = menuLayout.reset()

    private val headerLayout = layoutController(
        allIds = PLAYER_HEADER_IDS,
        parse = ::parsePlayerHeaderLayout,
        readRaw = { it.playerHeaderLayout to it.hiddenPlayerHeaderIds },
        writeRaw = { s, v, h -> s.copy(playerHeaderLayout = v, hiddenPlayerHeaderIds = h) },
    )

    val visibleHeaderItems: StateFlow<List<String>> = headerLayout.visibleItems
    val hiddenHeaderItems: StateFlow<List<String>> = headerLayout.hiddenItems
    fun moveHeaderItemUp(id: String) = headerLayout.moveUp(id)
    fun moveHeaderItemDown(id: String) = headerLayout.moveDown(id)
    fun hideHeaderItem(id: String) = headerLayout.hide(id)
    fun showHeaderItem(id: String) = headerLayout.show(id)
    fun resetHeaderLayout() = headerLayout.reset()

    private val transportLayout = layoutController(
        allIds = PLAYER_TRANSPORT_IDS,
        parse = ::parsePlayerTransportLayout,
        readRaw = { it.playerTransportLayout to it.hiddenPlayerTransportIds },
        writeRaw = { s, v, h -> s.copy(playerTransportLayout = v, hiddenPlayerTransportIds = h) },
        canHide = { _, id -> !isPlayerTransportButtonRequired(id) },
        normalizeBeforeSave = true,
    )

    val visibleTransportButtons: StateFlow<List<String>> = transportLayout.visibleItems
    val hiddenTransportButtons: StateFlow<List<String>> = transportLayout.hiddenItems
    fun moveTransportButtonUp(id: String) = transportLayout.moveUp(id)
    fun moveTransportButtonDown(id: String) = transportLayout.moveDown(id)
    fun hideTransportButton(id: String) = transportLayout.hide(id)
    fun showTransportButton(id: String) = transportLayout.show(id)
    fun resetTransportLayout() = transportLayout.reset()

    private val sheetSectionsLayout = layoutController(
        allIds = PLAYBACK_SHEET_SECTION_IDS,
        parse = ::parsePlaybackSheetSectionsLayout,
        readRaw = { it.playbackSheetSectionsLayout to it.hiddenPlaybackSheetSectionIds },
        writeRaw = { s, v, h -> s.copy(playbackSheetSectionsLayout = v, hiddenPlaybackSheetSectionIds = h) },
        canHide = { current, id -> current.size > 1 && id in current },
        normalizeBeforeSave = true,
    )

    val visibleSheetSections: StateFlow<List<String>> = sheetSectionsLayout.visibleItems
    val hiddenSheetSections: StateFlow<List<String>> = sheetSectionsLayout.hiddenItems
    fun moveSheetSectionUp(id: String) = sheetSectionsLayout.moveUp(id)
    fun moveSheetSectionDown(id: String) = sheetSectionsLayout.moveDown(id)
    fun hideSheetSection(id: String) = sheetSectionsLayout.hide(id)
    fun showSheetSection(id: String) = sheetSectionsLayout.show(id)
    fun resetSheetSectionsLayout() = sheetSectionsLayout.reset()

    private val sheetTilesLayout = layoutController(
        allIds = PLAYBACK_SHEET_TILE_IDS,
        parse = ::parsePlaybackSheetTilesLayout,
        readRaw = { it.playbackSheetTilesLayout to it.hiddenPlaybackSheetTileIds },
        writeRaw = { s, v, h -> s.copy(playbackSheetTilesLayout = v, hiddenPlaybackSheetTileIds = h) },
    )

    val visibleSheetTiles: StateFlow<List<String>> = sheetTilesLayout.visibleItems
    val hiddenSheetTiles: StateFlow<List<String>> = sheetTilesLayout.hiddenItems
    fun moveSheetTileUp(id: String) = sheetTilesLayout.moveUp(id)
    fun moveSheetTileDown(id: String) = sheetTilesLayout.moveDown(id)
    fun hideSheetTile(id: String) = sheetTilesLayout.hide(id)
    fun showSheetTile(id: String) = sheetTilesLayout.show(id)
    fun resetSheetTilesLayout() = sheetTilesLayout.reset()

    // -- Folder blacklist (#158, #300) ------------------------------------

    val blacklistedFolders: StateFlow<List<String>> =
        _settings.map { it.blacklistedFolders.sorted() }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            _settings.value.blacklistedFolders.sorted(),
        )

    fun addBlacklistedFolders(paths: Set<String>) {
        updateSettings(
            _settings.value.copy(blacklistedFolders = _settings.value.blacklistedFolders + paths),
            commit = true,
        )
    }

    fun removeBlacklistedFolder(path: String) {
        updateSettings(
            _settings.value.copy(blacklistedFolders = _settings.value.blacklistedFolders - path),
            commit = true,
        )
    }

    fun clearBlacklistedFolders() {
        updateSettings(_settings.value.copy(blacklistedFolders = emptySet()), commit = true)
    }

    suspend fun loadBlacklistFolderOptions(
        alreadyBlacklisted: Set<String>,
    ): List<BlacklistFolderOption> = fetchBlacklistFolderOptions(mediaRepository, alreadyBlacklisted)

    // -- Pop-up play position (#292) --------------------------------------

    fun updatePopupPlayPosition(key: String): AppSettings {
        val next = _settings.value.copy(
            popupPlayPosition = key,
            lastPopupPlayPosition =
                if (key != "RememberLast") key
                else _settings.value.lastPopupPlayPosition,
        )
        updateSettings(next)
        return next
    }

    // -- Diagnostics ------------------------------------------------------

    suspend fun loadRecordCounts(): List<Int> = fetchDiagnosticsRecordCounts(persistence)

    suspend fun loadDiagnosticsMediaCounts(
        hasVideoPermission: Boolean,
        hasAudioPermission: Boolean,
    ): DiagnosticsMediaCounts =
        fetchDiagnosticsMediaCounts(mediaRepository, hasVideoPermission, hasAudioPermission)

    // -- App update check (#414, D-13) ------------------------------------

    private val _updateStatus = MutableStateFlow(UpdateCheckStatus.IDLE)
    val updateStatus: StateFlow<UpdateCheckStatus> = _updateStatus.asStateFlow()

    private val _availableRelease = MutableStateFlow<AppUpdateChecker.Release?>(null)
    val availableRelease: StateFlow<AppUpdateChecker.Release?> = _availableRelease.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    fun dismissUpdateDialog() {
        _showUpdateDialog.value = false
    }

    fun showUpdateDialog() {
        if (_availableRelease.value != null) {
            _showUpdateDialog.value = true
        }
    }

    fun checkForUpdate(
        checker: suspend () -> AppUpdateChecker.CheckResult = {
            AppUpdateChecker.checkForUpdate(
                includePreReleases = _settings.value.appUpdateIncludeBeta || AppUpdateChecker.isBetaBuild(),
            )
        },
        onResult: ((AppUpdateChecker.CheckResult) -> Unit)? = null,
    ) {
        if (_updateStatus.value == UpdateCheckStatus.CHECKING) return
        _updateStatus.value = UpdateCheckStatus.CHECKING
        viewModelScope.launch {
            val result = checker()
            when (result) {
                is AppUpdateChecker.CheckResult.UpToDate -> {
                    _updateStatus.value = UpdateCheckStatus.UP_TO_DATE
                }
                is AppUpdateChecker.CheckResult.Available -> {
                    _availableRelease.value = result.release
                    _updateStatus.value = UpdateCheckStatus.AVAILABLE
                    _showUpdateDialog.value = true
                }
                AppUpdateChecker.CheckResult.Failed -> {
                    _updateStatus.value = UpdateCheckStatus.FAILED
                }
            }
            onResult?.invoke(result)
        }
    }
}
