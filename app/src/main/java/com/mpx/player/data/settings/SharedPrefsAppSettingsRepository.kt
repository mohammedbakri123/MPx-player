package com.mpx.player.data.settings

import android.content.Context
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.GestureSliderSize
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.domain.settings.DEFAULT_PLAYER_HEADER_LAYOUT
import com.mpx.player.domain.settings.DEFAULT_PLAYER_MENU_LAYOUT
import com.mpx.player.domain.settings.DEFAULT_PLAYER_TRANSPORT_LAYOUT
import com.mpx.player.domain.settings.DEFAULT_BOTTOM_LEFT_SLOTS
import com.mpx.player.domain.settings.DEFAULT_BOTTOM_RIGHT_SLOTS
import com.mpx.player.domain.settings.DEFAULT_DROPDOWN_MAIN_ITEMS
import com.mpx.player.domain.settings.migrateLegacyDropdownMainItems
import com.mpx.player.domain.settings.PlayerControlsBackdrop
import com.mpx.player.domain.settings.PlayerMenuPosition
import com.mpx.player.domain.settings.PlayerSeekBarPosition
import com.mpx.player.domain.settings.TransportClusterAlignment
import com.mpx.player.domain.settings.TransportClusterStyle
import com.mpx.player.domain.settings.DEFAULT_MPV_CONF
import com.mpx.player.domain.settings.DEFAULT_MUSIC_EQ_BANDS
import com.mpx.player.domain.settings.MusicEqPreset
import com.mpx.player.domain.settings.MusicVisualizerSize
import com.mpx.player.domain.settings.MusicVisualizerStyle
import com.mpx.player.domain.settings.ReplayGainMode

/**
 * SharedPreferences implementation. Simple, real persistence with no
 * database dependency, so it does not conflict with the Room worktree.
 */
