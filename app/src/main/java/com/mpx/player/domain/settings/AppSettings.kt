package com.mpx.player.domain.settings

/**
 * Real, user-facing app settings. Persisted via [AppSettingsRepository].
 * Room-persistence worktree may later swap the implementation; the
 * interface and defaults here are the contract.
 */

/** Default Player Menu layout (#158): visible row ids in display order. */
const val DEFAULT_PLAYER_MENU_LAYOUT =
    "decoder,audio,subtitles,favourite,shuffle,repeat,pip,background,speed,aspect,rotation,sleep,playlist,music_settings"

/** Default Player Header layout (#540): visible top header item ids in display order. */
const val DEFAULT_PLAYER_HEADER_LAYOUT =
    "back,title,clock_battery,decoder,more"

/** Default Player Transport layout (#540): visible bottom transport button ids in display order. */
const val DEFAULT_PLAYER_TRANSPORT_LAYOUT =
    "lock,previous,play_pause,next,rotation"

/** Default Playback Sheet sections layout: visible section ids in display order. */
/** Default Playback Sheet quick-action tiles layout: visible tile ids in display order. */
/** Default mpv.conf preset: Constant Seeking (instant keyframe seeks & generous RAM buffer). */
val DEFAULT_MPV_CONF: String = """
    # Constant / Instant Seeking — zero-lag scrubbing & large back buffer
    profile=fast
    hwdec=mediacodec
    hwdec-codecs=all
    vo=gpu
    scale=bilinear
    cscale=bilinear
    dscale=bilinear
    sws-fast=yes
    hr-seek=no
    hr-seek-framedrop=yes
    cache=yes
    cache-secs=120
    demuxer-max-bytes=200MiB
    demuxer-max-back-bytes=150MiB
    demuxer-readahead-secs=30
    demuxer-seekable-cache=yes
""".trimIndent()

