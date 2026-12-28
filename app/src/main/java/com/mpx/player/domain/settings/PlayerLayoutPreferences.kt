package com.mpx.player.domain.settings

/**
 * Player Layout Studio domain models, defaults, parsers, and presets.
 *
 * Keeps all player HUD customisation strongly typed while persisting simple
 * stable string/int keys in [AppSettings] for clean backup compatibility.
 */

const val DEFAULT_BOTTOM_LEFT_SLOTS = "lock"
const val DEFAULT_BOTTOM_RIGHT_SLOTS = "rotation"
const val LEGACY_DROPDOWN_MAIN_ITEMS = "audio,subtitles,speed,aspect,decoder,sleep"
const val DEFAULT_DROPDOWN_MAIN_ITEMS = "audio,subtitles,speed,aspect,decoder,sleep,music_settings"

/** Actions that can be assigned to Bottom Left / Bottom Right utility slots. */
val PLAYER_BOTTOM_SLOT_IDS: List<String> = listOf(
    "lock",
    "rotation",
    "subtitles",
    "audio",
    "aspect",
    "speed",
    "pip",
    "screenshot",
)

/** All items that can live in Level 1 vs. More ▸ of the minimal playback dropdown. */
val PLAYER_DROPDOWN_ITEM_IDS: List<String> = listOf(
    "audio",
    "subtitles",
    "speed",
    "aspect",
    "decoder",
    "sleep",
    "music_settings",
    "filters",
    "zoom",
    "pip",
    "background",
    "repeat",
    "shuffle",
    "ab_loop",
    "screenshot",
    "favourite",
    "playlist",
    "lan_cast",
    "media_info",
    "tutorial",
)

enum class PlayerMenuPosition(val id: String, val label: String) {
    TOP_RIGHT("TopRight", "Top right"),
    BOTTOM_RIGHT("BottomRight", "Bottom right"),
    BOTTOM_LEFT("BottomLeft", "Bottom left"),
    ;

    companion object {
        fun fromId(raw: String?): PlayerMenuPosition =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: TOP_RIGHT
    }
}

enum class TransportClusterStyle(val id: String, val label: String) {
    FLOATING_PILL("FloatingPill", "Floating Pill"),
    CLASSIC("Classic", "Classic"),
    ;

    companion object {
        fun fromId(raw: String?): TransportClusterStyle =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: FLOATING_PILL
    }
}

enum class TransportClusterAlignment(val id: String, val label: String) {
    LEFT("Left", "Left"),
    CENTER("Center", "Center"),
    RIGHT("Right", "Right"),
    ;

    companion object {
        fun fromId(raw: String?): TransportClusterAlignment =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: CENTER
    }
}

enum class PlayerSeekBarPosition(val id: String, val label: String) {
    ABOVE_CONTROLS("Above", "Above controls"),
    BELOW_CONTROLS("Below", "Below controls"),
    ;

    companion object {
        fun fromId(raw: String?): PlayerSeekBarPosition =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: ABOVE_CONTROLS
    }
}

enum class PlayerControlsBackdrop(val id: String, val label: String) {
    MINIMAL("Minimal", "Minimal"),
    GRADIENT("Gradient", "Gradient"),
    PILLS("Pills", "Floating Pills"),
    ;

    companion object {
        fun fromId(raw: String?): PlayerControlsBackdrop =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: MINIMAL
    }
}

enum class PlayerLayoutPreset(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    MINIMAL("Minimal", "Minimal", "Floating pill, clean bar, strip off"),
    THUMB_FIRST("ThumbFirst", "Thumb-First", "Menu & quick controls at bottom"),
    POWER("Power", "Power", "Quick strip, clock & decoder badge"),
    CINEMA("Cinema", "Cinema", "Transparent icons, seekbar below"),
}

fun parseBottomSlots(raw: String, maxCount: Int = 2): List<String> =
    raw.split(",")
        .map { it.trim() }
        .filter { it in PLAYER_BOTTOM_SLOT_IDS }
        .distinct()
        .take(maxCount)

fun parseDropdownMainItems(raw: String): List<String> =
    raw.split(",")
        .map { it.trim() }
        .filter { it in PLAYER_DROPDOWN_ITEM_IDS }
        .distinct()
        .ifEmpty { DEFAULT_DROPDOWN_MAIN_ITEMS.split(",") }

/**
 * Canonical display order for the playback sheet's Level-1 list.
 *
 * [parseDropdownMainItems] preserves the stored string's order, which is
 * tap history: every chip the user enables is appended at the end, so the
 * Main page used to list items in the order their chips happened to be
 * tapped, while the More page listed the rest in [PLAYER_DROPDOWN_ITEM_IDS]
 * order — one list, two orderings, and the sheet order disagreed with the
 * Dropdown editor, which lists its chips in canonical order. The stored
 * string stays the source of truth for membership; display order is
 * canonical, so the sheet list is the same on every opening in both the
 * video and the music player, and toggling a chip only moves that item
 * between Level 1 and More without reordering the rest.
 */
