package com.mpx.player.network

import android.util.Log
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class YouTubeQualityOption(
    val label: String,
    val videoUrl: String,
    val audioUrl: String? = null,
    val isAudioOnly: Boolean = false,
)

data class ExtractedYouTubeMedia(
    val title: String,
    val uploaderName: String,
    val durationMs: Long,
    val options: List<YouTubeQualityOption>,
)

/**
 * Lightweight, F-Droid-friendly YouTube stream extractor backed by NewPipeExtractor.
 * Extracts direct playable video/audio stream URLs so libmpv can stream YouTube videos
 * (including adaptive 1080p/1440p/4K video + audio pairs and audio-only) without yt-dlp/Python.
 */
object YouTubeStreamExtractor {
    private const val TAG = "YouTubeExtractor"
    internal const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:153.0) Gecko/20100101 Firefox/153.0"

    private val YOUTUBE_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
        "youtube-nocookie.com",
        "www.youtube-nocookie.com",
    )

    @Volatile
    private var initialized = false

    fun isYouTubeUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        val withoutScheme = if ("://" in trimmed) trimmed.substringAfter("://") else trimmed
        val host = withoutScheme
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .substringBefore(":")
            .lowercase()
            .trim()
        return host in YOUTUBE_HOSTS
    }

    internal fun normalizeUrl(url: String): String {
        val trimmed = url.trim()
        return if ("://" in trimmed) trimmed else "https://$trimmed"
    }

    internal fun isVisionOsStreamUrl(uri: String): Boolean =
        YoutubeParsingHelper.isVisionOsStreamingUrl(uri) ||
            uri.contains("c=VISIONOS", ignoreCase = true) ||
            uri.contains("/c/VISIONOS", ignoreCase = true)

    internal fun streamUserAgentFor(uri: String): String? {
        if (!uri.contains(".googlevideo.com", ignoreCase = true)) return null
        return if (isVisionOsStreamUrl(uri)) {
            YoutubeParsingHelper.getVisionOsUserAgent(null)
        } else {
            USER_AGENT
        }
    }

    internal fun streamReferrerFor(uri: String): String? {
        if (!uri.contains(".googlevideo.com", ignoreCase = true)) return null
        // Native visionOS client requests must not send a web Referer;
        // web client streams expect youtube.com as Referer.
        return if (isVisionOsStreamUrl(uri)) "" else "https://www.youtube.com/"
    }

    private fun ensureInit() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                NewPipe.init(HttpUrlConnectionDownloader)
                initialized = true
            }
        }
    }

    fun extract(url: String): Result<ExtractedYouTubeMedia> = runCatching {
        ensureInit()
        val info = StreamInfo.getInfo(ServiceList.YouTube, normalizeUrl(url))
        val title = info.name?.ifBlank { null } ?: "YouTube Video"
        val uploader = info.uploaderName?.ifBlank { null } ?: "YouTube"
        val durationMs = if (info.duration > 0L) info.duration * 1000L else 0L

        val bestAudio = info.audioStreams
            .filter { it.isUrl && !it.content.isNullOrBlank() }
            .sortedWith(
                compareByDescending<org.schabi.newpipe.extractor.stream.AudioStream> {
                    it.format?.suffix.equals("m4a", ignoreCase = true) ||
                        it.format?.suffix.equals("webm", ignoreCase = true)
                }.thenByDescending { it.averageBitrate },
            )
            .firstOrNull()
        val bestAudioUrl = bestAudio?.content

        val byResolution = LinkedHashMap<String, YouTubeQualityOption>()

        // 1. Prefer high-resolution adaptive video-only streams paired with best audio
        if (!bestAudioUrl.isNullOrBlank()) {
            info.videoOnlyStreams
                .filter { it.isUrl && !it.content.isNullOrBlank() && !it.resolution.isNullOrBlank() }
                .sortedWith(
                    compareByDescending<VideoStream> { parseResolutionHeight(it.resolution) }
                        .thenByDescending { it.fps }
                        .thenByDescending { it.format?.suffix.equals("mp4", ignoreCase = true) },
                )
                .forEach { vs ->
                    val label = formatResolutionLabel(vs)
                    if (!byResolution.containsKey(label)) {
                        byResolution[label] = YouTubeQualityOption(
                            label = label,
                            videoUrl = vs.content,
                            audioUrl = bestAudioUrl,
                            isAudioOnly = false,
                        )
                    }
                }
        }

        // 2. Include muxed streams (fallback / 360p-720p single-URL streams)
        info.videoStreams
            .filter { it.isUrl && !it.content.isNullOrBlank() && !it.resolution.isNullOrBlank() }
            .sortedByDescending { parseResolutionHeight(it.resolution) }
            .forEach { vs ->
                val label = formatResolutionLabel(vs)
                if (!byResolution.containsKey(label)) {
                    byResolution[label] = YouTubeQualityOption(
                        label = label,
                        videoUrl = vs.content,
                        audioUrl = null,
                        isAudioOnly = false,
                    )
                }
            }

        val options = byResolution.values
            .sortedByDescending { parseResolutionHeight(it.label) }
            .toMutableList()

        // 3. HLS fallback (essential for YouTube Live streams)
        if (options.isEmpty() && !info.hlsUrl.isNullOrBlank()) {
            options.add(
                YouTubeQualityOption(
                    label = "Auto (HLS)",
                    videoUrl = info.hlsUrl,
                    audioUrl = null,
                    isAudioOnly = false,
                ),
            )
        }

        // 4. Audio-only option
        if (!bestAudioUrl.isNullOrBlank()) {
            val bitrateLabel = if (bestAudio.averageBitrate > 0) " (${bestAudio.averageBitrate} kbps)" else ""
            options.add(
                YouTubeQualityOption(
                    label = "Audio Only$bitrateLabel",
                    videoUrl = bestAudioUrl,
                    audioUrl = null,
                    isAudioOnly = true,
                ),
            )
        }

        if (options.isEmpty()) {
            error("No playable streams found for this YouTube link")
        }

        ExtractedYouTubeMedia(
            title = title,
            uploaderName = uploader,
            durationMs = durationMs,
            options = options,
        )
    }.onFailure { err ->
        Log.w(TAG, "YouTube extraction failed for $url", err)
    }

    private fun parseResolutionHeight(resolution: String?): Int {
        if (resolution.isNullOrBlank()) return 0
        val digits = resolution.takeWhile { it.isDigit() }
        return digits.toIntOrNull() ?: 0
    }

    private fun formatResolutionLabel(vs: VideoStream): String {
        val base = vs.resolution.trim()
        return if (vs.fps > 30 && !base.contains("60")) "${base}60" else base
    }

    private object HttpUrlConnectionDownloader : Downloader() {
        @Throws(IOException::class, ReCaptchaException::class)
        override fun execute(request: Request): Response {
            val conn = (URL(request.url()).openConnection() as HttpURLConnection).apply {
                requestMethod = request.httpMethod()
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                request.headers().forEach { (key, values) ->
                    if (values.isNotEmpty()) {
                        val sep = if (key.equals("Cookie", ignoreCase = true)) "; " else ", "
                        setRequestProperty(key, values.joinToString(sep))
                    }
                }
            }
            try {
                val bodyBytes = request.dataToSend()
                if (bodyBytes != null && bodyBytes.isNotEmpty()) {
                    conn.doOutput = true
                    conn.outputStream.use { it.write(bodyBytes) }
                }
                val code = conn.responseCode
                if (code == 429) {
                    throw ReCaptchaException("reCaptcha Challenge requested", request.url())
                }
                val stream = if (code in 200..399) conn.inputStream else conn.errorStream
                val responseBody = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                val cleanHeaders = LinkedHashMap<String, List<String>>()
                conn.headerFields?.forEach { (k, v) ->
                    if (k != null && v != null) cleanHeaders[k] = v
                }
                return Response(
                    code,
                    conn.responseMessage ?: "",
                    cleanHeaders,
                    responseBody,
                    conn.url?.toString() ?: request.url(),
                )
            } finally {
                conn.disconnect()
            }
        }
    }
}
