package com.mpx.player.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.repository.MediaRepository
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.ui.screens.local.isPathBlacklisted
import com.mpx.player.update.AppUpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Issue #414: manual update check state for About page. */
enum class UpdateCheckStatus { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, FAILED }

/**
 * Migration Phase 2e (Settings follow-up): the settings screens'
 * state, moved out of [SettingsScreen], [OverlaySettingsScreen],
 * [AdvancedSettingsScreen], [FoldersBlacklistScreen],
 * [PlayerLayoutScreen], and [ConfigEditorScreen] so it has one owner
 * and can be tested with fakes. Each destination obtains its own
 * instance with `koinViewModel()` — Settings, Overlay, and Advanced
 * are separate NavHost destinations, so each loads fresh from the
 * repository on entry, exactly as their `remember { load() }` did
 * before.
 *
 * Owns only the testable, non-UI state the screens held before:
 * settings load / reload-on-resume / save, the search query and
 * drill-down navigation state (#158, #303), the music-tab toggle
 * with its one-visible-tab guard, the player-menu layout
 * reorder/hide/show/reset (#158, #201), the folder blacklist
 * add/remove/clear (#158, #300), the pop-up-play position choice
 * with its RememberLast rule (#292), and the diagnostics record
 * counts.
 *
 * Compose-only concerns stay in the screens: dialog visibility,
 * scroll position, the update-check flow (#414), the diagnostics
 * scan itself (file sizes, package info — still loaded in the
 * screen; the MediaStore counts come from
 * [loadDiagnosticsMediaCounts]), the config-folder / export /
 * import launchers (#432, #433), the config-file text editing
 * (#431), and the PiP entry itself
 * (`PipUtils.updatePipParams` / `enterPip`, which need the Activity).
 *
 * What this ViewModel deliberately does NOT own: the language /
 * theme / palette / theme-color callbacks and the decoder-mode
 * application in `SettingsScreen.update()` — those are MainActivity
 * wiring and a PlaybackCoordinator call, and the screen keeps them in
 * its thin `update()` wrapper around [updateSettings]. None of the
 * functions below changes any of those fields, so no callback is
 * lost by going through the ViewModel directly: layout, blacklist,
 * and pop-up-play writes only touch their own fields. Transport and
 * playback-state observation still go through `PlaybackCoordinator`
 * directly from the screens, as in [MeViewModel] — no new playback
 * interface was needed for this step, and the screens take the
 * coordinator as a parameter from MainActivity instead of reaching
 * for it themselves.
 *
 * Dependencies arrive through the constructor, on interfaces only
 * ([AppSettingsRepository], [MediaPersistenceRepository],
 * [MediaRepository]), so a test can pass fakes. Koin resolves all
 * three from the [appModule] singles.
 * No behaviour change: every value below is computed exactly the
 * way the screens computed it before.
 */
