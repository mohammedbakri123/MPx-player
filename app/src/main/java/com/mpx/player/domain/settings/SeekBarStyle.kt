package com.mpx.player.domain.settings

/** Visual track style for the player progress bar (Video & Music players). */
enum class SeekBarStyle(val key: String) {
    THICK("Thick"),
    STANDARD("Standard"),
    SLIM("Slim"),
    WAVY("Wavy"),
    FLAT("Flat"),
    CAPSULE("Capsule"),
    MINIMAL("Minimal"),
}

/** Handle/thumb treatment for the player progress bar. */
enum class SeekBarThumbStyle(val key: String) {
    PILL("Pill"),
    CIRCLE("Circle"),
    AUTO_HIDE("AutoHide"),
}

/** Track stroke thickness for the player progress bar. */
enum class SeekBarThickness(val key: String) {
    THIN("Thin"),
    MEDIUM("Medium"),
    THICK("Thick"),
}

fun parseSeekBarStyle(raw: String?): SeekBarStyle =
    SeekBarStyle.values().firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SeekBarStyle.THICK

fun parseSeekBarThumbStyle(raw: String?): SeekBarThumbStyle =
    SeekBarThumbStyle.values().firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SeekBarThumbStyle.PILL

fun parseSeekBarThickness(raw: String?): SeekBarThickness =
    SeekBarThickness.values().firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SeekBarThickness.MEDIUM