fun orderedDropdownMainItems(raw: String): List<String> {
    val mainSet = parseDropdownMainItems(raw).toSet()
    return PLAYER_DROPDOWN_ITEM_IDS.filter { it in mainSet }
}

/** Canonical display order for the playback sheet's More ▸ list: the same rule as [orderedDropdownMainItems], for the items not promoted to Level 1. */
fun orderedDropdownMoreItems(raw: String): List<String> {
    val mainSet = parseDropdownMainItems(raw).toSet()
    return PLAYER_DROPDOWN_ITEM_IDS.filterNot { it in mainSet }
}

/**
 * One-time migration for users upgrading from the legacy 6-item default
 * (before `music_settings` existed). Returns [DEFAULT_DROPDOWN_MAIN_ITEMS]
 * only when [alreadyMigrated] is false and [raw] matches [LEGACY_DROPDOWN_MAIN_ITEMS],
 * so subsequent user deselections are preserved.
 */
fun migrateLegacyDropdownMainItems(raw: String, alreadyMigrated: Boolean): String {
    if (alreadyMigrated) return raw
    return if (parseDropdownMainItems(raw) == LEGACY_DROPDOWN_MAIN_ITEMS.split(",")) {
        DEFAULT_DROPDOWN_MAIN_ITEMS
    } else {
        raw
    }
}

fun AppSettings.applyPlayerLayoutPreset(preset: PlayerLayoutPreset): AppSettings = when (preset) {
    PlayerLayoutPreset.MINIMAL -> copy(
        showPlayerStripMenu = false,
        minimalPlayerUi = false,
        playerMenuPosition = PlayerMenuPosition.TOP_RIGHT.id,
        transportClusterStyle = TransportClusterStyle.FLOATING_PILL.id,
        transportClusterAlignment = TransportClusterAlignment.CENTER.id,
        playerBottomLeftSlots = "lock",
        playerBottomRightSlots = "rotation",
        playerSeekBarPosition = PlayerSeekBarPosition.ABOVE_CONTROLS.id,
        playerControlsBackdrop = PlayerControlsBackdrop.MINIMAL.id,
        hidePlayerControlsBackground = false,
        hiddenPlayerHeaderIds = "clock_battery,decoder",
    )
    PlayerLayoutPreset.THUMB_FIRST -> copy(
        showPlayerStripMenu = false,
        minimalPlayerUi = false,
        playerMenuPosition = PlayerMenuPosition.BOTTOM_RIGHT.id,
        transportClusterStyle = TransportClusterStyle.FLOATING_PILL.id,
        transportClusterAlignment = TransportClusterAlignment.CENTER.id,
        playerBottomLeftSlots = "lock,subtitles",
        playerBottomRightSlots = "aspect",
        playerSeekBarPosition = PlayerSeekBarPosition.ABOVE_CONTROLS.id,
        playerControlsBackdrop = PlayerControlsBackdrop.MINIMAL.id,
        hidePlayerControlsBackground = false,
        hiddenPlayerHeaderIds = "clock_battery,decoder",
    )
    PlayerLayoutPreset.POWER -> copy(
        showPlayerStripMenu = true,
        minimalPlayerUi = false,
        playerMenuPosition = PlayerMenuPosition.TOP_RIGHT.id,
        transportClusterStyle = TransportClusterStyle.CLASSIC.id,
        transportClusterAlignment = TransportClusterAlignment.CENTER.id,
        playerBottomLeftSlots = "lock",
        playerBottomRightSlots = "rotation",
        playerSeekBarPosition = PlayerSeekBarPosition.ABOVE_CONTROLS.id,
        playerControlsBackdrop = PlayerControlsBackdrop.PILLS.id,
        hidePlayerControlsBackground = false,
        hiddenPlayerHeaderIds = "",
    )
    PlayerLayoutPreset.CINEMA -> copy(
        showPlayerStripMenu = false,
        minimalPlayerUi = true,
        playerMenuPosition = PlayerMenuPosition.TOP_RIGHT.id,
        transportClusterStyle = TransportClusterStyle.FLOATING_PILL.id,
        transportClusterAlignment = TransportClusterAlignment.CENTER.id,
        playerBottomLeftSlots = "lock",
        playerBottomRightSlots = "rotation",
        playerSeekBarPosition = PlayerSeekBarPosition.BELOW_CONTROLS.id,
        playerControlsBackdrop = PlayerControlsBackdrop.MINIMAL.id,
        hidePlayerControlsBackground = true,
        hiddenPlayerHeaderIds = "clock_battery,decoder",
    )
}