class SettingsViewModel(
    private val settingsRepository: AppSettingsRepository,
    private val persistence: MediaPersistenceRepository,
    private val mediaRepository: MediaRepository,
) : ViewModel() {

    // -- Settings ---------------------------------------------------------

    private val _settings = MutableStateFlow(settingsRepository.load())
    /** Current settings; reloaded on resume via [reloadSettings]. */
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    /**
     * Issue #270: reload settings on resume — a change made in a
     * sibling settings destination (Overlay, Advanced, the config
     * editor) must show up here without the screen being recreated.
     */
    fun reloadSettings() {
        _settings.value = settingsRepository.load()
    }

    /** A fresh read straight from the repository, for the places
     * that used to call `load()` at the moment of use instead of
     * trusting the last loaded value (the config editor's
     * load-modify-save, #431). */
    fun loadSettingsNow(): AppSettings = settingsRepository.load()

    /** Persists [settings] and publishes it, replacing the old
     * `settings = updated` + `save(updated)` pair. */
    fun updateSettings(settings: AppSettings, commit: Boolean = false) {
        settingsRepository.save(settings, commit = commit)
        _settings.value = settings
    }

    /**
     * The language the Settings screen displays: MainActivity's
     * [externalLanguage] wins when set, otherwise the persisted
     * setting — the screen's old `currentLanguage.ifBlank {
     * settings.appLanguage }`, same as `MeViewModel.activeLanguage`.
     */
    fun activeLanguage(externalLanguage: String): String =
        externalLanguage.ifBlank { _settings.value.appLanguage }

    // -- Search + drill-down navigation (#158, #303) ----------------------
    //
    // The query lives here, not in PreferencesSearchScreen: opening a
    // result removes the search screen from the composition and
    // discards any state it owns, so a query kept inside it would
    // reset every time a result category is opened. Hoisted here it
    // survives rotation and returning from a category, and resets
    // when Settings itself is left (the ViewModel is scoped to the
    // Settings destination), like the old rememberSaveable state.

    private val _searchQuery = MutableStateFlow("")
    /** The settings-search query, shared with PreferencesSearchScreen. */
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    private val _isSearching = MutableStateFlow(false)
    /** True while the settings search page is open. */
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    fun setSearching(searching: Boolean) {
        _isSearching.value = searching
    }

    private val _selectedCategoryId = MutableStateFlow<String?>(null)
    /** The drilled-down category, null on the root category list. */
    val selectedCategoryId: StateFlow<String?> = _selectedCategoryId.asStateFlow()

    fun selectCategory(categoryId: String) {
        _selectedCategoryId.value = categoryId
    }

    fun clearSelectedCategory() {
        _selectedCategoryId.value = null
    }

    /**
     * System back / TopAppBar back: search closes first, then a
     * drilled-down category returns to the category list (#124); only
     * at the root list does it leave Settings. Returns true when the
     * press was consumed here, false when the caller should navigate
     * back.
     */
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

    // -- Music tabs ---------------------------------------------------------
    //
    // The toggle refuses to disable the last visible tab — the guard
    // lives in AppSettings.withMusicTabToggled, which returns the
    // settings unchanged when the toggle is refused. The screen shows
    // its snackbar when this returns false.

    /** Toggles one music tab; false when the last visible tab may
     * not be turned off. Enabling a tab always succeeds. */
    fun toggleMusicTab(tabId: String, currentVal: Boolean): Boolean {
        val next = _settings.value.withMusicTabToggled(tabId, !currentVal)
        if (next == _settings.value) return false
        updateSettings(next)
        return true
    }

    /** Toggles one bottom-navigation tab; returns false when the last visible tab may not be turned off. */
    fun toggleMainTab(route: String, currentVal: Boolean): Boolean {
        val next = _settings.value.withMainTabToggled(route, !currentVal)
        if (next == _settings.value) return false
        updateSettings(next, commit = true)
        return true
    }

    // -- Player menu layout (#158, #201) ------------------------------------
    //
    // Visible ids in display order, parsed from the two stored
    // comma-separated strings; ids hidden explicitly never resurrect
    // as "missing". Every write keeps the hidden set in sync and
    // commits synchronously (#191, #228), as the screen did before.

    /** Visible Player Menu row ids, in display order. */
    val visibleMenuItems: StateFlow<List<String>> =
        _settings.map { settings ->
            parsePlayerMenuLayout(settings.playerMenuLayout, settings.hiddenPlayerMenuIds)
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            parsePlayerMenuLayout(
                _settings.value.playerMenuLayout,
                _settings.value.hiddenPlayerMenuIds,
            ),
        )

    /** Hidden Player Menu row ids (known ids not in the visible list). */
    val hiddenMenuItems: StateFlow<List<String>> =
        _settings.map { settings ->
            val visible = parsePlayerMenuLayout(
                settings.playerMenuLayout,
                settings.hiddenPlayerMenuIds,
            )
            PLAYER_MENU_IDS.filter { it !in visible }
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            PLAYER_MENU_IDS.filter {
                it !in parsePlayerMenuLayout(
                    _settings.value.playerMenuLayout,
                    _settings.value.hiddenPlayerMenuIds,
                )
            },
        )

    /** Persists [next] as the visible list, with the hidden set kept
     * in sync — every known id not in the list is recorded as
     * explicitly hidden, so the parse never resurrects it. */
    private fun applyVisibleMenuItems(next: List<String>) {
        updateSettings(
            _settings.value.copy(
                playerMenuLayout = next.joinToString(","),
                hiddenPlayerMenuIds = (PLAYER_MENU_IDS - next.toSet()).joinToString(","),
            ),
            commit = true,
        )
    }

    /** Moves one visible row up; a no-op at the top or for an
     * unknown id. */
    fun moveMenuItemUp(id: String) {
        val visible = visibleMenuItems.value.toMutableList()
        val index = visible.indexOf(id)
        if (index <= 0) return
        val moved = visible.removeAt(index)
        visible.add(index - 1, moved)
        applyVisibleMenuItems(visible)
    }

    /** Moves one visible row down; a no-op at the bottom or for an
     * unknown id. */
    fun moveMenuItemDown(id: String) {
        val visible = visibleMenuItems.value.toMutableList()
        val index = visible.indexOf(id)
        if (index < 0 || index >= visible.lastIndex) return
        val moved = visible.removeAt(index)
        visible.add(index + 1, moved)
        applyVisibleMenuItems(visible)
    }

    /** Hides one visible row. */
    fun hideMenuItem(id: String) {
        applyVisibleMenuItems(visibleMenuItems.value - id)
    }

    /** Shows one hidden row again, appended at the end. */
    fun showMenuItem(id: String) {
        applyVisibleMenuItems(visibleMenuItems.value + id)
    }

    /** Restores the default menu order (all rows visible). */
    fun resetMenuLayout() {
        applyVisibleMenuItems(PLAYER_MENU_IDS)
    }

    // -- Player header layout (#540) ----------------------------------------

    /** Visible Player Header item ids, in display order. */
    val visibleHeaderItems: StateFlow<List<String>> =
        _settings.map { settings ->
            parsePlayerHeaderLayout(settings.playerHeaderLayout, settings.hiddenPlayerHeaderIds)
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            parsePlayerHeaderLayout(
                _settings.value.playerHeaderLayout,
                _settings.value.hiddenPlayerHeaderIds,
            ),
        )

    /** Hidden Player Header item ids (known ids not in the visible list). */
    val hiddenHeaderItems: StateFlow<List<String>> =
        _settings.map { settings ->
            val visible = parsePlayerHeaderLayout(
                settings.playerHeaderLayout,
                settings.hiddenPlayerHeaderIds,
            )
            PLAYER_HEADER_IDS.filter { it !in visible }
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            PLAYER_HEADER_IDS.filter {
                it !in parsePlayerHeaderLayout(
                    _settings.value.playerHeaderLayout,
                    _settings.value.hiddenPlayerHeaderIds,
                )
            },
        )

    private fun applyVisibleHeaderItems(next: List<String>) {
        updateSettings(
            _settings.value.copy(
                playerHeaderLayout = next.joinToString(","),
                hiddenPlayerHeaderIds = (PLAYER_HEADER_IDS - next.toSet()).joinToString(","),
            ),
            commit = true,
        )
    }

    /** Moves one visible header item up; a no-op at the top or for an unknown id. */
    fun moveHeaderItemUp(id: String) {
        val visible = visibleHeaderItems.value.toMutableList()
        val index = visible.indexOf(id)
        if (index <= 0) return
        val moved = visible.removeAt(index)
        visible.add(index - 1, moved)
        applyVisibleHeaderItems(visible)
    }

    /** Moves one visible header item down; a no-op at the bottom or for an unknown id. */
    fun moveHeaderItemDown(id: String) {
        val visible = visibleHeaderItems.value.toMutableList()
        val index = visible.indexOf(id)
        if (index < 0 || index >= visible.lastIndex) return
        val moved = visible.removeAt(index)
        visible.add(index + 1, moved)
        applyVisibleHeaderItems(visible)
    }

    /** Hides one visible header item. */
    fun hideHeaderItem(id: String) {
        applyVisibleHeaderItems(visibleHeaderItems.value - id)
    }

    /** Shows one hidden header item again, appended at the end. */
    fun showHeaderItem(id: String) {
        if (id !in PLAYER_HEADER_IDS || id in visibleHeaderItems.value) return
        applyVisibleHeaderItems(visibleHeaderItems.value + id)
    }

    /** Restores the default header order (all items visible). */
    fun resetHeaderLayout() {
        applyVisibleHeaderItems(PLAYER_HEADER_IDS)
    }

    // -- Player transport layout (#540) -------------------------------------

    /** Visible Player Transport button ids, in display order. */
    val visibleTransportButtons: StateFlow<List<String>> =
        _settings.map { settings ->
            parsePlayerTransportLayout(
                settings.playerTransportLayout,
                settings.hiddenPlayerTransportIds,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            parsePlayerTransportLayout(
                _settings.value.playerTransportLayout,
                _settings.value.hiddenPlayerTransportIds,
            ),
        )

    /** Hidden Player Transport button ids (known ids not in the visible list). */
    val hiddenTransportButtons: StateFlow<List<String>> =
        _settings.map { settings ->
            val visible = parsePlayerTransportLayout(
                settings.playerTransportLayout,
                settings.hiddenPlayerTransportIds,
            )
            PLAYER_TRANSPORT_IDS.filter { it !in visible }
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            PLAYER_TRANSPORT_IDS.filter {
                it !in parsePlayerTransportLayout(
                    _settings.value.playerTransportLayout,
                    _settings.value.hiddenPlayerTransportIds,
                )
            },
        )

    private fun applyVisibleTransportButtons(next: List<String>) {
        val normalized = parsePlayerTransportLayout(
            raw = next.joinToString(","),
            hiddenRaw = (PLAYER_TRANSPORT_IDS - next.toSet()).joinToString(","),
        )
        updateSettings(
            _settings.value.copy(
                playerTransportLayout = normalized.joinToString(","),
                hiddenPlayerTransportIds = (PLAYER_TRANSPORT_IDS - normalized.toSet()).joinToString(","),
            ),
            commit = true,
        )
    }

    /** Moves one visible transport button up; a no-op at the top or for an unknown id. */
    fun moveTransportButtonUp(id: String) {
        val visible = visibleTransportButtons.value.toMutableList()
        val index = visible.indexOf(id)
        if (index <= 0) return
        val moved = visible.removeAt(index)
        visible.add(index - 1, moved)
        applyVisibleTransportButtons(visible)
    }

    /** Moves one visible transport button down; a no-op at the bottom or for an unknown id. */
    fun moveTransportButtonDown(id: String) {
        val visible = visibleTransportButtons.value.toMutableList()
        val index = visible.indexOf(id)
        if (index < 0 || index >= visible.lastIndex) return
        val moved = visible.removeAt(index)
        visible.add(index + 1, moved)
        applyVisibleTransportButtons(visible)
    }

    /** Hides one visible transport button; required buttons (Play/Pause) cannot be hidden. */
    fun hideTransportButton(id: String) {
        if (isPlayerTransportButtonRequired(id)) return
        applyVisibleTransportButtons(visibleTransportButtons.value - id)
    }

    /** Shows one hidden transport button again, appended at the end. */
    fun showTransportButton(id: String) {
        if (id !in PLAYER_TRANSPORT_IDS || id in visibleTransportButtons.value) return
        applyVisibleTransportButtons(visibleTransportButtons.value + id)
    }

    /** Restores the default transport order (all buttons visible). */
    fun resetTransportLayout() {
        applyVisibleTransportButtons(PLAYER_TRANSPORT_IDS)
    }

    // -- Playback sheet sections layout -------------------------------------

    /** Visible Playback Sheet section ids, in display order (always >= 1). */
    val visibleSheetSections: StateFlow<List<String>> =
        _settings.map { settings ->
            parsePlaybackSheetSectionsLayout(
                settings.playbackSheetSectionsLayout,
                settings.hiddenPlaybackSheetSectionIds,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            parsePlaybackSheetSectionsLayout(
                _settings.value.playbackSheetSectionsLayout,
                _settings.value.hiddenPlaybackSheetSectionIds,
            ),
        )

    /** Hidden Playback Sheet section ids (known ids not in the visible list). */
    val hiddenSheetSections: StateFlow<List<String>> =
        _settings.map { settings ->
            val visible = parsePlaybackSheetSectionsLayout(
                settings.playbackSheetSectionsLayout,
                settings.hiddenPlaybackSheetSectionIds,
            )
            PLAYBACK_SHEET_SECTION_IDS.filter { it !in visible }
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            PLAYBACK_SHEET_SECTION_IDS.filter {
                it !in parsePlaybackSheetSectionsLayout(
                    _settings.value.playbackSheetSectionsLayout,
                    _settings.value.hiddenPlaybackSheetSectionIds,
                )
            },
        )

    private fun applyVisibleSheetSections(next: List<String>) {
        val normalized = parsePlaybackSheetSectionsLayout(
            raw = next.joinToString(","),
            hiddenRaw = (PLAYBACK_SHEET_SECTION_IDS - next.toSet()).joinToString(","),
        )
        updateSettings(
            _settings.value.copy(
                playbackSheetSectionsLayout = normalized.joinToString(","),
                hiddenPlaybackSheetSectionIds = (PLAYBACK_SHEET_SECTION_IDS - normalized.toSet()).joinToString(","),
            ),
            commit = true,
        )
    }

    /** Moves one visible playback sheet section up; a no-op at the top or for an unknown id. */
    fun moveSheetSectionUp(id: String) {
        val visible = visibleSheetSections.value.toMutableList()
        val index = visible.indexOf(id)
        if (index <= 0) return
        val moved = visible.removeAt(index)
        visible.add(index - 1, moved)
        applyVisibleSheetSections(visible)
    }

    /** Moves one visible playback sheet section down; a no-op at the bottom or for an unknown id. */
    fun moveSheetSectionDown(id: String) {
        val visible = visibleSheetSections.value.toMutableList()
        val index = visible.indexOf(id)
        if (index < 0 || index >= visible.lastIndex) return
        val moved = visible.removeAt(index)
        visible.add(index + 1, moved)
        applyVisibleSheetSections(visible)
    }

    /** Hides one visible playback sheet section; refuses to hide the last remaining section. */
    fun hideSheetSection(id: String) {
        val current = visibleSheetSections.value
        if (current.size <= 1 || id !in current) return
        applyVisibleSheetSections(current - id)
    }

    /** Shows one hidden playback sheet section again, appended at the end. */
    fun showSheetSection(id: String) {
        if (id !in PLAYBACK_SHEET_SECTION_IDS || id in visibleSheetSections.value) return
        applyVisibleSheetSections(visibleSheetSections.value + id)
    }

    /** Restores the default playback sheet section order (all sections visible). */
    fun resetSheetSectionsLayout() {
        applyVisibleSheetSections(PLAYBACK_SHEET_SECTION_IDS)
    }

    // -- Playback sheet quick-action tiles layout ---------------------------

    /** Visible Playback Sheet quick-action tile ids, in display order. */
    val visibleSheetTiles: StateFlow<List<String>> =
        _settings.map { settings ->
            parsePlaybackSheetTilesLayout(
                settings.playbackSheetTilesLayout,
                settings.hiddenPlaybackSheetTileIds,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            parsePlaybackSheetTilesLayout(
                _settings.value.playbackSheetTilesLayout,
                _settings.value.hiddenPlaybackSheetTileIds,
            ),
        )

    /** Hidden Playback Sheet quick-action tile ids (known ids not in the visible list). */
    val hiddenSheetTiles: StateFlow<List<String>> =
        _settings.map { settings ->
            val visible = parsePlaybackSheetTilesLayout(
                settings.playbackSheetTilesLayout,
                settings.hiddenPlaybackSheetTileIds,
            )
            PLAYBACK_SHEET_TILE_IDS.filter { it !in visible }
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            PLAYBACK_SHEET_TILE_IDS.filter {
                it !in parsePlaybackSheetTilesLayout(
                    _settings.value.playbackSheetTilesLayout,
                    _settings.value.hiddenPlaybackSheetTileIds,
                )
            },
        )

    private fun applyVisibleSheetTiles(next: List<String>) {
        updateSettings(
            _settings.value.copy(
                playbackSheetTilesLayout = next.joinToString(","),
                hiddenPlaybackSheetTileIds = (PLAYBACK_SHEET_TILE_IDS - next.toSet()).joinToString(","),
            ),
            commit = true,
        )
    }

    /** Moves one visible playback sheet quick tile up; a no-op at the top or for an unknown id. */
    fun moveSheetTileUp(id: String) {
        val visible = visibleSheetTiles.value.toMutableList()
        val index = visible.indexOf(id)
        if (index <= 0) return
        val moved = visible.removeAt(index)
        visible.add(index - 1, moved)
        applyVisibleSheetTiles(visible)
    }

    /** Moves one visible playback sheet quick tile down; a no-op at the bottom or for an unknown id. */
    fun moveSheetTileDown(id: String) {
        val visible = visibleSheetTiles.value.toMutableList()
        val index = visible.indexOf(id)
        if (index < 0 || index >= visible.lastIndex) return
        val moved = visible.removeAt(index)
        visible.add(index + 1, moved)
        applyVisibleSheetTiles(visible)
    }

    /** Hides one visible playback sheet quick tile. */
    fun hideSheetTile(id: String) {
        applyVisibleSheetTiles(visibleSheetTiles.value - id)
    }

    /** Shows one hidden playback sheet quick tile again, appended at the end. */
    fun showSheetTile(id: String) {
        if (id !in PLAYBACK_SHEET_TILE_IDS || id in visibleSheetTiles.value) return
        applyVisibleSheetTiles(visibleSheetTiles.value + id)
    }

    /** Restores the default playback sheet quick tiles order (all tiles visible). */
    fun resetSheetTilesLayout() {
        applyVisibleSheetTiles(PLAYBACK_SHEET_TILE_IDS)
    }

    // -- Folder blacklist (#158, #300) --------------------------------------
    //
    // Blacklisted folder paths, sorted for display. Writes commit
    // synchronously (#191, #228), as the screen did before.

    /** Blacklisted folder paths, sorted. */
    val blacklistedFolders: StateFlow<List<String>> =
        _settings.map { it.blacklistedFolders.sorted() }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            _settings.value.blacklistedFolders.sorted(),
        )

    /** Adds folders to the blacklist (a set union — already-listed
     * paths stay listed once). */
    fun addBlacklistedFolders(paths: Set<String>) {
        updateSettings(
            _settings.value.copy(
                blacklistedFolders = _settings.value.blacklistedFolders + paths,
            ),
            commit = true,
        )
    }

    /** Removes one folder from the blacklist. */
    fun removeBlacklistedFolder(path: String) {
        updateSettings(
            _settings.value.copy(
                blacklistedFolders = _settings.value.blacklistedFolders - path,
            ),
            commit = true,
        )
    }

    /** Clears the whole blacklist. */
    fun clearBlacklistedFolders() {
        updateSettings(
            _settings.value.copy(blacklistedFolders = emptySet()),
            commit = true,
        )
    }

    /**
     * Scans all media folders for the blacklist add dialog: video
     * and audio folders merged on (path, name) and de-duplicated by
     * path, already-blacklisted paths (and their subfolders, via
     * [isPathBlacklisted]) excluded, sorted by name — exactly the
     * scan the dialog used to run itself against a hand-built
     * repository. Runs on IO: the repository reads MediaStore.
     */
    suspend fun loadBlacklistFolderOptions(
        alreadyBlacklisted: Set<String>,
    ): List<BlacklistFolderOption> = withContext(Dispatchers.IO) {
        (mediaRepository.getMediaFolders(showAllFolders = true).map { it.path to it.name } +
            mediaRepository.getAudioFolders().map { it.path to it.name })
            .distinctBy { it.first }
            .filter { !isPathBlacklisted(it.first, alreadyBlacklisted) }
            .sortedBy { it.second.lowercase() }
            .map { (path, name) -> BlacklistFolderOption(path = path, name = name) }
    }

    // -- Pop-up play position (#292) ----------------------------------------
    //
    // Picking an explicit position also remembers it, so a later
    // RememberLast reuses it. Picking RememberLast itself leaves the
    // last explicit choice untouched.

    /**
     * Sets the pop-up-play position, applying the #292 RememberLast
     * rule, and returns the new settings so the screen can refresh
     * the live PiP params from it.
     */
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

    // -- Diagnostics record counts ------------------------------------------
    //
    // The Development section's record counts, read through the
    // persistence interface instead of opening the Room database
    // directly (`MpxDatabase.getInstance`) from the screen. The
    // counts are the same values the DAO count queries returned:
    // favourites, history rows, playlists, resume positions.

    /** Record counts for the diagnostics section, in the order the
     * section renders them: favourites, history, playlists, resume
     * positions. */
    suspend fun loadRecordCounts(): List<Int> = listOf(
        persistence.getFavourites().size,
        persistence.observeHistoryCount().first(),
        persistence.getPlaylists().size,
        persistence.getAllResumePositions().size,
    )

    // -- Diagnostics MediaStore counts --------------------------------------
    //
    // The Development section's MediaStore counts, read through the
    // media interface instead of a hand-built MediaStoreRepository
    // in the screen. Same reads, same per-call try/catch, same
    // "primary (internal)" fallback for the volumes string.

    /** MediaStore counts for the diagnostics section. */
    suspend fun loadDiagnosticsMediaCounts(
        hasVideoPermission: Boolean,
        hasAudioPermission: Boolean,
    ): DiagnosticsMediaCounts = withContext(Dispatchers.IO) {
        val volumes = try {
            val volNames = mediaRepository.getExternalVolumeNames()
            if (volNames.isNotEmpty()) volNames.joinToString(", ") else "primary (internal)"
        } catch (_: Exception) {
            "primary (internal)"
        }
        var videoFolders = 0
        var videoCount = 0
        var audioTracks = 0
        var audioFolders = 0
        var audioAlbums = 0
        var audioArtists = 0
        var playlists = 0
        if (hasVideoPermission) {
            try {
                val folders = mediaRepository.getMediaFolders(showAllFolders = true)
                videoFolders = folders.size
                videoCount = folders.sumOf { it.videoCount }
            } catch (_: Exception) {}
        }
        if (hasAudioPermission) {
            try {
                audioTracks = mediaRepository.getAudioTracks().size
                audioFolders = mediaRepository.getAudioFolders().size
                audioAlbums = mediaRepository.getAudioAlbums().size
                audioArtists = mediaRepository.getAudioArtists().size
                playlists = mediaRepository.getPlaylists().size
            } catch (_: Exception) {}
        }
        DiagnosticsMediaCounts(
            volumes = volumes,
            videoFolders = videoFolders,
            videoCount = videoCount,
            audioTracks = audioTracks,
            audioFolders = audioFolders,
            audioAlbums = audioAlbums,
            audioArtists = audioArtists,
            playlists = playlists,
        )
    }

    // -- App update check (#414, D-13) ---------------------------------------
    //
    // Hoisted out of the About category LazyColumn item into the ViewModel
    // so in-flight check state and available release information survive
    // scrolling and category switching.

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
        checker: suspend () -> AppUpdateChecker.CheckResult = { AppUpdateChecker.checkForUpdate(includePreReleases = _settings.value.appUpdateIncludeBeta || AppUpdateChecker.isBetaBuild()) },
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

// Issue #300: the blacklist hides audio too, so a folder with only songs
// must be black-listable. Video and audio folders are merged on (path,
// name) and de-duplicated by path — a folder holding both videos and
// songs appears once. Only path/name are shown, so neither folder type's
// extra fields (video counts, sizes) are needed here.
data class BlacklistFolderOption(
    val path: String,
    val name: String,
)

/** MediaStore counts for the Development diagnostics section. */
data class DiagnosticsMediaCounts(
    val volumes: String,
    val videoFolders: Int,
    val videoCount: Int,
    val audioTracks: Int,
    val audioFolders: Int,
    val audioAlbums: Int,
    val audioArtists: Int,
    val playlists: Int,
)
