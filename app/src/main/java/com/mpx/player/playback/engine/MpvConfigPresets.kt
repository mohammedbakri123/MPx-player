package com.mpx.player.playback.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Built-in and user-created `mpv.conf` preset profiles for MPx Player.
 * Every built-in option uses valid libmpv syntax safe for Android GPUs and MediaCodec.
 */
data class MpvConfigPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val conf: String,
    val isCustom: Boolean = false,
)

object MpvConfigPresets {
    private const val PREFS_NAME = "mpx_mpv_custom_profiles"
    private const val KEY_PROFILES = "profiles_json"

    val builtIn: List<MpvConfigPreset> = listOf(
        MpvConfigPreset(
            id = "extreme_power_saver",
            title = "Extreme Power Saver",
            subtitle = "Lowest battery drain, minimal GPU/CPU load",
            conf = """
                # Extreme Power Saver — minimum GPU/CPU draw & max battery life
                profile=fast
                hwdec=mediacodec
                hwdec-codecs=all
                vo=gpu
                scale=bilinear
                cscale=bilinear
                dscale=bilinear
                sws-fast=yes
                deband=no
                hdr-compute-peak=no
                dither-depth=no
                interpolation=no
                vd-lavc-fast=yes
                vd-lavc-skiploopfilter=nonref
                cache=yes
                demuxer-max-bytes=24MiB
                demuxer-max-back-bytes=8MiB
            """.trimIndent(),
        ),
        MpvConfigPreset(
            id = "performance",
            title = "Performance",
            subtitle = "Light GPU scaling with generous 150 MiB cache",
            conf = """
                # Performance — light GPU scaling & smooth high-bitrate playback
                profile=fast
                hwdec=mediacodec
                hwdec-codecs=all
                vo=gpu
                scale=bilinear
                cscale=bilinear
                dscale=bilinear
                sws-fast=yes
                hdr-compute-peak=no
                cache=yes
                demuxer-max-bytes=150MiB
                demuxer-max-back-bytes=75MiB
            """.trimIndent(),
        ),
        MpvConfigPreset(
            id = "balanced",
            title = "Balanced",
            subtitle = "Crisp spline36/mitchell scaling with low battery impact",
            conf = """
                # Balanced — sharp scaling with low battery draw
                profile=fast
                hwdec=mediacodec
                hwdec-codecs=all
                vo=gpu
                scale=spline36
                cscale=bilinear
                dscale=mitchell
                correct-downscaling=yes
                hdr-compute-peak=no
                cache=yes
                demuxer-max-bytes=100MiB
                demuxer-max-back-bytes=50MiB
            """.trimIndent(),
        ),
        MpvConfigPreset(
            id = "high_quality",
            title = "High Quality",
            subtitle = "Sharper scaling, deband & BT.2446a HDR tone mapping",
            conf = """
                # High Quality / Cinema — flagship GPU scaling, deband & HDR tone mapping
                vo=gpu
                hwdec=mediacodec-copy
                hwdec-codecs=all
                scale=ewa_lanczos
                cscale=spline36
                dscale=mitchell
                correct-downscaling=yes
                deband=yes
                tone-mapping=bt.2446a
                cache=yes
                demuxer-max-bytes=150MiB
                demuxer-max-back-bytes=75MiB
            """.trimIndent(),
        ),
        MpvConfigPreset(
            id = "anime",
            title = "Anime (10-bit)",
            subtitle = "Deband & ASS subtitle tuning for 10-bit HEVC anime",
            conf = """
                # Anime (10-bit & Deband) — clean gradients & crisp ASS subtitles
                vo=gpu
                hwdec=mediacodec-copy
                hwdec-codecs=all
                scale=spline36
                cscale=spline36
                dscale=mitchell
                deband=yes
                deband-iterations=2
                deband-threshold=48
                deband-range=16
                sub-ass-vsfilter-blur-compat=yes
                cache=yes
                demuxer-max-bytes=150MiB
                demuxer-max-back-bytes=75MiB
            """.trimIndent(),
        ),
        MpvConfigPreset(
            id = "streaming",
            title = "Streaming",
            subtitle = "Aggressive readahead cache for YouTube & WebDAV",
            conf = """
                # Streaming / Network — aggressive cache & readahead for smooth streams
                profile=fast
                hwdec=mediacodec
                hwdec-codecs=all
                vo=gpu
                scale=bilinear
                cscale=bilinear
                dscale=bilinear
                cache=yes
                cache-secs=60
                demuxer-max-bytes=150MiB
                demuxer-max-back-bytes=75MiB
                demuxer-readahead-secs=30
                demuxer-seekable-cache=yes
            """.trimIndent(),
        ),
        MpvConfigPreset(
            id = "constant_seeking",
            title = "Constant Seeking",
            subtitle = "Instant keyframe seeks & huge forward/back RAM buffer",
            conf = """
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
            """.trimIndent(),
        ),
    )