data class AppSettings(
    val showHiddenFiles: Boolean = false,
    val showThumbnails: Boolean = true,
    val resumePlayback: Boolean = true,
    val backgroundPlay: Boolean = false,
    val defaultPlaybackSpeed: Float = 1.0f, // Persisted default speed (issue #76); new sessions start here
    val gesturesEnabled: Boolean = true,
    val playerTutorialSeen: Boolean = false, // First-run gesture tutorial (#151) already shown
    val decoderMode: String = "HW", // HW, HW+, SW
    val subtitleSize: String = "Normal", // Small, Normal, Large
    val subtitleStyle: String = "White", // White, Yellow, Cyan, Default (legacy preset; kept working)
    // Subtitle depth (issue #75): each option is applied to rendered subtitles.
    val subtitleTypeface: String = "Default", // Default, Sans, Serif, Mono
    val subtitleTextColor: String = "Preset", // Preset (follow subtitleStyle), White, Yellow, Cyan, Green, Magenta, Red, Black
    val subtitleBackgroundColor: String = "Transparent", // Transparent, Black, SemiBlack, White
    val subtitleBorderColor: String = "Black", // Black, White, Yellow, Transparent (no border)
    val subtitleBorderThickness: String = "Medium", // None, Thin, Medium, Thick (thickness granularity is mpv-only)
    val subtitleBold: Boolean = true,
    val subtitleShadow: Boolean = false,
    val subtitleAlignment: String = "Bottom", // Bottom, Center, Top
    val subtitleBottomPadding: String = "Medium", // Small, Medium, Large (used when alignment is Bottom)
    val subtitleScale: String = "100", // Percent: 75, 100, 125, 150
    val subtitleAssOverride: String = "Default", // Default, Scale, Force, Strip
    // Subtitle timing (issue #79, MX menu_subtitle sync/speed rows): applied
    // on mpv (sub-delay/sub-speed).
    val subtitleDelayMs: Int = 0, // -10000..10000, 100 ms steps; positive = subtitles later
    val subtitleSpeed: Float = 1.0f, // 0.5..2.0, 0.1 steps; multiplies subtitle timing rate
    // Audio delay + video zoom (issue #153, Playback sheet): mpv-only, same
    // pattern as subtitle timing — persisted, applied live on mpv via
    // applyPlaybackTweaks; other engines ignore them (the sheet shows a note).
    val audioDelayMs: Int = 0, // -10000..10000, 100 ms steps; positive = audio later
    val preferredAudioLanguage: String = "", // Comma-separated mpv alang codes ("" = Auto)
    val preferredSubtitleLanguage: String = "", // Comma-separated mpv slang codes ("" = Auto, "off" = Off)
    val videoZoom: Float = 1.0f, // 0.5..2.0 plain multiplier (1.0 = no zoom); the engine converts it to mpv's log2 video-zoom (#172)
    val appTheme: String = "System", // System, Dark, Light (legacy Midnight/Dark/Classic read as Dark)
    val colorPalette: String = "Mono", // Curated theme palette (default Mono; preserves Blue, Dynamic, Catppuccin, Nord, etc. and legacy accent IDs)
    val themeColor: String = "TrueBlack", // One theme color (#374): TrueBlack, Charcoal, Graphite, Midnight, Forest, Plum — shared by Dark and Light; the mode only picks which brightness of it renders. Accent stays colorPalette.
    val customAccentHex: String = DEFAULT_CUSTOM_ACCENT_HEX,
    val cornerStyle: String = CornerStyle.BALANCED.key,
    val cardStyle: String = CardStyle.OUTLINED.key,
    val bottomDockStyle: String = BottomDockStyle.FLOATING.key,
    val dockSurfaceStyle: String = DockSurfaceStyle.SOLID.key,
    val playerPillStyle: String = PlayerPillStyle.MINIMAL.key,
    val showContinueWatching: Boolean = true,
    val dimWatchedVideos: Boolean = true,
    val markNewVideos: Boolean = true,
    val fontFamily: String = AppFontFamily.SYSTEM.key,
    val uiDensity: String = UiDensity.DEFAULT.key,
    val popupPlayEnabled: Boolean = true,
    val popupPlayControls: String = "PrevNext", // PrevNext, Seek10, PlayPauseOnly
    val popupPlaySize: String = "Medium", // Small, Medium, Large, Auto
    val popupPlayPosition: String = "BottomRight", // BottomRight, BottomLeft, TopRight, TopLeft, Center, RememberLast
    // Issue #292: the last explicitly chosen PiP position, used when
    // popupPlayPosition is RememberLast. Updated whenever the user
    // picks an explicit position in Overlay settings. Android offers
    // no API to read where the user dragged the PiP window, so the
    // last position the app requested is the closest "last" it can
    // know; picking RememberLast itself leaves this untouched.
    val lastPopupPlayPosition: String = "BottomRight",
    val appLanguage: String = "system", // system, en, ar, es, fr, hi, zh, ru, de, pt
    val showAllFolders: Boolean = false,
    // USB OTG storage: the SAF tree URI of the USB drive root the user
    // picked in Settings > List ("" = none). MediaStore does not
    // reliably index USB OTG volumes, so the drive is scanned through
    // this persisted tree grant instead (see UsbStorageScanner). The
    // grant survives reboots; if the user revokes it (or the drive is
    // unplugged) the scan simply finds nothing — no crash, the drive
    // just disappears from the library until re-picked.
    val usbStorageUri: String = "",
    val localViewMode: String = "LIST", // Shared Home + folder contents view mode (#186): LIST, GRID
    // Tree view (#164): Local root shows the folder hierarchy inline
    // (Folder / Tree in the Sort & View popup) instead of a flat list.
    // Applies to the folders LIST layout; the GRID layout is unchanged.
    val localTreeMode: Boolean = false,
    // Tile size (#141) was removed by #156: the mpvEx-style Sort & View
    // popup uses grid-column counts instead (folderGridColumns /
    // videoGridColumns, 1-4). List rows are unaffected.
    val folderGridColumns: Int = 2,
    val videoGridColumns: Int = 2,
    // Issue #532: Thumbnail size preset ("Small", "Medium", "Large").
    // Default "Medium" keeps existing list/grid proportions unchanged while
    // allowing larger list rows and taller grid cards.
    val thumbnailSize: String = "Medium",
    val showFullName: Boolean = false,
    val separateViewLayout: Boolean = true,
    val musicViewMode: String = "LIST", // LIST, GRID
    // Tracks sort (#185): persisted like Local's primarySortField, so the
    // Music Tracks sort sticks across launches instead of resetting to NAME.
    val musicPrimarySortField: String = "NAME",
    val fileView: Boolean = false, // false = folder view, true = individual files view
    val autoScreenRotation: Boolean = true, // true = follows sensor, false = locked orientation
    val screenOrientation: String = "auto", // auto (sensor), landscape, portrait

    // Sort and View Fields (Issue 59)
    val primarySortField: String = "DATE",
    val secondarySortField: String = "NAME",
    val folderPrimarySortField: String = "DATE",
    val folderSecondarySortField: String = "NAME",
    val sortReverse: Boolean = false,
    val sortSecondaryReverse: Boolean = false,
    val sortNumeric: Boolean = true,
    val sortCaseSensitive: Boolean = false,
    val sortIgnoreExtension: Boolean = true,
    val showFieldSize: Boolean = true,
    val showFieldDate: Boolean = false,
    val showFieldDuration: Boolean = true,
    val showFieldLocation: Boolean = true,
    val showFieldCount: Boolean = true,

    val showMusicTracksTab: Boolean = true,
    val showMusicPlaylistsTab: Boolean = true,
    val showMusicAlbumsTab: Boolean = true,
    val showMusicArtistsTab: Boolean = true,
    val showMusicFoldersTab: Boolean = true,
    // Bottom navigation tabs (#539): power-user option to hide dock tabs; at least one must remain visible.
    val showLocalTab: Boolean = true,
    val showMusicTab: Boolean = true,
    val showNetworkTab: Boolean = true,
    val showMeTab: Boolean = true,
    val lastTabRoute: String = "local", // Last dock tab (#157): the app reopens on it
    // Folder blacklist (#158, mpvEx parity): folder paths hidden from
    // Local. Applied in LocalScreen when folders/videos are loaded.
    val blacklistedFolders: Set<String> = emptySet(),
    // Player Menu layout (#158, mpvEx parity): visible menu row ids in
    // display order, comma-separated; see PlayerMenuLayout.kt.
    val playerMenuLayout: String = DEFAULT_PLAYER_MENU_LAYOUT,
    // Player Menu hidden rows (#201): ids the user explicitly hid, comma-
    // separated. Kept apart from playerMenuLayout so the parse can tell a
    // deliberately hidden id from an id that was never stored (a new id
    // added in a later version stays visible by default). Empty = nothing hidden.
    val hiddenPlayerMenuIds: String = "",
    // Player header & transport button layouts (#540): visible ids in display
    // order plus explicitly hidden ids (same two-string pattern as #201).
    val playerHeaderLayout: String = DEFAULT_PLAYER_HEADER_LAYOUT,
    val hiddenPlayerHeaderIds: String = "",
    val playerTransportLayout: String = DEFAULT_PLAYER_TRANSPORT_LAYOUT,
    val hiddenPlayerTransportIds: String = "",
    // Double-tap seek amount in seconds (#158, mpvEx parity): 5/10/15/30.
    val doubleTapSeekSeconds: Int = 10,
    // Long-press hold speed multiplier (0f = Off, default 2.0f).
    val holdForMultipleSpeed: Float = 2.0f,
    // Issue #430-433: Advanced settings (mpvEx parity) — the picked
    // mpv config folder URI, the cached mpv.conf/input.conf editor
    // text, and the Lua scripts toggle (on = mpv default).
    val mpvConfStorageUri: String = "",
    val mpvConf: String = DEFAULT_MPV_CONF,
    val inputConf: String = "",
    val enableLuaScripts: Boolean = true,
    // Issue #418: check for app updates automatically on launch.
    // Renamed from downloadAutoUpdateCheck in #434 — the downloader
    // is gone; the check belongs to the #414 self-update.
    val appUpdateAutoCheck: Boolean = true,
    val appUpdateIncludeBeta: Boolean = false,
    val skippedUpdateTag: String = "",
    // Floating island redesign: toggle to show/hide the player quick action strip
    val showPlayerStripMenu: Boolean = false,
    // Minimal now playing screen (issue #531): hides quick-action strip, clock/battery pill, and decoder badge.
    val minimalPlayerUi: Boolean = false,
    // Controls scrim option (issue #538): black bar is ON by default; when true, hides the
    // dark background bar and pill containers behind player controls and seekbar.
    val hidePlayerControlsBackground: Boolean = false,
    // Tier 1: Volume boost, pitch correction, gestures & lock enhancements
    val volumeBoostEnabled: Boolean = true,
    val audioPitchCorrection: Boolean = true,
    // Issue #685: ReplayGain loudness normalization (off, album, track).
    val replayGainMode: String = ReplayGainMode.OFF.id,
    val rememberBrightness: Boolean = true,
    val savedBrightness: Float = -1f, // -1f = unset (follow system), 0.01f..1.0f = saved level
    val swapVolumeBrightness: Boolean = false,
    // Issue #664: On-screen volume & brightness gesture slider size ("small", "medium", "large").
    // Default "small" keeps today's compact pill unchanged for existing users.
    val gestureSliderSize: String = GestureSliderSize.SMALL.id,
    val doubleBackToUnlock: Boolean = true,
    // Tier 2: Video enhancements (mpv EQ, deband, HDR tone mapping, mirror/flip) & refresh rate
    val videoBrightness: Int = 0, // -100..100
    val videoContrast: Int = 0, // -100..100
    val videoSaturation: Int = 0, // -100..100
    val videoGamma: Int = 0, // -100..100
    val videoDeband: Boolean = false,
    val hdrToneMapping: String = "auto", // auto, bt.2446a, hable, reinhard, clip
    val videoMirror: Boolean = false,
    val videoFlipVertical: Boolean = false,
    val matchDisplayRefreshRate: Boolean = false,
    // Tier 3: Ambient mode glow behind letterbox bars
    val ambientModeEnabled: Boolean = false,
    // Customizable player progress bar (Video & Music players)
    val seekBarStyle: String = "Thick", // Thick, Standard, Slim, Wavy, Flat, Capsule, Minimal
    val seekBarThumbStyle: String = "Pill", // Pill, Circle, AutoHide
    val seekBarThickness: String = "Medium", // Thin, Medium, Thick
    // Player Layout Studio: cross-zone slots, transport cluster style/alignment, dropdown & chrome
    val playerMenuPosition: String = PlayerMenuPosition.TOP_RIGHT.id,
    val transportClusterStyle: String = TransportClusterStyle.FLOATING_PILL.id,
    val transportClusterAlignment: String = TransportClusterAlignment.CENTER.id,
    val playerBottomLeftSlots: String = DEFAULT_BOTTOM_LEFT_SLOTS,
    val playerBottomRightSlots: String = DEFAULT_BOTTOM_RIGHT_SLOTS,
    val playerDropdownMainItems: String = DEFAULT_DROPDOWN_MAIN_ITEMS,
    // Issue #665: the More ▸ footer row at the bottom of the Level-1
    // dropdown. On by default (the old behaviour); turning it off hides
    // the row, and items not promoted to Level 1 stay out of the sheet.
    val playerDropdownShowMore: Boolean = true,
    val playerSeekBarPosition: String = PlayerSeekBarPosition.ABOVE_CONTROLS.id,
    val playerControlsBackdrop: String = PlayerControlsBackdrop.MINIMAL.id,
    val controlsAutoHideSeconds: Int = 3, // 2, 3, 5, or 0 (manual)
    // Music player settings (visibly control the Now Playing screen)
    val musicShowVisualizer: Boolean = true,
    val musicVisualizerStyle: String = MusicVisualizerStyle.BLOB.id,
    val musicVisualizerSize: String = MusicVisualizerSize.SMALL.id,
    val musicLiveLyricStrip: Boolean = true,
    val musicVolumeSlider: Boolean = false,
    val musicWavySeekBar: Boolean = true,
    val musicSeekBarStyle: String = "Thick", // Thick, Standard, Slim, Wavy, Flat, Capsule, Minimal
    val musicSeekBarThickness: String = "Thick", // Thin, Medium, Thick
    // Music player built-in libmpv 10-band equalizer
    val musicEqEnabled: Boolean = false,
    val musicEqPreset: String = MusicEqPreset.FLAT.id,
    val musicEqBands: String = DEFAULT_MUSIC_EQ_BANDS,
    // Issue #681: Play only the tapped music file instead of queuing the whole list/directory.
    val musicPlaySingleFile: Boolean = false,
    // Issue #680: Show audio and video files together in one combined Local list (off by default).
    val showAudioWithVideo: Boolean = false,
) {
    /**
     * Total number of currently visible music tabs.
     */
    val visibleMusicTabsCount: Int
        get() = (if (showMusicTracksTab) 1 else 0) +
                (if (showMusicPlaylistsTab) 1 else 0) +
                (if (showMusicAlbumsTab) 1 else 0) +
                (if (showMusicArtistsTab) 1 else 0) +
                (if (showMusicFoldersTab) 1 else 0)

    /**
     * Returns true if the specified tab can be toggled off.
     * Enforces that at least one music tab must always remain visible.
     */
    fun canDisableMusicTab(tabId: String): Boolean {
        if (visibleMusicTabsCount > 1) return true
        // Only 1 tab is visible. If this tab is the one currently visible, it cannot be disabled.
        return when (tabId) {
            "tracks" -> !showMusicTracksTab
            "playlists" -> !showMusicPlaylistsTab
            "albums" -> !showMusicAlbumsTab
            "artists" -> !showMusicArtistsTab
            "folders" -> !showMusicFoldersTab
            else -> true
        }
    }

    /**
     * Safely updates visibility of a music tab, honestly enforcing the minimum of 1 visible tab.
     */
    fun withMusicTabToggled(tabId: String, enabled: Boolean): AppSettings {
        if (!enabled && !canDisableMusicTab(tabId)) {
            // Refuse to disable the last remaining visible tab
            return this
        }
        return when (tabId) {
            "tracks" -> copy(showMusicTracksTab = enabled)
            "playlists" -> copy(showMusicPlaylistsTab = enabled)
            "albums" -> copy(showMusicAlbumsTab = enabled)
            "artists" -> copy(showMusicArtistsTab = enabled)
            "folders" -> copy(showMusicFoldersTab = enabled)
            else -> this
        }
    }

    /** Total number of currently visible main bottom-navigation tabs. */
    val visibleMainTabsCount: Int
        get() = (if (showLocalTab) 1 else 0) +
                (if (showMusicTab) 1 else 0) +
                (if (showNetworkTab) 1 else 0) +
                (if (showMeTab) 1 else 0)

    /** Returns true if the given main bottom-navigation [route] is visible. */
    fun isMainTabVisible(route: String): Boolean = when (route) {
        "local" -> showLocalTab
        "music" -> showMusicTab
        "network" -> showNetworkTab
        "me" -> showMeTab
        else -> true
    }

    /**
     * Returns true if the given main bottom-navigation [route] can be disabled.
     * Home ("local") always stays visible because it holds Settings; other tabs enforce >=1 visible.
     */
    fun canDisableMainTab(route: String): Boolean {
        if (route == "local") return false
        if (visibleMainTabsCount > 1) return true
        return !isMainTabVisible(route)
    }

    /**
     * Safely updates visibility of a main bottom-navigation tab, enforcing the minimum of 1
     * visible tab and moving [lastTabRoute] away from a newly hidden tab.
     */
    fun withMainTabToggled(route: String, enabled: Boolean): AppSettings {
        if (!enabled && !canDisableMainTab(route)) {
            return this
        }
        val updated = when (route) {
            "local" -> copy(showLocalTab = enabled)
            "music" -> copy(showMusicTab = enabled)
            "network" -> copy(showNetworkTab = enabled)
            "me" -> copy(showMeTab = enabled)
            else -> return this
        }
        return if (!enabled && updated.lastTabRoute == route) {
            val fallbackRoute = listOf("local", "music", "network", "me")
                .firstOrNull { updated.isMainTabVisible(it) }
                ?: "local"
            updated.copy(lastTabRoute = fallbackRoute)
        } else {
            updated
        }
    }
}