class SharedPrefsAppSettingsRepository(context: Context) : AppSettingsRepository {
    companion object {
        /** SharedPreferences file name — SettingsBackup (#433) reads/writes the same file. */
        const val PREFS_NAME = "mpx_settings"
        private const val KEY_DROPDOWN_MUSIC_SETTINGS_MIGRATED = "player_dropdown_music_settings_migrated"
    }

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): AppSettings {
        var tracks = prefs.getBoolean("show_music_tracks_tab", true)
        val playlists = prefs.getBoolean("show_music_playlists_tab", true)
        val albums = prefs.getBoolean("show_music_albums_tab", true)
        val artists = prefs.getBoolean("show_music_artists_tab", true)
        val folders = prefs.getBoolean("show_music_folders_tab", true)

        // Honest fallback: at least one tab must always be kept visible
        if (!tracks && !playlists && !albums && !artists && !folders) {
            tracks = true
        }

        // Home ("local") always stays visible because it holds Settings; coerce legacy false values.
        val localTab = true
        val musicTab = prefs.getBoolean("show_music_tab", true)
        val networkTab = prefs.getBoolean("show_network_tab", true)
        val meTab = prefs.getBoolean("show_me_tab", true)

        val rawDropdownMainItems = prefs.getString("player_dropdown_main_items", DEFAULT_DROPDOWN_MAIN_ITEMS)
            ?: DEFAULT_DROPDOWN_MAIN_ITEMS
        val dropdownMigrated = prefs.getBoolean(KEY_DROPDOWN_MUSIC_SETTINGS_MIGRATED, false)
        val migratedDropdownMainItems = migrateLegacyDropdownMainItems(
            raw = rawDropdownMainItems,
            alreadyMigrated = dropdownMigrated,
        )

        val settings = AppSettings(

        showHiddenFiles = prefs.getBoolean("show_hidden_files", false),
        showThumbnails = prefs.getBoolean("show_thumbnails", true),
        resumePlayback = prefs.getBoolean("resume_playback", true),
        defaultPlaybackSpeed = prefs.getFloat("default_playback_speed", 1.0f),
        backgroundPlay = if (prefs.contains("background_play")) {
            prefs.getBoolean("background_play", false)
        } else {
            prefs.getBoolean("backgroundPlay", false)
        },
        gesturesEnabled = prefs.getBoolean("gestures_enabled", true),
        playerTutorialSeen = prefs.getBoolean("player_tutorial_seen", false),
        decoderMode = prefs.getString("decoder_mode", "HW") ?: "HW",
        subtitleSize = prefs.getString("subtitle_size", "Normal") ?: "Normal",
        subtitleStyle = prefs.getString("subtitle_style", "White") ?: "White",
        subtitleTypeface = prefs.getString("subtitle_typeface", "Default") ?: "Default",
        subtitleTextColor = prefs.getString("subtitle_text_color", "Preset") ?: "Preset",
        subtitleBackgroundColor = prefs.getString("subtitle_bg_color", "Transparent") ?: "Transparent",
        subtitleBorderColor = prefs.getString("subtitle_border_color", "Black") ?: "Black",
        subtitleBorderThickness = prefs.getString("subtitle_border_thickness", "Medium") ?: "Medium",
        subtitleBold = prefs.getBoolean("subtitle_bold", true),
        subtitleShadow = prefs.getBoolean("subtitle_shadow", false),
        subtitleAlignment = prefs.getString("subtitle_alignment", "Bottom") ?: "Bottom",
        subtitleBottomPadding = prefs.getString("subtitle_bottom_padding", "Medium") ?: "Medium",
        subtitleScale = prefs.getString("subtitle_scale", "100") ?: "100",
        subtitleAssOverride = prefs.getString("subtitle_ass_override", "Default") ?: "Default",
        subtitleDelayMs = prefs.getInt("subtitle_delay_ms", 0),
        subtitleSpeed = prefs.getFloat("subtitle_speed", 1.0f),
        audioDelayMs = prefs.getInt("audio_delay_ms", 0),
        preferredAudioLanguage = prefs.getString("preferred_audio_language", "") ?: "",
        preferredSubtitleLanguage = prefs.getString("preferred_subtitle_language", "") ?: "",
        videoZoom = prefs.getFloat("video_zoom", 1.0f),
        // #139: legacy stored values Midnight/Dark/Classic all mean the
        // true-black theme, now called Dark; unknown values follow System.
        appTheme = when (prefs.getString("app_theme", "System")) {
            "Light" -> "Light"
            "Dark", "Midnight", "Classic" -> "Dark"
            else -> "System"
        },
        colorPalette = prefs.getString("color_palette", "Mono") ?: "Mono",
        // #374: one theme color. New installs read "theme_color";
        // existing installs fall back to the legacy "dark_surface"
        // key, so the user's color survives the update. The old
        // "light_surface" key is ignored from here on.
        themeColor = prefs.getString("theme_color", null)
            ?: prefs.getString("dark_surface", "TrueBlack") ?: "TrueBlack",
        customAccentHex = prefs.getString("custom_accent_hex", "#3B82F6") ?: "#3B82F6",
        cornerStyle = prefs.getString("corner_style", "Balanced") ?: "Balanced",
        cardStyle = prefs.getString("card_style", "Outlined") ?: "Outlined",
        bottomDockStyle = prefs.getString("bottom_dock_style", "Floating") ?: "Floating",
        dockSurfaceStyle = prefs.getString("dock_surface_style", "Solid") ?: "Solid",
        playerPillStyle = prefs.getString("player_pill_style", "Minimal") ?: "Minimal",
        showContinueWatching = prefs.getBoolean("show_continue_watching", true),
        dimWatchedVideos = prefs.getBoolean("dim_watched_videos", true),
        markNewVideos = prefs.getBoolean("mark_new_videos", true),
        fontFamily = prefs.getString("font_family", "System") ?: "System",
        uiDensity = prefs.getString("ui_density", "Default") ?: "Default",
        popupPlayEnabled = prefs.getBoolean("popup_play_enabled", true),
        popupPlayControls = prefs.getString("popup_play_controls", "PrevNext") ?: "PrevNext",
        popupPlaySize = prefs.getString("popup_play_size", "Medium") ?: "Medium",
        popupPlayPosition = prefs.getString("popup_play_position", "BottomRight") ?: "BottomRight",
        // Issue #292: only an explicit position is a valid "last" —
        // a stale/corrupt value (including "RememberLast" itself)
        // falls back to BottomRight.
        lastPopupPlayPosition = prefs.getString("last_popup_play_position", "BottomRight")
            ?.takeIf { it in setOf("TopLeft", "TopRight", "BottomLeft", "BottomRight", "Center") }
            ?: "BottomRight",
        appLanguage = prefs.getString("app_language", "system") ?: "system",
        showAllFolders = prefs.getBoolean("show_all_folders", false),
        localViewMode = prefs.getString("local_view_mode", "LIST") ?: "LIST",
        localTreeMode = prefs.getBoolean("local_tree_mode", false),
        folderGridColumns = prefs.getInt("folder_grid_columns", 2),
        videoGridColumns = prefs.getInt("video_grid_columns", 2),
        thumbnailSize = prefs.getString("thumbnail_size", "Medium") ?: "Medium",
        showFullName = prefs.getBoolean("show_full_name", false),
        separateViewLayout = prefs.getBoolean("separate_view_layout", true),
        musicViewMode = prefs.getString("music_view_mode", "LIST") ?: "LIST",
        musicPrimarySortField = prefs.getString("music_primary_sort_field", "NAME") ?: "NAME",
        fileView = prefs.getBoolean("file_view", false),
        autoScreenRotation = prefs.getBoolean("auto_screen_rotation", true),
        screenOrientation = prefs.getString("screen_orientation", "auto") ?: "auto",
        primarySortField = prefs.getString("primary_sort_field", "DATE") ?: "DATE",
        secondarySortField = prefs.getString("secondary_sort_field", "NAME") ?: "NAME",
        folderPrimarySortField = prefs.getString("folder_primary_sort_field", "DATE") ?: "DATE",
        folderSecondarySortField = prefs.getString("folder_secondary_sort_field", "NAME") ?: "NAME",
        sortReverse = prefs.getBoolean("sort_reverse", false),
        sortSecondaryReverse = prefs.getBoolean("sort_secondary_reverse", false),
        sortNumeric = prefs.getBoolean("sort_numeric", true),
        sortCaseSensitive = prefs.getBoolean("sort_case_sensitive", false),
        sortIgnoreExtension = prefs.getBoolean("sort_ignore_extension", true),
        showFieldSize = prefs.getBoolean("show_field_size", true),
        showFieldDate = prefs.getBoolean("show_field_date", false),
        showFieldDuration = prefs.getBoolean("show_field_duration", true),
        showFieldLocation = prefs.getBoolean("show_field_location", true),
        showFieldCount = prefs.getBoolean("show_field_count", true),
        showMusicTracksTab = tracks,
            showMusicPlaylistsTab = playlists,
            showMusicAlbumsTab = albums,
            showMusicArtistsTab = artists,
            showMusicFoldersTab = folders,
            showLocalTab = localTab,
            showMusicTab = musicTab,
            showNetworkTab = networkTab,
            showMeTab = meTab,
        lastTabRoute = prefs.getString("last_tab_route", "local") ?: "local",
            blacklistedFolders = prefs.getStringSet("blacklisted_folders", emptySet())?.toSet() ?: emptySet(),
            playerMenuLayout = prefs.getString("player_menu_layout", DEFAULT_PLAYER_MENU_LAYOUT) ?: DEFAULT_PLAYER_MENU_LAYOUT,
            hiddenPlayerMenuIds = prefs.getString("player_menu_layout_hidden", "") ?: "",
            playerHeaderLayout = prefs.getString("player_header_layout", DEFAULT_PLAYER_HEADER_LAYOUT) ?: DEFAULT_PLAYER_HEADER_LAYOUT,
            hiddenPlayerHeaderIds = prefs.getString("player_header_layout_hidden", "") ?: "",
            playerTransportLayout = prefs.getString("player_transport_layout", DEFAULT_PLAYER_TRANSPORT_LAYOUT) ?: DEFAULT_PLAYER_TRANSPORT_LAYOUT,
            hiddenPlayerTransportIds = prefs.getString("player_transport_layout_hidden", "") ?: "",
            doubleTapSeekSeconds = prefs.getInt("double_tap_seek_seconds", 10),
            holdForMultipleSpeed = prefs.getFloat("hold_for_multiple_speed", 2.0f),
            // USB OTG (SAF tree root picked in Settings > List).
            usbStorageUri = prefs.getString("usb_storage_uri", "") ?: "",
            // Issue #430-433: Advanced settings (mpvEx parity).
            mpvConfStorageUri = prefs.getString("mpv_conf_storage_uri", "") ?: "",
            mpvConf = if (prefs.contains("mpv_conf")) (prefs.getString("mpv_conf", "") ?: "") else DEFAULT_MPV_CONF,
            inputConf = prefs.getString("input_conf", "") ?: "",
            enableLuaScripts = prefs.getBoolean("enable_lua_scripts", true),
            appUpdateAutoCheck = prefs.getBoolean("app_update_auto_check", true),
            appUpdateIncludeBeta = prefs.getBoolean("app_update_include_beta", false),
            skippedUpdateTag = prefs.getString("skipped_update_tag", "") ?: "",
            showPlayerStripMenu = prefs.getBoolean("show_player_strip_menu", false),
            minimalPlayerUi = prefs.getBoolean("minimal_player_ui", false),
            hidePlayerControlsBackground = prefs.getBoolean("hide_player_controls_background", false),
            volumeBoostEnabled = prefs.getBoolean("volume_boost_enabled", true),
            audioPitchCorrection = prefs.getBoolean("audio_pitch_correction", true),
            replayGainMode = ReplayGainMode.fromId(prefs.getString("replay_gain_mode", ReplayGainMode.OFF.id)).id,
            rememberBrightness = prefs.getBoolean("remember_brightness", true),
            savedBrightness = prefs.getFloat("saved_brightness", -1f),
            swapVolumeBrightness = prefs.getBoolean("swap_volume_brightness", false),
            gestureSliderSize = GestureSliderSize.fromId(
                prefs.getString("gesture_slider_size", GestureSliderSize.SMALL.id),
            ).id,
            doubleBackToUnlock = prefs.getBoolean("double_back_to_unlock", true),
            videoBrightness = prefs.getInt("video_brightness", 0).coerceIn(-100, 100),
            videoContrast = prefs.getInt("video_contrast", 0).coerceIn(-100, 100),
            videoSaturation = prefs.getInt("video_saturation", 0).coerceIn(-100, 100),
            videoGamma = prefs.getInt("video_gamma", 0).coerceIn(-100, 100),
            videoDeband = prefs.getBoolean("video_deband", false),
            hdrToneMapping = prefs.getString("hdr_tone_mapping", "auto") ?: "auto",
            videoMirror = prefs.getBoolean("video_mirror", false),
            videoFlipVertical = prefs.getBoolean("video_flip_vertical", false),
            matchDisplayRefreshRate = prefs.getBoolean("match_display_refresh_rate", false),
            ambientModeEnabled = prefs.getBoolean("ambient_mode_enabled", false),
            seekBarStyle = prefs.getString("seek_bar_style", "Thick") ?: "Thick",
            seekBarThumbStyle = prefs.getString("seek_bar_thumb_style", "Pill") ?: "Pill",
            seekBarThickness = prefs.getString("seek_bar_thickness", "Medium") ?: "Medium",
            playerMenuPosition = prefs.getString("player_menu_position", PlayerMenuPosition.TOP_RIGHT.id) ?: PlayerMenuPosition.TOP_RIGHT.id,
            transportClusterStyle = prefs.getString("transport_cluster_style", TransportClusterStyle.FLOATING_PILL.id) ?: TransportClusterStyle.FLOATING_PILL.id,
            transportClusterAlignment = prefs.getString("transport_cluster_alignment", TransportClusterAlignment.CENTER.id) ?: TransportClusterAlignment.CENTER.id,
            playerBottomLeftSlots = prefs.getString("player_bottom_left_slots", DEFAULT_BOTTOM_LEFT_SLOTS) ?: DEFAULT_BOTTOM_LEFT_SLOTS,
            playerBottomRightSlots = prefs.getString("player_bottom_right_slots", DEFAULT_BOTTOM_RIGHT_SLOTS) ?: DEFAULT_BOTTOM_RIGHT_SLOTS,
            playerDropdownMainItems = migratedDropdownMainItems,
            playerDropdownShowMore = prefs.getBoolean("player_dropdown_show_more", true),
            playerSeekBarPosition = prefs.getString("player_seek_bar_position", PlayerSeekBarPosition.ABOVE_CONTROLS.id) ?: PlayerSeekBarPosition.ABOVE_CONTROLS.id,
            playerControlsBackdrop = prefs.getString("player_controls_backdrop", PlayerControlsBackdrop.MINIMAL.id) ?: PlayerControlsBackdrop.MINIMAL.id,
            controlsAutoHideSeconds = prefs.getInt("controls_auto_hide_seconds", 3),
            musicShowVisualizer = prefs.getBoolean("music_show_visualizer", true),
            musicVisualizerStyle = prefs.getString("music_visualizer_style", MusicVisualizerStyle.BLOB.id) ?: MusicVisualizerStyle.BLOB.id,
            musicVisualizerSize = prefs.getString("music_visualizer_size", MusicVisualizerSize.SMALL.id) ?: MusicVisualizerSize.SMALL.id,
            musicLiveLyricStrip = prefs.getBoolean("music_live_lyric_strip", true),
            musicVolumeSlider = prefs.getBoolean("music_volume_slider", false),
            musicWavySeekBar = prefs.getBoolean("music_wavy_seekbar", true),
            musicSeekBarStyle = prefs.getString("music_seek_bar_style", "Thick") ?: "Thick",
            musicSeekBarThickness = prefs.getString("music_seek_bar_thickness", "Thick") ?: "Thick",
            musicEqEnabled = prefs.getBoolean("music_eq_enabled", false),
            musicEqPreset = prefs.getString("music_eq_preset", MusicEqPreset.FLAT.id) ?: MusicEqPreset.FLAT.id,
            musicEqBands = prefs.getString("music_eq_bands", DEFAULT_MUSIC_EQ_BANDS) ?: DEFAULT_MUSIC_EQ_BANDS,
            musicPlaySingleFile = prefs.getBoolean("music_play_single_file", false),
            showAudioWithVideo = prefs.getBoolean("show_audio_with_video", false),
        )

        // One-time migration for users on the legacy 6-item dropdown default
        // (before `music_settings` existed), marked so subsequent deselections stick.
        if (!dropdownMigrated) {
            val editor = prefs.edit()
                .putBoolean(KEY_DROPDOWN_MUSIC_SETTINGS_MIGRATED, true)
            if (migratedDropdownMainItems != rawDropdownMainItems) {
                editor.putString("player_dropdown_main_items", migratedDropdownMainItems)
            }
            editor.apply()
        }

        // Issue #257: one-time migration of the legacy "sensor"
        // rotation value. Old builds persisted screenOrientation =
        // "sensor" (meaning Auto); the current UI never writes it, the
        // player treats it as Auto, but Settings' auto-rotation toggle
        // reads only autoScreenRotation — false for a legacy value — so
        // Settings showed auto-rotation OFF while the player was in
        // sensor mode. Normalize to the canonical Auto representation
        // (autoScreenRotation = true, screenOrientation = "auto") and
        // persist it, so the stale value is gone for good. apply(), not
        // commit(): load() runs on the main thread inside compositions,
        // and the write is idempotent — after it the stored value is
        // "auto" and this branch never runs again. save() never calls
        // load(), and nothing listens for preference changes, so no
        // loop is possible.
        if (settings.screenOrientation.equals("sensor", ignoreCase = true)) {
            val migrated = settings.copy(
                autoScreenRotation = true,
                screenOrientation = "auto",
            )
            save(migrated, commit = false)
            return migrated
        }
        return settings
    }

    // The commit default lives on the interface only: Kotlin forbids
    // defaults on an overriding function, and MainActivity holds this
    // repo as the concrete type, so its one-arg call passes commit
    // explicitly (see MainActivity language change).
    override fun save(settings: AppSettings, commit: Boolean) {
        val editor = prefs.edit()
            .putBoolean("show_hidden_files", settings.showHiddenFiles)
            .putBoolean("show_thumbnails", settings.showThumbnails)
            .putBoolean("resume_playback", settings.resumePlayback)
            .putFloat("default_playback_speed", settings.defaultPlaybackSpeed)
            .putBoolean("backgroundPlay", settings.backgroundPlay)
            .putBoolean("background_play", settings.backgroundPlay)
            .putBoolean("gestures_enabled", settings.gesturesEnabled)
            .putBoolean("player_tutorial_seen", settings.playerTutorialSeen)
            .putString("decoder_mode", settings.decoderMode)
            .putString("subtitle_size", settings.subtitleSize)
            .putString("subtitle_style", settings.subtitleStyle)
            .putString("subtitle_typeface", settings.subtitleTypeface)
            .putString("subtitle_text_color", settings.subtitleTextColor)
            .putString("subtitle_bg_color", settings.subtitleBackgroundColor)
            .putString("subtitle_border_color", settings.subtitleBorderColor)
            .putString("subtitle_border_thickness", settings.subtitleBorderThickness)
            .putBoolean("subtitle_bold", settings.subtitleBold)
            .putBoolean("subtitle_shadow", settings.subtitleShadow)
            .putString("subtitle_alignment", settings.subtitleAlignment)
            .putString("subtitle_bottom_padding", settings.subtitleBottomPadding)
            .putString("subtitle_scale", settings.subtitleScale)
            .putString("subtitle_ass_override", settings.subtitleAssOverride)
            .putInt("subtitle_delay_ms", settings.subtitleDelayMs)
            .putFloat("subtitle_speed", settings.subtitleSpeed)
            .putInt("audio_delay_ms", settings.audioDelayMs)
            .putString("preferred_audio_language", settings.preferredAudioLanguage)
            .putString("preferred_subtitle_language", settings.preferredSubtitleLanguage)
            .putFloat("video_zoom", settings.videoZoom)
            .putString("app_theme", settings.appTheme)
            .putString("color_palette", settings.colorPalette)
            .putString("theme_color", settings.themeColor)
            .putString("custom_accent_hex", settings.customAccentHex)
            .putString("corner_style", settings.cornerStyle)
            .putString("card_style", settings.cardStyle)
            .putString("bottom_dock_style", settings.bottomDockStyle)
            .putString("dock_surface_style", settings.dockSurfaceStyle)
            .putString("player_pill_style", settings.playerPillStyle)
            .putBoolean("show_continue_watching", settings.showContinueWatching)
            .putBoolean("dim_watched_videos", settings.dimWatchedVideos)
            .putBoolean("mark_new_videos", settings.markNewVideos)
            .putString("font_family", settings.fontFamily)
            .putString("ui_density", settings.uiDensity)
            .putBoolean("popup_play_enabled", settings.popupPlayEnabled)
            .putString("popup_play_controls", settings.popupPlayControls)
            .putString("popup_play_size", settings.popupPlaySize)
            .putString("popup_play_position", settings.popupPlayPosition)
            .putString("last_popup_play_position", settings.lastPopupPlayPosition)
            .putString("app_language", settings.appLanguage)
            .putBoolean("show_all_folders", settings.showAllFolders)
            .putString("local_view_mode", settings.localViewMode)
            .putBoolean("local_tree_mode", settings.localTreeMode)
            .putInt("folder_grid_columns", settings.folderGridColumns)
            .putInt("video_grid_columns", settings.videoGridColumns)
            .putString("thumbnail_size", settings.thumbnailSize)
            .putBoolean("show_full_name", settings.showFullName)
            .putBoolean("separate_view_layout", settings.separateViewLayout)
            .putString("music_view_mode", settings.musicViewMode)
            .putString("music_primary_sort_field", settings.musicPrimarySortField)
            .putBoolean("file_view", settings.fileView)
            .putBoolean("auto_screen_rotation", settings.autoScreenRotation)
            .putString("screen_orientation", settings.screenOrientation)
            .putString("primary_sort_field", settings.primarySortField)
            .putString("secondary_sort_field", settings.secondarySortField)
            .putString("folder_primary_sort_field", settings.folderPrimarySortField)
            .putString("folder_secondary_sort_field", settings.folderSecondarySortField)
            .putBoolean("sort_reverse", settings.sortReverse)
            .putBoolean("sort_secondary_reverse", settings.sortSecondaryReverse)
            .putBoolean("sort_numeric", settings.sortNumeric)
            .putBoolean("sort_case_sensitive", settings.sortCaseSensitive)
            .putBoolean("sort_ignore_extension", settings.sortIgnoreExtension)
            .putBoolean("show_field_size", settings.showFieldSize)
            .putBoolean("show_field_date", settings.showFieldDate)
            .putBoolean("show_field_duration", settings.showFieldDuration)
            .putBoolean("show_field_location", settings.showFieldLocation)
            .putBoolean("show_field_count", settings.showFieldCount)
            .putBoolean("show_music_tracks_tab", settings.showMusicTracksTab)
            .putBoolean("show_music_playlists_tab", settings.showMusicPlaylistsTab)
            .putBoolean("show_music_albums_tab", settings.showMusicAlbumsTab)
            .putBoolean("show_music_artists_tab", settings.showMusicArtistsTab)
            .putBoolean("show_music_folders_tab", settings.showMusicFoldersTab)
            .putBoolean("show_local_tab", settings.showLocalTab)
            .putBoolean("show_music_tab", settings.showMusicTab)
            .putBoolean("show_network_tab", settings.showNetworkTab)
            .putBoolean("show_me_tab", settings.showMeTab)
            .putString("last_tab_route", settings.lastTabRoute)
            .putStringSet("blacklisted_folders", settings.blacklistedFolders)
            .putString("player_menu_layout", settings.playerMenuLayout)
            .putString("player_menu_layout_hidden", settings.hiddenPlayerMenuIds)
            .putString("player_header_layout", settings.playerHeaderLayout)
            .putString("player_header_layout_hidden", settings.hiddenPlayerHeaderIds)
            .putString("player_transport_layout", settings.playerTransportLayout)
            .putString("player_transport_layout_hidden", settings.hiddenPlayerTransportIds)
            .putInt("double_tap_seek_seconds", settings.doubleTapSeekSeconds)
            .putFloat("hold_for_multiple_speed", settings.holdForMultipleSpeed)
            // USB OTG (SAF tree root picked in Settings > List).
            .putString("usb_storage_uri", settings.usbStorageUri)
            // Issue #430-433: Advanced settings (mpvEx parity).
            .putString("mpv_conf_storage_uri", settings.mpvConfStorageUri)
            .putString("mpv_conf", settings.mpvConf)
            .putString("input_conf", settings.inputConf)
            .putBoolean("enable_lua_scripts", settings.enableLuaScripts)
            .putBoolean("app_update_auto_check", settings.appUpdateAutoCheck)
            .putBoolean("app_update_include_beta", settings.appUpdateIncludeBeta)
            .putString("skipped_update_tag", settings.skippedUpdateTag)
            .putBoolean("show_player_strip_menu", settings.showPlayerStripMenu)
            .putBoolean("minimal_player_ui", settings.minimalPlayerUi)
            .putBoolean("hide_player_controls_background", settings.hidePlayerControlsBackground)
            .putBoolean("volume_boost_enabled", settings.volumeBoostEnabled)
            .putBoolean("audio_pitch_correction", settings.audioPitchCorrection)
            .putString("replay_gain_mode", ReplayGainMode.fromId(settings.replayGainMode).id)
            .putBoolean("remember_brightness", settings.rememberBrightness)
            .putFloat("saved_brightness", settings.savedBrightness)
            .putBoolean("swap_volume_brightness", settings.swapVolumeBrightness)
            .putString("gesture_slider_size", GestureSliderSize.fromId(settings.gestureSliderSize).id)
            .putBoolean("double_back_to_unlock", settings.doubleBackToUnlock)
            .putInt("video_brightness", settings.videoBrightness.coerceIn(-100, 100))
            .putInt("video_contrast", settings.videoContrast.coerceIn(-100, 100))
            .putInt("video_saturation", settings.videoSaturation.coerceIn(-100, 100))
            .putInt("video_gamma", settings.videoGamma.coerceIn(-100, 100))
            .putBoolean("video_deband", settings.videoDeband)
            .putString("hdr_tone_mapping", settings.hdrToneMapping)
            .putBoolean("video_mirror", settings.videoMirror)
            .putBoolean("video_flip_vertical", settings.videoFlipVertical)
            .putBoolean("match_display_refresh_rate", settings.matchDisplayRefreshRate)
            .putBoolean("ambient_mode_enabled", settings.ambientModeEnabled)
            .putString("seek_bar_style", settings.seekBarStyle)
            .putString("seek_bar_thumb_style", settings.seekBarThumbStyle)
            .putString("seek_bar_thickness", settings.seekBarThickness)
            .putString("player_menu_position", settings.playerMenuPosition)
            .putString("transport_cluster_style", settings.transportClusterStyle)
            .putString("transport_cluster_alignment", settings.transportClusterAlignment)
            .putString("player_bottom_left_slots", settings.playerBottomLeftSlots)
            .putString("player_bottom_right_slots", settings.playerBottomRightSlots)
            .putString("player_dropdown_main_items", settings.playerDropdownMainItems)
            .putBoolean("player_dropdown_show_more", settings.playerDropdownShowMore)
            .putString("player_seek_bar_position", settings.playerSeekBarPosition)
            .putString("player_controls_backdrop", settings.playerControlsBackdrop)
            .putInt("controls_auto_hide_seconds", settings.controlsAutoHideSeconds)
            .putBoolean("music_show_visualizer", settings.musicShowVisualizer)
            .putString("music_visualizer_style", settings.musicVisualizerStyle)
            .putString("music_visualizer_size", settings.musicVisualizerSize)
            .putBoolean("music_live_lyric_strip", settings.musicLiveLyricStrip)
            .putBoolean("music_volume_slider", settings.musicVolumeSlider)
            .putBoolean("music_wavy_seekbar", settings.musicWavySeekBar)
            .putString("music_seek_bar_style", settings.musicSeekBarStyle)
            .putString("music_seek_bar_thickness", settings.musicSeekBarThickness)
            .putBoolean("music_eq_enabled", settings.musicEqEnabled)
            .putString("music_eq_preset", settings.musicEqPreset)
            .putString("music_eq_bands", settings.musicEqBands)
            .putBoolean("music_play_single_file", settings.musicPlaySingleFile)
            .putBoolean("show_audio_with_video", settings.showAudioWithVideo)
        // Issue #191: commit = true writes synchronously (layout saves
        // only — see the interface KDoc). apply() only queues the disk
        // write, and a swipe-away right after a layout change could kill
        // the process before it flushed, losing the choice.
        if (commit) editor.commit() else editor.apply()
    }
}
