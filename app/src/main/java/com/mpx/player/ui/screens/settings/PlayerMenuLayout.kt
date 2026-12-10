package com.mpx.player.ui.screens.settings

import com.mpx.player.R
import com.mpx.player.domain.settings.DEFAULT_PLAYER_HEADER_LAYOUT
import com.mpx.player.domain.settings.DEFAULT_PLAYER_MENU_LAYOUT
import com.mpx.player.domain.settings.DEFAULT_PLAYBACK_SHEET_SECTIONS
import com.mpx.player.domain.settings.DEFAULT_PLAYBACK_SHEET_TILES
import com.mpx.player.domain.settings.DEFAULT_PLAYER_TRANSPORT_LAYOUT

/**
 * Player chrome & menu layout parsers (#158, #201, #540): controls which
 * items appear and in what order across the Quick Strip / Playback Sheet,
 * the top player header row, and the bottom transport bar.
 *
 * Each section persists two comma-separated strings (#201):
 * - visible item ids in display order;
 * - ids the user explicitly hid.
 *
 * The split exists because a single visible-only list cannot tell a
 * deliberately hidden id from an id that simply was not stored yet.
 * Migration append-back runs only for ids in NEITHER list — a known id
 * missing from both is new since the layout was saved and stays visible
 * by default, while an id in the hidden set stays hidden.
 */

/** All Player Menu / Quick Strip row ids, in default display order. */
val PLAYER_MENU_IDS: List<String> = DEFAULT_PLAYER_MENU_LAYOUT.split(",")

/** All top Player Header item ids, in default display order (#540). */
val PLAYER_HEADER_IDS: List<String> = DEFAULT_PLAYER_HEADER_LAYOUT.split(",")

/** All bottom Player Transport button ids, in default display order (#540). */
val PLAYER_TRANSPORT_IDS: List<String> = DEFAULT_PLAYER_TRANSPORT_LAYOUT.split(",")

/** Transport buttons that may be reordered but cannot be hidden (#540). */
val PLAYER_TRANSPORT_REQUIRED_IDS: Set<String> = setOf("play_pause")

/** All Playback Sheet section ids, in default display order. */
val PLAYBACK_SHEET_SECTION_IDS: List<String> = DEFAULT_PLAYBACK_SHEET_SECTIONS.split(",")

/** All Playback Sheet quick-action tile ids, in default display order. */
val PLAYBACK_SHEET_TILE_IDS: List<String> = DEFAULT_PLAYBACK_SHEET_TILES.split(",")

/** Returns true if a transport button is required to remain visible. */
fun isPlayerTransportButtonRequired(id: String): Boolean = id in PLAYER_TRANSPORT_REQUIRED_IDS

private fun parseHiddenLayoutIds(
    hiddenRaw: String,
    knownIds: List<String>,
    requiredIds: Set<String> = emptySet(),
): List<String> =
    hiddenRaw.split(",").map { it.trim() }
        .filter { it.isNotEmpty() }.distinct()
        .filter { it in knownIds && it !in requiredIds }

private fun parseButtonLayout(
    raw: String,
    hiddenRaw: String,
    knownIds: List<String>,
    requiredIds: Set<String> = emptySet(),
): List<String> {
    val hidden = parseHiddenLayoutIds(hiddenRaw, knownIds, requiredIds)
    val wanted = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val visible = if (wanted.isEmpty()) {
        knownIds.toMutableList()
    } else {
        wanted.filter { it in knownIds }.toMutableList()
    }
    // Migration append-back, but only for ids never stored at all: an id
    // in the hidden set was deliberately hidden — never resurrect it.
    knownIds.forEach { id ->
        if (id !in visible && id !in hidden) visible.add(id)
    }
    // Hidden wins on inconsistent state (an id present in both lists).
    return visible.filter { it !in hidden }
}

/**
 * Parses the stored hidden-ids string into the explicitly hidden menu row ids.
 * Unknown ids are dropped; blank input means nothing is hidden.
 */
fun parseHiddenPlayerMenuIds(hiddenRaw: String): List<String> =
    parseHiddenLayoutIds(hiddenRaw, PLAYER_MENU_IDS)

/**
 * Parses a stored menu layout string into the visible row ids in display order.
 * Blank or garbage input yields the default order, minus any hidden ids.
 */
fun parsePlayerMenuLayout(raw: String, hiddenRaw: String = ""): List<String> =
    parseButtonLayout(raw, hiddenRaw, PLAYER_MENU_IDS)

/**
 * Parses the stored hidden header ids string; unknown ids are dropped.
 */
fun parseHiddenPlayerHeaderIds(hiddenRaw: String): List<String> =
    parseHiddenLayoutIds(hiddenRaw, PLAYER_HEADER_IDS)

/**
 * Parses a stored header layout string into visible header item ids in display order (#540).
 */
fun parsePlayerHeaderLayout(raw: String, hiddenRaw: String = ""): List<String> =
    parseButtonLayout(raw, hiddenRaw, PLAYER_HEADER_IDS)

/**
 * Parses the stored hidden transport button ids string; unknown and required ids are dropped.
 */
fun parseHiddenPlayerTransportIds(hiddenRaw: String): List<String> =
    parseHiddenLayoutIds(hiddenRaw, PLAYER_TRANSPORT_IDS, PLAYER_TRANSPORT_REQUIRED_IDS)