/** On-screen volume & brightness gesture slider size presets (#664). */
enum class GestureSliderSize(
    val id: String,
    val pillWidthDp: Int,
    val verticalPaddingDp: Int,
    val horizontalPaddingDp: Int,
    val iconSizeDp: Int,
    val spacerHeightDp: Int,
    val barHeightDp: Int,
    val barWidthDp: Int,
    val textSizeSp: Int,
) {
    SMALL(
        id = "small",
        pillWidthDp = 36,
        verticalPaddingDp = 10,
        horizontalPaddingDp = 4,
        iconSizeDp = 16,
        spacerHeightDp = 8,
        barHeightDp = 80,
        barWidthDp = 4,
        textSizeSp = 10,
    ),
    MEDIUM(
        id = "medium",
        pillWidthDp = 48,
        verticalPaddingDp = 12,
        horizontalPaddingDp = 6,
        iconSizeDp = 20,
        spacerHeightDp = 10,
        barHeightDp = 116,
        barWidthDp = 7,
        textSizeSp = 12,
    ),
    LARGE(
        id = "large",
        pillWidthDp = 60,
        verticalPaddingDp = 14,
        horizontalPaddingDp = 8,
        iconSizeDp = 24,
        spacerHeightDp = 12,
        barHeightDp = 152,
        barWidthDp = 10,
        textSizeSp = 14,
    ),
    ;

    companion object {
        fun fromId(raw: String?): GestureSliderSize =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: SMALL
    }
}

