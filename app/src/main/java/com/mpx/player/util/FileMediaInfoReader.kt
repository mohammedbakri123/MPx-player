package com.mpx.player.util

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.playback.MediaAudioTrackInfo
import com.mpx.player.playback.MediaInfo
import com.mpx.player.playback.MediaVideoTrackInfo
import com.mpx.player.playback.SubtitleTrackInfo
import java.io.File
import java.util.Locale

/**
 * Reads [MediaInfo] for a local media file WITHOUT playing it, using
 * [MediaExtractor] with [MediaContainerMetadataHelper] fallback.
 */
object FileMediaInfoReader {

    fun preferredSourceFor(video: VideoFile): String =
        video.contentUri.ifBlank { video.path }

    fun readMediaInfo(context: Context, path: String): MediaInfo? {
        if (path.isBlank()) return null
        val normalizedPath = if (path.startsWith("file://")) {
            Uri.parse(path).path ?: return null
        } else {
            path
        }
        val isInitialContentUri = normalizedPath.startsWith("content://")
        if (!isInitialContentUri && !normalizedPath.startsWith("/")) return null

        var contentUri: Uri? = if (isInitialContentUri) Uri.parse(normalizedPath) else null
        var directFile: File? = null
        if (!isInitialContentUri) {
            val candidate = File(normalizedPath)
            if (candidate.isFile && candidate.canRead()) {
                directFile = candidate
            } else {
                contentUri = MediaContainerMetadataHelper.resolveRawPathToContentUri(context, normalizedPath)
                    ?: return null
            }
        }

        var contentMeta: ContentMetadata? = contentUri?.let {
            MediaContainerMetadataHelper.queryContentMetadata(context, it)
        }
        var displayName: String? = if (contentUri != null) {
            contentMeta?.displayName ?: fallbackNameFromPath(normalizedPath)
        } else {
            directFile?.name
        }
        var sizeBytes: Long? = if (contentUri != null) {
            contentMeta?.sizeBytes
        } else {
            directFile?.length()?.takeIf { it > 0L }
        }

        var videoTrack: MediaVideoTrackInfo? = null
        val audioTracks = mutableListOf<MediaAudioTrackInfo>()
        val subtitleTracks = mutableListOf<SubtitleTrackInfo>()
        var maxDurationMs: Long? = null

        val extractor = MediaExtractor()
        try {
            var extractorOpened = openExtractorSource(context, extractor, contentUri, directFile)
            if (!extractorOpened && contentUri == null && directFile != null) {
                val resolved = MediaContainerMetadataHelper.resolveRawPathToContentUri(
                    context,
                    directFile.absolutePath,
                )
                if (resolved != null) {
                    contentUri = resolved
                    directFile = null
                    contentMeta = MediaContainerMetadataHelper.queryContentMetadata(context, resolved)
                    if (contentMeta.displayName != null) displayName = contentMeta.displayName
                    if (contentMeta.sizeBytes != null) sizeBytes = contentMeta.sizeBytes
                    extractorOpened = openExtractorSource(context, extractor, resolved, null)
                }
            }

            if (extractorOpened && extractor.trackCount > 0) {
                for (i in 0 until extractor.trackCount) {
                    val format = try {
                        extractor.getTrackFormat(i)
                    } catch (_: Exception) {
                        continue
                    }
                    val mime = try {
                        format.getString(MediaFormat.KEY_MIME)
                    } catch (_: Exception) {
                        null
                    } ?: continue
                    val durationUs = format.getLongOrNull(MediaFormat.KEY_DURATION)
                    if (durationUs != null && durationUs > 0L) {
                        val durationMs = durationUs / 1000L
                        if (maxDurationMs == null || durationMs > maxDurationMs) {
                            maxDurationMs = durationMs
                        }
                    }
                    when {
                        mime.startsWith("video/") -> {
                            if (videoTrack == null) {
                                videoTrack = MediaVideoTrackInfo(
                                    codec = codecFromMime(mime),
                                    width = format.getIntOrNull(MediaFormat.KEY_WIDTH),
                                    height = format.getIntOrNull(MediaFormat.KEY_HEIGHT),
                                    fps = format.getFrameRateOrNull(),
                                    bitrate = format.getBitrateOrNull(),
                                )
                            }
                        }
                        mime.startsWith("audio/") -> {
                            audioTracks.add(
                                MediaAudioTrackInfo(
                                    id = i,
                                    codec = codecFromMime(mime),
                                    channels = format.getIntOrNull(MediaFormat.KEY_CHANNEL_COUNT),
                                    bitrate = format.getBitrateOrNull(),
                                    sampleRate = format.getIntOrNull(MediaFormat.KEY_SAMPLE_RATE),
                                    language = format.getStringOrNull(MediaFormat.KEY_LANGUAGE),
                                    isSelected = false,
                                ),
                            )
                        }
                        isSubtitleMime(mime) -> {
                            subtitleTracks.add(
                                SubtitleTrackInfo(
                                    groupIndex = i,
                                    trackIndex = i,
                                    label = "Subtitle",
                                    language = format.getStringOrNull(MediaFormat.KEY_LANGUAGE).orEmpty(),
                                    isSelected = false,
                                    isExternal = false,
                                ),
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }

        val noTracksExtracted = videoTrack == null && audioTracks.isEmpty() && subtitleTracks.isEmpty()
        val needsEnrichment = noTracksExtracted ||
            maxDurationMs == null ||
            (videoTrack != null && (
                videoTrack.width == null ||
                    videoTrack.height == null ||
                    videoTrack.fps == null ||
                    videoTrack.bitrate == null
                )) ||
            displayName?.contains('.') != true

        val retrieverMeta = if (needsEnrichment) {
            MediaContainerMetadataHelper.readRetrieverMetadata(context, contentUri, directFile)
        } else {
            null
        }

        val finalDurationMs = maxDurationMs ?: retrieverMeta?.durationMs ?: contentMeta?.durationMs

        val mergedVideoTrack: MediaVideoTrackInfo? = when {
            videoTrack != null -> videoTrack.copy(
                width = videoTrack.width ?: retrieverMeta?.width ?: contentMeta?.width,
                height = videoTrack.height ?: retrieverMeta?.height ?: contentMeta?.height,
                fps = videoTrack.fps ?: retrieverMeta?.fps,
                bitrate = videoTrack.bitrate ?: retrieverMeta?.bitrate,
            )
            retrieverMeta?.hasVideo == true ||
                ((contentMeta?.width ?: 0) > 0 && (contentMeta?.height ?: 0) > 0 &&
                    MediaContainerMetadataHelper.isSourceReadable(context, contentUri, directFile)) -> {
                MediaVideoTrackInfo(
                    codec = null,
                    width = retrieverMeta?.width ?: contentMeta?.width,
                    height = retrieverMeta?.height ?: contentMeta?.height,
                    fps = retrieverMeta?.fps,
                    bitrate = retrieverMeta?.bitrate,
                )
            }
            else -> null
        }

        if (mergedVideoTrack == null &&
            audioTracks.isEmpty() &&
            subtitleTracks.isEmpty() &&
            retrieverMeta?.hasAudio != true
        ) {
            return null
        }

        val extension = extractExtension(
            displayName = displayName,
            fallbackMime = retrieverMeta?.mimeType ?: contentMeta?.mimeType,
        )

        return MediaInfo(
            title = displayName,
            format = extension,
            fileSize = sizeBytes,
            durationMs = finalDurationMs,
            videoTrack = mergedVideoTrack,
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
        )
    }

    private fun openExtractorSource(
        context: Context,
        extractor: MediaExtractor,
        contentUri: Uri?,
        directFile: File?,
    ): Boolean {
        if (contentUri != null) {
            try {
                val openedByFd = context.contentResolver
                    .openFileDescriptor(contentUri, "r")
                    ?.use { pfd ->
                        extractor.setDataSource(pfd.fileDescriptor)
                        true
                    } ?: false
                if (openedByFd) return true
            } catch (_: Exception) {
            }
            return try {
                extractor.setDataSource(context, contentUri, null)
                true
            } catch (_: Exception) {
                false
            }
        }
        if (directFile != null) {
            return try {
                extractor.setDataSource(directFile.absolutePath)
                true
            } catch (_: Exception) {
                false
            }
        }
        return false
    }

    private fun fallbackNameFromPath(path: String): String? =
        if (path.startsWith("/")) {
            File(path).name.takeIf { it.isNotBlank() }
        } else {
            null
        }

    internal fun codecFromMime(mime: String): String? {
        val subtype = mime.substringAfter('/', "").lowercase(Locale.US)
        if (subtype.isBlank()) return null
        return when (subtype) {
            "mp4a-latm" -> "aac"
            "mpeg" -> "mp3"
            "eac3-joc" -> "eac3"
            "vnd.dts" -> "dts"
            "vnd.dts.hd" -> "dtshd"
            "true-hd" -> "truehd"
            "x-vnd.on2.vp8" -> "vp8"
            "x-vnd.on2.vp9" -> "vp9"
            "mp4v-es" -> "mp4v"
            else -> subtype
        }
    }

    internal fun isSubtitleMime(mime: String): Boolean {
        val lower = mime.lowercase(Locale.US)
        return lower.startsWith("text/") ||
            lower == "application/x-subrip" ||
            lower == "application/x-ssa" ||
            lower == "application/x-ass" ||
            lower == "application/vobsub" ||
            lower == "application/pgs" ||
            lower == "application/ttml+xml" ||
            lower == "application/x-mp4-vtt" ||
            lower == "application/x-mp4-cea-608"
    }

    internal fun extractExtension(displayName: String?, fallbackMime: String? = null): String? {
        val fromName = displayName
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.US)
            ?.takeIf { it.isNotBlank() }
        return fromName ?: formatFromContainerMime(fallbackMime)
    }

    internal fun formatFromContainerMime(mime: String?): String? {
        val subtype = mime?.substringAfter('/', "")?.lowercase(Locale.US)?.trim()
            ?.takeIf { it.isNotBlank() } ?: return null
        return when (subtype) {
            "x-matroska", "matroska" -> "mkv"
            "mp4" -> "mp4"
            "webm" -> "webm"
            "x-msvideo", "avi" -> "avi"
            "mp2t", "mp2ts" -> "ts"
            "3gpp" -> "3gp"
            "quicktime" -> "mov"
            "x-flv" -> "flv"
            "x-ms-wmv" -> "wmv"
            "ogg" -> "ogg"
            "mpeg" -> "mpg"
            else -> null
        }
    }

    private fun MediaFormat.getStringOrNull(key: String): String? =
        try {
            getString(key)
        } catch (_: Exception) {
            null
        }

    private fun MediaFormat.getIntOrNull(key: String): Int? =
        if (containsKey(key)) {
            try {
                getInteger(key)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

    private fun MediaFormat.getFrameRateOrNull(): Double? {
        if (!containsKey(MediaFormat.KEY_FRAME_RATE)) return null
        try {
            val f = getFloat(MediaFormat.KEY_FRAME_RATE)
            if (f > 0f) return f.toDouble()
        } catch (_: Exception) {
        }
        return try {
            val i = getInteger(MediaFormat.KEY_FRAME_RATE)
            if (i > 0) i.toDouble() else null
        } catch (_: Exception) {
            null
        }
    }

    private fun MediaFormat.getBitrateOrNull(): Long? =
        getIntOrNull(MediaFormat.KEY_BIT_RATE)?.takeIf { it > 0 }?.toLong()
            ?: getLongOrNull(MediaFormat.KEY_BIT_RATE)?.takeIf { it > 0L }

    private fun MediaFormat.getLongOrNull(key: String): Long? =
        if (containsKey(key)) {
            try {
                getLong(key)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
}
