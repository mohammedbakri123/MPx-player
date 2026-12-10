package com.mpx.player.domain.settings

/** Special value for [AppSettings.preferredSubtitleLanguage] to keep subtitles disabled by default. */
const val SUBTITLE_LANGUAGE_OFF = "off"

/** A curated track language choice mapping a human-readable label to mpv `alang`/`slang` codes. */
data class TrackLanguageOption(
    /** Comma-separated ISO 639-2/639-1 codes pushed to mpv ("" = Auto, "off" = Off). */
    val codes: String,
    /** Short display label shown in Settings. */
    val label: String,
    /** Additional keywords used when matching embedded track labels. */
    val matchHints: List<String> = emptyList(),
)

val PREFERRED_AUDIO_LANGUAGE_OPTIONS: List<TrackLanguageOption> = listOf(
    TrackLanguageOption("", "Auto"),
    TrackLanguageOption("eng,en", "English", listOf("english")),
    TrackLanguageOption("hin,hi", "Hindi", listOf("hindi")),
    TrackLanguageOption("ara,ar", "Arabic", listOf("arabic")),
    TrackLanguageOption("jpn,ja", "Japanese", listOf("japanese")),
    TrackLanguageOption("spa,es", "Spanish", listOf("spanish")),
    TrackLanguageOption("fra,fre,fr", "French", listOf("french")),
    TrackLanguageOption("deu,ger,de", "German", listOf("german")),
    TrackLanguageOption("kor,ko", "Korean", listOf("korean")),
    TrackLanguageOption("zho,chi,zh", "Chinese", listOf("chinese", "mandarin")),
    TrackLanguageOption("rus,ru", "Russian", listOf("russian")),
    TrackLanguageOption("por,pt", "Portuguese", listOf("portuguese")),
    TrackLanguageOption("ita,it", "Italian", listOf("italian")),
    TrackLanguageOption("tur,tr", "Turkish", listOf("turkish")),
    TrackLanguageOption("ind,id", "Indonesian", listOf("indonesian")),
    TrackLanguageOption("tam,ta", "Tamil", listOf("tamil")),
    TrackLanguageOption("tel,te", "Telugu", listOf("telugu")),
    TrackLanguageOption("urd,ur", "Urdu", listOf("urdu")),
)

val PREFERRED_SUBTITLE_LANGUAGE_OPTIONS: List<TrackLanguageOption> = listOf(
    TrackLanguageOption("", "Auto"),
    TrackLanguageOption(SUBTITLE_LANGUAGE_OFF, "Off"),
) + PREFERRED_AUDIO_LANGUAGE_OPTIONS.drop(1)

/** Returns true if [trackLanguage] or [trackLabel] matches any token in [preferredSpec]. */
fun matchesPreferredLanguage(
    preferredSpec: String,
    trackLanguage: String,
    trackLabel: String,
): Boolean {
    val cleaned = preferredSpec.trim()
    if (cleaned.isEmpty() || cleaned.equals(SUBTITLE_LANGUAGE_OFF, ignoreCase = true)) return false
    val tokens = cleaned.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return false

    val langLower = trackLanguage.trim().lowercase()
    val labelLower = trackLabel.trim().lowercase()

    if (langLower.isNotEmpty()) {
        val langPrimary = langLower.substringBefore("-").substringBefore("_")
        if (tokens.any { it == langLower || it == langPrimary }) return true
    }

    val matchedOption = PREFERRED_AUDIO_LANGUAGE_OPTIONS.firstOrNull {
        it.codes.equals(cleaned, ignoreCase = true)
    }
    if (matchedOption != null && labelLower.isNotEmpty()) {
        if (matchedOption.matchHints.any { hint -> labelLower.contains(hint) }) return true
    }

    return labelLower.isNotEmpty() && tokens.any { token ->
        token.length >= 3 && labelLower.contains(token)
    }
}
