package com.mpx.player.playback.engine

import android.util.Log
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.SUBTITLE_LANGUAGE_OFF
import com.mpx.player.domain.settings.matchesPreferredLanguage
import com.mpx.player.playback.ExternalSubtitle
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.SubtitleTrackInfo
import com.mpx.player.playback.shouldRenderRoundedSubtitleOverlay
import com.mpx.player.playback.subtitleMpvOptions
import com.mpx.player.util.SubtitleUtils
import java.io.File

/**
 * Subtitle rendering, track pinning, external subtitle confirmation (#332),
 * and dynamic subtitle replacement under libmpv.
 *
 * Delegates codepage detection, `sub-codepage` verification, and UTF-8 temp-file
 * transcoding to [MpvSubtitleCodepageHelper].
 */
internal class MpvSubtitleRenderer(
    private val core: MpvCoreEngine,
    private val trackSelection: MpvTrackSelection,
) {

    companion object {
        private const val TAG = "MpvPlayerEngine"
        private const val SUBTITLE_CONFIRMATION_TIMEOUT_MS = 5_000L

        internal fun applySubtitleSettingsTo(
            core: MpvCoreEngine,
            settings: AppSettings,
            primaryIsImage: Boolean = false,
            secondaryIsImage: Boolean = false,
        ) {
            if (!core.mpvInitialized || core.isReleased) return
            try {
                val options = subtitleMpvOptions(settings)
                val primaryVisibility = if (shouldRenderRoundedSubtitleOverlay(settings, isImageSubtitle = primaryIsImage)) {
                    "no"
                } else {
                    "yes"
                }
                val secondaryVisibility = if (shouldRenderRoundedSubtitleOverlay(settings, isImageSubtitle = secondaryIsImage)) {
                    "no"
                } else {
                    "yes"
                }
                options.forEach { (key, value) ->
                    if (key == "sub-visibility") {
                        core.setRuntimeProperty(key, primaryVisibility)
                    } else {
                        core.setRuntimeProperty(key, value)
                    }
                }
                core.setRuntimeProperty("secondary-sub-visibility", secondaryVisibility)
                Log.d(
                    TAG,
                    "Applied subtitle settings: sub-visibility=$primaryVisibility, " +
                        "secondary-sub-visibility=$secondaryVisibility, " +
                        "sub-font=${options["sub-font"]}, sub-font-size=${options["sub-font-size"]}, " +
                        "sub-color=${options["sub-color"]}, sub-border-color=${options["sub-border-color"]}, " +
                        "sub-border-size=${options["sub-border-size"]}, sub-back-color=${options["sub-back-color"]}, " +
                        "sub-ass-override=${options["sub-ass-override"] ?: "default"}, " +
                        "sub-delay=${options["sub-delay"]}, sub-speed=${options["sub-speed"]}",
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed applying subtitle settings to mpv", e)
            }
        }

        internal fun isUsableSubtitleUri(uri: String): Boolean = when {
            uri.startsWith("fd://") -> true
            uri.startsWith("content://") -> false
            uri.startsWith("http://") || uri.startsWith("https://") -> true
            else -> File(uri.removePrefix("file://")).exists()
        }

        internal fun isSameExternalSubtitle(a: ExternalSubtitle, b: ExternalSubtitle): Boolean {
            if (a.name != b.name) return false
            return a.uri == b.uri || a.uri.startsWith("fd://") || b.uri.startsWith("fd://")
        }
    }

    private val codepageHelper = MpvSubtitleCodepageHelper(core)

    @Volatile
    private var lastSubtitleSettings: AppSettings? = null

    @Volatile
    private var pendingExternalPin: Boolean = false

    @Volatile
    private var rememberedExternalPick: RememberedExternalPick? = null

    @Volatile
    private var pendingSubtitleConfirmation: PendingSubtitleConfirmation? = null

    private data class PendingSubtitleConfirmation(val mediaId: String)

    private data class RememberedExternalPick(val mediaId: String, val name: String, val uri: String)

    private val subtitleConfirmationTimeout = Runnable {
        val pending = pendingSubtitleConfirmation ?: return@Runnable
        pendingSubtitleConfirmation = null
        pendingExternalPin = false
        rememberedExternalPick = null
        Log.d(TAG, "External subtitle confirmation timed out for ${pending.mediaId}: track never appeared, remembered pick cleared")
        core.listener?.onExternalSubtitleConfirmed(pending.mediaId, false)
    }

    fun applySubtitleSettings(settings: AppSettings) {
        lastSubtitleSettings = settings
        applySubtitleSettingsTo(
            core = core,
            settings = settings,
            primaryIsImage = trackSelection.isSelectedSubtitleImage(secondary = false),
            secondaryIsImage = trackSelection.isSelectedSubtitleImage(secondary = true),
        )
    }

    /**
     * Re-applies the last pushed subtitle settings (or saved settings if none
     * have been pushed yet) so ASS override mode and styling options are active
     * before an ASS/SSA track renders.
     */
    fun reapplySubtitleSettings() {
        if (!core.mpvInitialized || core.isReleased) return
        val settings = lastSubtitleSettings ?: core.loadSavedSubtitleSettings()
        applySubtitleSettingsTo(
            core = core,
            settings = settings,
            primaryIsImage = trackSelection.isSelectedSubtitleImage(secondary = false),
            secondaryIsImage = trackSelection.isSelectedSubtitleImage(secondary = true),
        )
    }

    private fun syncSubtitleVisibilityForActiveTracks() {
        if (!core.mpvInitialized || core.isReleased) return
        val settings = lastSubtitleSettings ?: core.loadSavedSubtitleSettings()
        val primaryVisibility = if (shouldRenderRoundedSubtitleOverlay(
                settings = settings,
                isImageSubtitle = trackSelection.isSelectedSubtitleImage(secondary = false),
            )
        ) {
            "no"
        } else {
            "yes"
        }
        val secondaryVisibility = if (shouldRenderRoundedSubtitleOverlay(
                settings = settings,
                isImageSubtitle = trackSelection.isSelectedSubtitleImage(secondary = true),
            )
        ) {
            "no"
        } else {
            "yes"
        }
        core.setRuntimeProperty("sub-visibility", primaryVisibility)
        core.setRuntimeProperty("secondary-sub-visibility", secondaryVisibility)
    }

    private fun armSubtitleConfirmation(mediaId: String) {
        core.mainHandler.removeCallbacks(subtitleConfirmationTimeout)
        pendingSubtitleConfirmation = PendingSubtitleConfirmation(mediaId)
        core.mainHandler.postDelayed(subtitleConfirmationTimeout, SUBTITLE_CONFIRMATION_TIMEOUT_MS)
    }

    private fun confirmPendingSubtitle(success: Boolean) {
        val pending = pendingSubtitleConfirmation ?: return
        if (pending.mediaId != core.activeMediaId) return
        pendingSubtitleConfirmation = null
        core.mainHandler.removeCallbacks(subtitleConfirmationTimeout)
        core.mainHandler.post {
            core.listener?.onExternalSubtitleConfirmed(pending.mediaId, success)
        }
    }

    fun onLoadStarted() {
        pendingExternalPin = false
    }

    fun onLoadTargetResolved(mediaId: String) {
        if (rememberedExternalPick?.mediaId != mediaId) {
            rememberedExternalPick = null
        }
    }

    fun clearRememberedExternalPick() {
        rememberedExternalPick = null
        pendingExternalPin = false
    }

    fun onTrackListChanged() {
        val hadPendingPin = pendingExternalPin
        val result = reapplyRememberedPick()
        if (hadPendingPin && result.confirms) {
            pendingExternalPin = false
            confirmPendingSubtitle(true)
        }
        syncSubtitleVisibilityForActiveTracks()
        core.mainHandler.post {
            core.listener?.onTracksChanged()
        }
    }

    fun onFileLoaded() {
        reapplySubtitleSettings()
        val pending = core.pendingSubtitles
        core.pendingSubtitles = null
        if (pending != null) {
            val matches = core.activeMediaUri == null ||
                MpvCoreEngine.isPathMatch(pending.mediaUri, core.activeMediaUri) ||
                pending.mediaUri == core.getCurrentQueue().getOrNull(core.getCurrentMediaIndex())?.uri
            if (matches) {
                dispatchSubAddBatch(
                    mediaId = pending.mediaId,
                    entries = pending.subtitles,
                )
            } else {
                Log.w(TAG, "Dropping stale pending subtitles for ${pending.mediaUri} (active: ${core.activeMediaUri})")
                core.fdOpener.closeFds(pending.subtitles.map { it.uri })
            }
        } else {
            autoSelectEmbeddedSubtitle()
        }
    }

    private fun autoSelectEmbeddedSubtitle() {
        try {
            val subPref = core.loadSavedSubtitleSettings().preferredSubtitleLanguage.trim()
            if (subPref.equals(SUBTITLE_LANGUAGE_OFF, ignoreCase = true)) {
                core.setRuntimeProperty("sid", "no")
                return
            }
            val tracks = trackSelection.getSubtitleTracks()
            val preferredTrack = if (subPref.isNotEmpty()) {
                tracks.firstOrNull { !it.isExternal && matchesPreferredLanguage(subPref, it.language, it.label) }
                    ?: tracks.firstOrNull { matchesPreferredLanguage(subPref, it.language, it.label) }
            } else {
                null
            }
            if (preferredTrack != null && !preferredTrack.isSelected) {
                trackSelection.selectSubtitleTrack(preferredTrack.groupIndex, preferredTrack.trackIndex)
            } else if (tracks.none { it.isSelected }) {
                val candidate = tracks.firstOrNull { it.isDefault && !it.isExternal }
                    ?: tracks.firstOrNull { !it.isExternal }
                if (candidate != null) {
                    trackSelection.selectSubtitleTrack(candidate.groupIndex, candidate.trackIndex)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed auto-selecting a subtitle track", e)
        }
    }

    private fun dispatchSubAddBatch(
        mediaId: String,
        entries: List<PendingSubtitle>,
    ): Boolean {
        var issuedAny = false
        var lastIssuedExternal: PendingSubtitle? = null
        for ((i, sub) in entries.withIndex()) {
            if (!isUsableSubtitleUri(sub.uri)) {
                Log.w(TAG, "Skipping unusable subtitle ${sub.title ?: sub.uri} (${sub.uri})")
                continue
            }
            try {
                val subAddUri = codepageHelper.uriToSubAdd(sub.rawUri, sub.uri, sub.title ?: sub.uri, sub.codepage)
                if (sub.title != null) {
                    core.port.command("sub-add", subAddUri, sub.flag, sub.title)
                } else {
                    core.port.command("sub-add", subAddUri, sub.flag)
                }
                issuedAny = true
                if (sub.title != null) {
                    lastIssuedExternal = sub.copy(uri = subAddUri)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed adding subtitle ${sub.title ?: sub.uri}", e)
                core.fdOpener.closeFds(entries.drop(i + 1).map { it.uri })
                break
            }
        }
        if (issuedAny) {
            lastIssuedExternal?.let { lastExternal ->
                if (lastExternal.title != null) {
                    rememberedExternalPick = RememberedExternalPick(
                        mediaId = mediaId,
                        name = lastExternal.title,
                        uri = lastExternal.uri,
                    )
                }
            }
            pendingExternalPin = true
            armSubtitleConfirmation(mediaId)
            if (reapplyRememberedPick().confirms) {
                pendingExternalPin = false
                confirmPendingSubtitle(true)
            }
        }
        return issuedAny
    }

    private enum class ReapplyResult(val confirms: Boolean) {
        APPLIED(true),
        ALREADY_PINNED(true),
        COUNT_CONFIRMED(true),
        FALLBACK_APPLIED(false),
        NOT_PRESENT(false),
        BLOCKED(false),
        NOTHING_PENDING(false),
    }

    private fun reapplyRememberedPick(): ReapplyResult {
        val remembered = rememberedExternalPick
        if (remembered == null && !pendingExternalPin) return ReapplyResult.NOTHING_PENDING
        val tracks = try {
            trackSelection.getSubtitleTracks()
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading subtitle tracks for remembered pick", e)
            return ReapplyResult.NOT_PRESENT
        }
        if (remembered != null) {
            val candidates = tracks.filter { it.isExternal && it.label == remembered.name }
            val track = candidates.lastOrNull { it.isSelected } ?: candidates.lastOrNull()
            if (track != null) {
                if (tracks.any { it.isExternal && it.isSelected && it.trackIndex != track.trackIndex }) {
                    Log.d(TAG, "Remembered external subtitle '${remembered.name}' not re-applied: a different external track is selected")
                    return ReapplyResult.BLOCKED
                }
                val currentSid = try { core.port.getPropertyString("sid") } catch (_: Exception) { null }
                if (track.isSelected && currentSid == track.trackIndex.toString()) {
                    return ReapplyResult.ALREADY_PINNED
                }
                return try {
                    core.port.setPropertyString("sid", track.trackIndex.toString())
                    Log.d(TAG, "Remembered external subtitle '${remembered.name}': sid=${track.trackIndex} (was sid=$currentSid, selected=${track.isSelected})")
                    ReapplyResult.APPLIED
                } catch (e: Exception) {
                    Log.w(TAG, "Failed re-applying remembered external subtitle '${remembered.name}'", e)
                    ReapplyResult.NOT_PRESENT
                }
            }
            Log.d(TAG, "Remembered external subtitle '${remembered.name}' not in track-list by title yet (external tracks: ${tracks.count { it.isExternal }})")
        }
        val selected = tracks.firstOrNull { it.isExternal && it.isSelected }
            ?: return ReapplyResult.NOT_PRESENT
        val currentSid = try { core.port.getPropertyString("sid") } catch (_: Exception) { null }
        if (currentSid != selected.trackIndex.toString()) {
            try {
                core.port.setPropertyString("sid", selected.trackIndex.toString())
            } catch (e: Exception) {
                Log.w(TAG, "Failed pinning external subtitle selection", e)
                return ReapplyResult.NOT_PRESENT
            }
            Log.d(TAG, "External subtitle pin (fallback, no title match for '${remembered?.name}'): sid=${selected.trackIndex} (was sid=$currentSid, selected=${selected.isSelected})")
        }
        val mediaId = remembered?.mediaId ?: core.activeMediaId
        return if (allExpectedExternalTracksPresent(tracks, mediaId)) {
            Log.d(TAG, "External subtitle confirmed by count for $mediaId: ${tracks.count { it.isExternal }} external tracks present")
            ReapplyResult.COUNT_CONFIRMED
        } else {
            ReapplyResult.FALLBACK_APPLIED
        }
    }

    private fun allExpectedExternalTracksPresent(tracks: List<SubtitleTrackInfo>, mediaId: String?): Boolean {
        if (mediaId == null) return false
        val item = core.getCurrentQueue().firstOrNull { it.id == mediaId } ?: return false
        val expected = item.externalSubtitles.size + if (item.subtitleUri != null) 1 else 0
        if (expected == 0) return false
        return tracks.count { it.isExternal } >= expected
    }

    fun replaceMediaItem(index: Int, media: PlayableMedia): ReplaceMediaItemResult {
        val currentQueue = core.getCurrentQueue()
        if (index !in currentQueue.indices) {
            return ReplaceMediaItemResult.FAILED
        }
        val previous = currentQueue.getOrNull(index)
        val updated = currentQueue.toMutableList()
        updated[index] = media

        val pending = core.pendingLoad
        if (pending != null && index == pending.second) {
            core.pendingLoad = Triple(updated, pending.second, pending.third)
        }

        if (index != core.getCurrentMediaIndex()) {
            return ReplaceMediaItemResult.QUEUED
        }

        if (core.fileLoadedForCurrentItem) {
            val newExts = media.externalSubtitles.filter { rawExt ->
                previous?.externalSubtitles?.none { isSameExternalSubtitle(it, rawExt) } ?: true
            }
            val resolved = core.fdOpener.resolveExternalSubtitles(newExts)
            val entries = newExts.zip(resolved).map { (rawExt, resolvedExt) ->
                PendingSubtitle(
                    uri = resolvedExt.uri,
                    flag = "select",
                    title = rawExt.name,
                    codepage = rawExt.codepage,
                    rawUri = rawExt.uri,
                )
            }
            if (entries.isNotEmpty()) {
                reapplySubtitleSettings()
            }
            val issuedAny = dispatchSubAddBatch(mediaId = media.id, entries = entries)
            if (issuedAny) {
                return ReplaceMediaItemResult.ISSUED
            }
            return if (newExts.isEmpty()) {
                ReplaceMediaItemResult.ALREADY_ADDED
            } else {
                ReplaceMediaItemResult.FAILED
            }
        } else {
            val resolved = core.fdOpener.resolveSubtitlesOnly(media)
            val subs = mutableListOf<PendingSubtitle>()
            resolved.subtitleUri?.let { subUri ->
                subs.add(PendingSubtitle(uri = subUri, flag = "select"))
            }
            media.externalSubtitles.zip(resolved.externalSubtitles).forEach { (rawExt, ext) ->
                subs.add(
                    PendingSubtitle(
                        uri = ext.uri,
                        flag = "select",
                        title = ext.name,
                        codepage = SubtitleUtils.codepageFor(core.context, rawExt.uri, rawExt.codepage),
                        rawUri = rawExt.uri,
                    )
                )
            }
            core.pendingSubtitles?.let { core.fdOpener.closeFds(it.subtitles.map { sub -> sub.uri }) }
            core.pendingSubtitles = if (subs.isNotEmpty()) {
                PendingSubtitles(
                    mediaUri = core.activeMediaUri ?: media.uri,
                    mediaId = media.id,
                    subtitles = subs,
                )
            } else {
                null
            }
            return if (subs.isNotEmpty()) {
                ReplaceMediaItemResult.QUEUED
            } else {
                ReplaceMediaItemResult.FAILED
            }
        }
    }

    fun cleanupForStopOrRelease() {
        core.pendingSubtitles?.let { core.fdOpener.closeFds(it.subtitles.map { sub -> sub.uri }) }
        core.pendingSubtitles = null
        lastSubtitleSettings = null
        pendingExternalPin = false
        rememberedExternalPick = null
        pendingSubtitleConfirmation = null
        core.mainHandler.removeCallbacks(subtitleConfirmationTimeout)
        core.clearCachedSubtitleText()
        codepageHelper.deleteTranscodedTempFiles()
    }
}