    fun loadCustomProfiles(context: Context): List<MpvConfigPreset> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PROFILES, null)
            ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val title = obj.optString("title", "").trim()
                    val conf = obj.optString("conf", "")
                    if (title.isNotEmpty()) {
                        add(
                            MpvConfigPreset(
                                id = obj.optString("id", UUID.randomUUID().toString()),
                                title = title,
                                subtitle = obj.optString("subtitle", "Custom profile"),
                                conf = conf,
                                isCustom = true,
                            ),
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomProfiles(context: Context, profiles: List<MpvConfigPreset>) {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("title", p.title)
                    put("subtitle", p.subtitle)
                    put("conf", p.conf)
                },
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILES, arr.toString())
            .apply()
    }

    fun addOrUpdateCustomProfile(
        context: Context,
        title: String,
        subtitle: String,
        conf: String,
    ): List<MpvConfigPreset> {
        val existing = loadCustomProfiles(context).toMutableList()
        val cleanTitle = title.trim().ifBlank { "Custom Profile" }
        val cleanSubtitle = subtitle.trim().ifBlank { "Custom mpv.conf profile" }
        val idx = existing.indexOfFirst { it.title.equals(cleanTitle, ignoreCase = true) }
        val entry = MpvConfigPreset(
            id = if (idx >= 0) existing[idx].id else "custom_${UUID.randomUUID()}",
            title = cleanTitle,
            subtitle = cleanSubtitle,
            conf = conf,
            isCustom = true,
        )
        if (idx >= 0) existing[idx] = entry else existing.add(0, entry)
        saveCustomProfiles(context, existing)
        return existing
    }

    fun deleteCustomProfile(context: Context, id: String): List<MpvConfigPreset> {
        val updated = loadCustomProfiles(context).filterNot { it.id == id }
        saveCustomProfiles(context, updated)
        return updated
    }

    fun exportSingleProfileJson(preset: MpvConfigPreset): String {
        return JSONObject().apply {
            put("format", "mpx-mpv-profile")
            put("version", 1)
            put("title", preset.title)
            put("subtitle", preset.subtitle)
            put("conf", preset.conf)
        }.toString(2)
    }

    fun exportProfilesBundleJson(profiles: List<MpvConfigPreset>): String {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("title", p.title)
                    put("subtitle", p.subtitle)
                    put("conf", p.conf)
                },
            )
        }
        return JSONObject().apply {
            put("format", "mpx-mpv-profiles")
            put("version", 1)
            put("profiles", arr)
        }.toString(2)
    }

    /**
     * Imports one or more profiles from a JSON profile/bundle file, OR falls back to
     * importing a plain text `.conf` file as a custom profile.
     */
    fun parseImportedProfiles(rawText: String, fallbackName: String = "Imported Profile"): List<MpvConfigPreset> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("{")) {
            val parsed = runCatching {
                val obj = JSONObject(trimmed)
                when {
                    obj.has("profiles") -> {
                        val arr = obj.getJSONArray("profiles")
                        buildList {
                            for (i in 0 until arr.length()) {
                                val item = arr.getJSONObject(i)
                                val title = item.optString("title", "").trim()
                                val conf = item.optString("conf", "")
                                if (title.isNotEmpty() && conf.isNotBlank()) {
                                    add(
                                        MpvConfigPreset(
                                            id = "custom_${UUID.randomUUID()}",
                                            title = title,
                                            subtitle = item.optString("subtitle", "Imported profile"),
                                            conf = conf,
                                            isCustom = true,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    obj.has("conf") -> {
                        val title = obj.optString("title", fallbackName).trim().ifBlank { fallbackName }
                        val conf = obj.optString("conf", "")
                        if (conf.isNotBlank()) {
                            listOf(
                                MpvConfigPreset(
                                    id = "custom_${UUID.randomUUID()}",
                                    title = title,
                                    subtitle = obj.optString("subtitle", "Imported profile"),
                                    conf = conf,
                                    isCustom = true,
                                ),
                            )
                        } else emptyList()
                    }
                    else -> emptyList()
                }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) return parsed
        }

        // Plain mpv.conf text fallback
        if (MpvConfigSync.parseMpvConf(trimmed).isNotEmpty()) {
            return listOf(
                MpvConfigPreset(
                    id = "custom_${UUID.randomUUID()}",
                    title = fallbackName.substringBeforeLast('.').ifBlank { "Imported Profile" },
                    subtitle = "Imported mpv.conf",
                    conf = trimmed,
                    isCustom = true,
                ),
            )
        }
        return emptyList()
    }

    fun findMatchingPresetId(confText: String, allPresets: List<MpvConfigPreset>): String? {
        val normalized = confText.trim()
        if (normalized.isEmpty()) return null
        return allPresets.firstOrNull { it.conf.trim() == normalized }?.id
    }
}
