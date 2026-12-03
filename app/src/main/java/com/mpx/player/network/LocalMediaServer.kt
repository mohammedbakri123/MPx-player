package com.mpx.player.network

import android.content.Context
import android.net.Uri
import android.util.Log
import com.mpx.player.playback.PlayableMedia
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight zero-dependency local HTTP 1.1 byte-range server for streaming/casting
 * a local media file to TVs, VLC, Kodi, or browsers on the same Wi-Fi LAN (Tier 3).
 *
 * Pure JVM/Android sockets — keeps F-Droid builds 100% free of proprietary Cast SDK blobs.
 */
object LocalMediaServer {
    private const val TAG = "LocalMediaServer"

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var activeUrl: String? = null

    private val running = AtomicBoolean(false)
    private val executor = Executors.newCachedThreadPool()

    val currentStreamUrl: String?
        get() = if (running.get()) activeUrl else null

    fun start(context: Context, media: PlayableMedia): String? {
        stop()
        val ip = findLocalIpv4Address() ?: return null
        val appContext = context.applicationContext
        val ext = guessExtension(media)
        val mime = guessMimeType(ext, media.isVideo)

        return try {
            val socket = ServerSocket(0)
            val port = socket.localPort
            val url = "http://$ip:$port/stream.$ext"
            serverSocket = socket
            activeUrl = url
            running.set(true)

            executor.execute {
                while (running.get() && !socket.isClosed) {
                    try {
                        val client = socket.accept()
                        executor.execute { handleClient(appContext, client, media, mime) }
                    } catch (_: Exception) {
                        break
                    }
                }
            }
            Log.i(TAG, "Started LAN media server at $url")
            url
        } catch (e: Exception) {
            Log.w(TAG, "Failed starting LAN media server", e)
            stop()
            null
        }
    }

    fun stop() {
        running.set(false)
        activeUrl = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
    }

    private fun handleClient(
        context: Context,
        client: Socket,
        media: PlayableMedia,
        mimeType: String,
    ) {
        client.use { sock ->
            try {
                sock.soTimeout = 15_000
                val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val isHead = requestLine.startsWith("HEAD ", ignoreCase = true)
                var rangeHeader: String? = null
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = line.substringAfter(":").trim()
                    }
                }

                val opened = openMediaStream(context, media)
                if (opened == null) {
                    writeSimpleResponse(sock.getOutputStream(), "404 Not Found")
                    return
                }
                val (inputStream, totalLength) = opened
                inputStream.use { input ->
                    val out = sock.getOutputStream()
                    if (totalLength > 0L && rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                        val spec = rangeHeader.removePrefix("bytes=").substringBefore(",")
                        val start = spec.substringBefore("-").toLongOrNull()?.coerceIn(0L, totalLength - 1L) ?: 0L
                        val endRaw = spec.substringAfter("-", "")
                        val end = if (endRaw.isNotEmpty()) {
                            endRaw.toLongOrNull()?.coerceIn(start, totalLength - 1L) ?: (totalLength - 1L)
                        } else {
                            totalLength - 1L
                        }
                        val contentLength = (end - start) + 1L
                        val headers = buildString {
                            append("HTTP/1.1 206 Partial Content\r\n")
                            append("Content-Type: $mimeType\r\n")
                            append("Accept-Ranges: bytes\r\n")
                            append("Content-Range: bytes $start-$end/$totalLength\r\n")
                            append("Content-Length: $contentLength\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(headers.toByteArray(Charsets.UTF_8))
                        if (!isHead) {
                            skipFully(input, start)
                            copyRange(input, out, contentLength)
                        }
                        out.flush()
                    } else {
                        val headers = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: $mimeType\r\n")
                            append("Accept-Ranges: bytes\r\n")
                            if (totalLength > 0L) append("Content-Length: $totalLength\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(headers.toByteArray(Charsets.UTF_8))
                        if (!isHead) {
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                        out.flush()
                    }
                }
            } catch (_: Exception) {
                // Client disconnected or aborted seek; normal for media players
            }
        }
    }

    private fun openMediaStream(context: Context, media: PlayableMedia): Pair<InputStream, Long>? {
        media.filePath?.takeIf { it.isNotBlank() }?.let { path ->
            val file = File(path)
            if (file.exists() && file.isFile && file.canRead()) {
                return FileInputStream(file) to file.length()
            }
        }
        return try {
            val uri = Uri.parse(media.uri)
            val afd = context.contentResolver.openAssetFileDescriptor(uri, "r")
            if (afd != null) {
                val len = afd.length
                afd.createInputStream() to len
            } else {
                val stream = context.contentResolver.openInputStream(uri) ?: return null
                stream to -1L
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not open media stream for LAN server", e)
            null
        }
    }

    private fun skipFully(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val buf = ByteArray(16 * 1024)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                if (read <= 0) break
                remaining -= read
            }
        }
    }

    private fun copyRange(input: InputStream, out: OutputStream, length: Long) {
        var remaining = length
        val buf = ByteArray(64 * 1024)
        while (remaining > 0L) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val read = input.read(buf, 0, toRead)
            if (read <= 0) break
            out.write(buf, 0, read)
            remaining -= read
        }
    }

    private fun writeSimpleResponse(out: OutputStream, status: String) {
        val resp = "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        out.write(resp.toByteArray(Charsets.UTF_8))
        out.flush()
    }

    private fun findLocalIpv4Address(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val host = addr.hostAddress
                        if (!host.isNullOrBlank()) return host
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun guessExtension(media: PlayableMedia): String {
        val fromPath = media.filePath?.substringAfterLast('.', "")
        val fromTitle = media.title.substringAfterLast('.', "")
        val ext = (fromPath?.takeIf { it.isNotBlank() && !it.contains('/') }
            ?: fromTitle.takeIf { it.isNotBlank() && !it.contains('/') }
            ?: if (media.isVideo) "mp4" else "mp3").lowercase()
        return ext.filter { it.isLetterOrDigit() }.ifBlank { if (media.isVideo) "mp4" else "mp3" }
    }

    private fun guessMimeType(ext: String, isVideo: Boolean): String = when (ext) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "avi" -> "video/x-msvideo"
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "ogg", "opus" -> "audio/ogg"
        "m4a", "aac" -> "audio/mp4"
        "wav" -> "audio/wav"
        else -> if (isVideo) "video/*" else "audio/*"
    }
}