/** Thumbnail size options (#532). */
enum class ThumbnailSize(val key: String) {
    SMALL("Small"),
    MEDIUM("Medium"),
    LARGE("Large"),
}

/** Parses a stored thumbnail size string; unknown values fall back to [ThumbnailSize.MEDIUM]. */
fun parseThumbnailSize(raw: String): ThumbnailSize = when (raw.lowercase()) {
    "small" -> ThumbnailSize.SMALL
    "large" -> ThumbnailSize.LARGE
    else -> ThumbnailSize.MEDIUM
}

interface AppSettingsRepository {
    fun load(): AppSettings

    /**
     * Persists the whole settings blob. By default the write is queued
     * with [android.content.SharedPreferences.Editor.apply] — the
     * in-memory map updates at once, the disk write lands later.
     *
     * Layout settings (#191) must not use the queued write: if the app
     * is swiped away right after the user picks List/Grid or a sort, the
     * process can be killed before the queued write flushes and the
     * choice is lost on the next launch. Pass [commit] = true for
     * layout saves so the value is on disk before the change returns.
     * Layout changes are user taps (a few per session at most), so the
     * synchronous write is cheap; high-frequency saves (pinch zoom,
     * playback tweaks) stay on apply(). Issue #228: the last-tab save on
     * a dock switch commits too — it is a discrete user tap, not a
     * high-frequency write, and losing it reopens the wrong tab.
     */
    fun save(settings: AppSettings, commit: Boolean = false)
}