/**
 * Parses a stored transport layout string into visible transport button ids in display order (#540).
 * Required buttons (e.g. `play_pause`) are always preserved even if listed in [hiddenRaw].
 */
fun parsePlayerTransportLayout(raw: String, hiddenRaw: String = ""): List<String> =
    parseButtonLayout(raw, hiddenRaw, PLAYER_TRANSPORT_IDS, PLAYER_TRANSPORT_REQUIRED_IDS)

/**
 * Parses the stored hidden Playback Sheet section ids; unknown ids are dropped.
 */
fun parseHiddenPlaybackSheetSectionIds(hiddenRaw: String): List<String> =
    parseHiddenLayoutIds(hiddenRaw, PLAYBACK_SHEET_SECTION_IDS)

/**
 * Parses the stored Playback Sheet sections layout into visible section ids in display order.
 * Guarantees at least one section remains visible so the sheet is never empty.
 */
fun parsePlaybackSheetSectionsLayout(raw: String, hiddenRaw: String = ""): List<String> {
    val parsed = parseButtonLayout(raw, hiddenRaw, PLAYBACK_SHEET_SECTION_IDS)
    return parsed.ifEmpty { listOf(PLAYBACK_SHEET_SECTION_IDS.first()) }
}

/**
 * Parses the stored hidden Playback Sheet quick-tile ids; unknown ids are dropped.
 */
fun parseHiddenPlaybackSheetTileIds(hiddenRaw: String): List<String> =
    parseHiddenLayoutIds(hiddenRaw, PLAYBACK_SHEET_TILE_IDS)

/**
 * Parses the stored Playback Sheet quick-tiles layout into visible tile ids in display order.
 */
fun parsePlaybackSheetTilesLayout(raw: String, hiddenRaw: String = ""): List<String> =
    parseButtonLayout(raw, hiddenRaw, PLAYBACK_SHEET_TILE_IDS)

/** Label string for one Player Menu row id. */
fun playerMenuRowLabelRes(id: String): Int = when (id) {
    "decoder" -> R.string.player_layout_row_decoder
    "audio" -> R.string.player_layout_row_audio
    "subtitles" -> R.string.player_layout_row_subtitles
    "favourite" -> R.string.player_layout_row_favourite
    "shuffle" -> R.string.player_layout_row_shuffle
    "repeat" -> R.string.player_layout_row_repeat
    "pip" -> R.string.player_layout_row_pip
    "background" -> R.string.player_layout_row_background
    "speed" -> R.string.player_layout_row_speed
    "aspect" -> R.string.player_layout_row_aspect
    "rotation" -> R.string.player_layout_row_rotation
    "sleep" -> R.string.player_layout_row_sleep
    "playlist" -> R.string.player_layout_row_playlist
    else -> R.string.player_layout_row_decoder
}

/** Label string for one Player Header item id (#540). */
fun playerHeaderItemLabelRes(id: String): Int = when (id) {
    "back" -> R.string.player_layout_header_back
    "title" -> R.string.player_layout_header_title
    "clock_battery" -> R.string.player_layout_header_clock_battery
    "decoder" -> R.string.player_layout_header_decoder
    "more" -> R.string.player_layout_header_more
    else -> R.string.player_layout_header_back
}

/** Label string for one Player Transport button id (#540). */
fun playerTransportButtonLabelRes(id: String): Int = when (id) {
    "lock" -> R.string.player_layout_transport_lock
    "previous" -> R.string.player_layout_transport_previous
    "play_pause" -> R.string.player_layout_transport_play_pause
    "next" -> R.string.player_layout_transport_next
    "rotation" -> R.string.player_layout_transport_rotation
    else -> R.string.player_layout_transport_play_pause
}

/** Label string for one Playback Sheet section id. */
fun playbackSheetSectionLabelRes(id: String): Int = when (id) {
    "quick_tiles" -> R.string.player_layout_sheet_section_quick_tiles
    "speed_bar" -> R.string.player_layout_sheet_section_speed_bar
    "audio_subtitles" -> R.string.player_layout_sheet_section_audio_subtitles
    "video_display" -> R.string.player_layout_sheet_section_video_display
    "tools_library" -> R.string.player_layout_sheet_section_tools_library
    "about" -> R.string.player_layout_sheet_section_about
    else -> R.string.player_layout_sheet_section_quick_tiles
}

/** Label string for one Playback Sheet quick-action tile id. */
fun playbackSheetTileLabelRes(id: String): Int = when (id) {
    "pip" -> R.string.player_layout_sheet_tile_pip
    "background" -> R.string.player_layout_sheet_tile_background
    "repeat" -> R.string.player_layout_sheet_tile_repeat
    "shuffle" -> R.string.player_layout_sheet_tile_shuffle
    "ab_loop" -> R.string.player_layout_sheet_tile_ab_loop
    "frame_back" -> R.string.player_layout_sheet_tile_frame_back
    "frame_forward" -> R.string.player_layout_sheet_tile_frame_forward
    "screenshot" -> R.string.player_layout_sheet_tile_screenshot
    else -> R.string.player_layout_sheet_tile_pip
}
