package com.mpx.player.playback.engine

import android.util.Log
import com.mpx.player.util.SubtitleUtils
import java.io.File

/**
 * Handles subtitle character-encoding detection, mpv `sub-codepage` verification,
 * and UTF-8 temp-file transcoding (for encodings such as Windows-1256 where libmpv's
 * runtime codepage property is unreliable), as well as cleanup of transcoded temp files.
 */
internal class MpvSubtitleCodepageHelper(
    private val core: MpvCoreEngine,
) {
    companion object {
        private const val TAG = "MpvPlayerEngine"
    }

    private val transcodedTempFiles = mutableSetOf<String>()

    fun applySubtitleCodepage(codepage: String?, name: String): Boolean {
        val target = codepage ?: "auto"
        core.setRuntimeProperty("sub-codepage", target)
        val actual = try {
            core.port.getPropertyString("sub-codepage")
        } catch (e: Exception) {
            Log.w(TAG, "sub-codepage read-back failed for $name", e)
            null
        }
        val ok = actual == target
        if (ok) {
            Log.i(TAG, "sub-codepage set to $target for $name")
        } else {
            Log.w(TAG, "sub-codepage set to $target rejected for $name (reads back as $actual)")
        }
        return ok
    }

    fun uriToSubAdd(
        rawUri: String?,
        resolvedUri: String,
        name: String,
        storedCodepage: String?,
    ): String {
        val codepage = storedCodepage
            ?: rawUri?.let { SubtitleUtils.codepageFor(core.context, it, null) }
        if (codepage == "cp1256") {
            val tempPath = rawUri?.let { transcodeToUtf8IfNeeded(it, name, codepage) }
            if (tempPath != null) {
                applySubtitleCodepage(null, name)
                core.fdOpener.closeFds(listOf(resolvedUri))
                return "file://$tempPath"
            }
        }
        val setOk = applySubtitleCodepage(codepage, name)
        if (codepage != null && !setOk) {
            val tempPath = rawUri?.let { transcodeToUtf8IfNeeded(it, name, codepage) }
            if (tempPath != null) {
                applySubtitleCodepage(null, name)
                core.fdOpener.closeFds(listOf(resolvedUri))
                return "file://$tempPath"
            }
        }
        return resolvedUri
    }

    private fun transcodeToUtf8IfNeeded(rawUri: String?, name: String, codepage: String?): String? {
        if (codepage == null || rawUri == null) return null
        val path = SubtitleUtils.transcodeSubtitleToUtf8(core.context, rawUri, name) ?: return null
        transcodedTempFiles.add(path)
        Log.i(TAG, "Transcoded $name to UTF-8 copy at $path (sub-codepage set was rejected)")
        return path
    }

    fun deleteTranscodedTempFiles() {
        if (transcodedTempFiles.isEmpty()) return
        for (path in transcodedTempFiles) {
            try {
                if (!File(path).delete()) Log.w(TAG, "Could not delete transcoded subtitle temp file $path")
            } catch (e: Exception) {
                Log.w(TAG, "Could not delete transcoded subtitle temp file $path", e)
            }
        }
        transcodedTempFiles.clear()
    }
}

internal data class PendingSubtitle(
    val uri: String,
    val flag: String,
    val title: String? = null,
    val codepage: String? = null,
    val rawUri: String? = null,
)

internal data class PendingSubtitles(
    val mediaUri: String,
    val mediaId: String,
    val subtitles: List<PendingSubtitle>,
)
