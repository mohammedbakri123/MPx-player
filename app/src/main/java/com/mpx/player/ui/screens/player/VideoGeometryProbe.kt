package com.mpx.player.ui.screens.player

import android.content.ContentResolver
import android.net.Uri
import android.os.Build
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.abs

/**
 * Display dimensions and rotation flag extracted directly from container headers.
 */
data class VideoContainerGeometry(
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
)

/**
 * Fast, header-only container geometry reader for ISO-BMFF (MP4/MOV/3GP) and
 * Matroska/WebM files. Used before `super.onCreate()` when MediaStore lacks
 * dimensions (e.g. MKV) or pre-Android 10 lacks rotation metadata, without
 * paying MediaMetadataRetriever's startup cost.
 */
object VideoGeometryProbe {
    private const val CACHE_LIMIT = 48
    private const val MAX_ISO_BOXES = 512
    private const val MATROSKA_SCAN_BYTES = 256 * 1024
    private const val FIXED_POINT_ONE = 0x10000

    private val executor: ExecutorService =
        Executors.newFixedThreadPool(2) { runnable ->
            Thread(runnable, "mpx-geometry-probe").apply { isDaemon = true }
        }

    private val cache =
        object : LinkedHashMap<String, Future<VideoContainerGeometry?>>(CACHE_LIMIT, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, Future<VideoContainerGeometry?>>?,
            ): Boolean = size > CACHE_LIMIT
        }

    fun needsProbe(width: Int, height: Int, rotationDegrees: Int): Boolean =
        width <= 0 || height <= 0 || (rotationDegrees == 0 && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)

    fun prefetch(
        filePath: String?,
        width: Int,
        height: Int,
        rotationDegrees: Int,
        isAudio: Boolean,
    ) {
        if (isAudio || filePath.isNullOrBlank() || !filePath.startsWith("/") || !needsProbe(width, height, rotationDegrees)) {
            return
        }
        submit(filePath) { probeFile(filePath) }
    }

    fun request(
        filePath: String?,
        uri: Uri?,
        contentResolver: ContentResolver,
    ): Future<VideoContainerGeometry?>? = when {
        !filePath.isNullOrBlank() && filePath.startsWith("/") ->
            submit(filePath) { probeFile(filePath) }
        uri != null && uri.scheme == ContentResolver.SCHEME_CONTENT ->
            submit(uri.toString()) { probeContentUri(contentResolver, uri) }
        else -> null
    }

    private fun submit(
        key: String,
        task: () -> VideoContainerGeometry?,
    ): Future<VideoContainerGeometry?> = synchronized(cache) {
        val existing = cache[key]
        if (existing != null && !(existing.isDone && runCatching { existing.get() }.getOrNull() == null)) {
            existing
        } else {
            executor.submit(Callable { task() }).also { cache[key] = it }
        }
    }

    private fun probeFile(path: String): VideoContainerGeometry? =
        runCatching {
            RandomAccessFile(path, "r").use { raf -> probeChannel(raf.channel) }
        }.getOrNull()

    private fun probeContentUri(
        contentResolver: ContentResolver,
        uri: Uri,
    ): VideoContainerGeometry? =
        runCatching {
            contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { fis -> probeChannel(fis.channel) }
            }
        }.getOrNull()

    internal fun probeChannel(channel: FileChannel): VideoContainerGeometry? {
        val fileSize = runCatching { channel.size() }.getOrNull() ?: return null
        if (fileSize < 12L) return null
        val header = readBytes(channel, 0L, 8) ?: return null
        val type = String(header, 4, 4, Charsets.US_ASCII)
        return when {
            type == "ftyp" || type == "moov" || type == "mdat" || type == "free" || type == "wide" ->
                parseIsoBmff(channel, fileSize)
            header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
                header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte() ->
                parseMatroska(channel, fileSize)
            else -> null
        }
    }

    private fun parseIsoBmff(channel: FileChannel, fileSize: Long): VideoContainerGeometry? {
        val moov = findIsoBox(channel, 0L, fileSize, "moov") ?: return null
        var pos = moov.payloadStart
        var visited = 0
        while (pos + 8L <= moov.end && visited < MAX_ISO_BOXES) {
            visited++
            val box = readIsoBoxHeader(channel, pos, moov.end) ?: break
            if (box.type == "trak") {
                val tkhd = findIsoBox(channel, box.payloadStart, box.end, "tkhd")
                if (tkhd != null) {
                    val geom = parseTkhd(channel, tkhd)
                    if (geom != null) return geom
                }
            }
            if (box.end <= pos) break
            pos = box.end
        }
        return null
    }

    private data class IsoBox(
        val type: String,
        val payloadStart: Long,
        val end: Long,
    )

    private fun findIsoBox(
        channel: FileChannel,
        start: Long,
        limit: Long,
        targetType: String,
    ): IsoBox? {
        var pos = start
        var visited = 0
        while (pos + 8L <= limit && visited < MAX_ISO_BOXES) {
            visited++
            val box = readIsoBoxHeader(channel, pos, limit) ?: return null
            if (box.type == targetType) return box
            if (box.end <= pos) return null
            pos = box.end
        }
        return null
    }

    private fun readIsoBoxHeader(channel: FileChannel, pos: Long, limit: Long): IsoBox? {
        val buf = readBytes(channel, pos, 8) ?: return null
        val bb = ByteBuffer.wrap(buf)
        val size32 = bb.getInt().toLong() and 0xFFFFFFFFL
        val type = String(buf, 4, 4, Charsets.US_ASCII)
        var headerSize = 8L
        val totalSize = when (size32) {
            0L -> limit - pos
            1L -> {
                val ext = readBytes(channel, pos + 8L, 8) ?: return null
                headerSize = 16L
                ByteBuffer.wrap(ext).getLong()
            }
            else -> size32
        }
        if (totalSize < headerSize) return null
        val end = (pos + totalSize).coerceAtMost(limit)
        return IsoBox(type = type, payloadStart = pos + headerSize, end = end)
    }

    private fun parseTkhd(channel: FileChannel, tkhd: IsoBox): VideoContainerGeometry? {
        val payloadLen = (tkhd.end - tkhd.payloadStart).toInt()
        if (payloadLen < 80) return null
        val bytes = readBytes(channel, tkhd.payloadStart, payloadLen.coerceAtMost(128)) ?: return null
        val version = bytes[0].toInt() and 0xFF
        val timesAndIdSize = if (version == 1) 32 else 20
        val matrixOffset = 4 + timesAndIdSize + 16
        if (bytes.size < matrixOffset + 44) return null

        val bb = ByteBuffer.wrap(bytes)
        val a = bb.getInt(matrixOffset)
        val b = bb.getInt(matrixOffset + 4)
        val c = bb.getInt(matrixOffset + 12)
        val d = bb.getInt(matrixOffset + 16)
        val rawWidth = (bb.getInt(matrixOffset + 36).toLong() and 0xFFFFFFFFL) ushr 16
        val rawHeight = (bb.getInt(matrixOffset + 40).toLong() and 0xFFFFFFFFL) ushr 16
        val width = rawWidth.toInt()
        val height = rawHeight.toInt()
        if (width <= 0 || height <= 0) return null

        val rotation = when {
            a == 0 && d == 0 && b != 0 && c != 0 -> {
                if (b > 0 && c < 0) 90 else 270
            }
            a < 0 && d < 0 && abs(b) < FIXED_POINT_ONE / 10 -> 180
            else -> 0
        }
        return VideoContainerGeometry(width = width, height = height, rotationDegrees = rotation)
    }

    private fun parseMatroska(channel: FileChannel, fileSize: Long): VideoContainerGeometry? {
        val readSize = fileSize.coerceAtMost(MATROSKA_SCAN_BYTES.toLong()).toInt()
        val bytes = readBytes(channel, 0L, readSize) ?: return null
        return parseMatroskaBytes(bytes)
    }

    internal fun parseMatroskaBytes(bytes: ByteArray): VideoContainerGeometry? {
        var idx = 0
        // Scan top-level elements for Segment (0x18538067)
        while (idx < bytes.size) {
            val idRes = readEbmlVintId(bytes, idx) ?: break
            val sizeRes = readEbmlVintValue(bytes, idRes.nextIndex) ?: break
            val elemStart = sizeRes.nextIndex
            val elemEnd = if (sizeRes.unknownSize) bytes.size else (elemStart + sizeRes.value.toInt().coerceAtLeast(0)).coerceAtMost(bytes.size)
            if (idRes.id == 0x18538067L) {
                return parseMatroskaSegment(bytes, elemStart, elemEnd)
            }
            if (elemEnd <= idx) break
            idx = elemEnd
        }
        return null
    }

    private fun parseMatroskaSegment(bytes: ByteArray, start: Int, end: Int): VideoContainerGeometry? {
        var idx = start
        while (idx < end) {
            val idRes = readEbmlVintId(bytes, idx) ?: break
            val sizeRes = readEbmlVintValue(bytes, idRes.nextIndex) ?: break
            val elemStart = sizeRes.nextIndex
            val elemEnd = if (sizeRes.unknownSize) end else (elemStart + sizeRes.value.toInt().coerceAtLeast(0)).coerceAtMost(end)
            if (idRes.id == 0x1654AE6BL) { // Tracks
                return parseMatroskaTracks(bytes, elemStart, elemEnd)
            }
            if (elemEnd <= idx) break
            idx = elemEnd
        }
        return null
    }

    private fun parseMatroskaTracks(bytes: ByteArray, start: Int, end: Int): VideoContainerGeometry? {
        var idx = start
        while (idx < end) {
            val idRes = readEbmlVintId(bytes, idx) ?: break
            val sizeRes = readEbmlVintValue(bytes, idRes.nextIndex) ?: break
            val elemStart = sizeRes.nextIndex
            val elemEnd = if (sizeRes.unknownSize) end else (elemStart + sizeRes.value.toInt().coerceAtLeast(0)).coerceAtMost(end)
            if (idRes.id == 0xAEL) { // TrackEntry
                val geom = parseMatroskaTrackEntry(bytes, elemStart, elemEnd)
                if (geom != null) return geom
            }
            if (elemEnd <= idx) break
            idx = elemEnd
        }
        return null
    }

    private fun parseMatroskaTrackEntry(bytes: ByteArray, start: Int, end: Int): VideoContainerGeometry? {
        var idx = start
        while (idx < end) {
            val idRes = readEbmlVintId(bytes, idx) ?: break
            val sizeRes = readEbmlVintValue(bytes, idRes.nextIndex) ?: break
            val elemStart = sizeRes.nextIndex
            val elemEnd = if (sizeRes.unknownSize) end else (elemStart + sizeRes.value.toInt().coerceAtLeast(0)).coerceAtMost(end)
            if (idRes.id == 0xE0L) { // Video
                return parseMatroskaVideo(bytes, elemStart, elemEnd)
            }
            if (elemEnd <= idx) break
            idx = elemEnd
        }
        return null
    }

    private fun parseMatroskaVideo(bytes: ByteArray, start: Int, end: Int): VideoContainerGeometry? {
        var pixelWidth = 0
        var pixelHeight = 0
        var displayWidth = 0
        var displayHeight = 0
        var idx = start
        while (idx < end) {
            val idRes = readEbmlVintId(bytes, idx) ?: break
            val sizeRes = readEbmlVintValue(bytes, idRes.nextIndex) ?: break
            val elemStart = sizeRes.nextIndex
            val len = sizeRes.value.toInt().coerceAtLeast(0)
            val elemEnd = (elemStart + len).coerceAtMost(end)
            when (idRes.id) {
                0xB0L -> pixelWidth = readUnsignedInt(bytes, elemStart, elemEnd)
                0xBAL -> pixelHeight = readUnsignedInt(bytes, elemStart, elemEnd)
                0x54B0L -> displayWidth = readUnsignedInt(bytes, elemStart, elemEnd)
                0x54BAL -> displayHeight = readUnsignedInt(bytes, elemStart, elemEnd)
            }
            if (elemEnd <= idx) break
            idx = elemEnd
        }
        val w = if (displayWidth > 0) displayWidth else pixelWidth
        val h = if (displayHeight > 0) displayHeight else pixelHeight
        return if (w > 0 && h > 0) VideoContainerGeometry(width = w, height = h, rotationDegrees = 0) else null
    }

    private data class EbmlId(val id: Long, val nextIndex: Int)
    private data class EbmlSize(val value: Long, val nextIndex: Int, val unknownSize: Boolean)

    private fun readEbmlVintId(bytes: ByteArray, index: Int): EbmlId? {
        if (index >= bytes.size) return null
        val first = bytes[index].toInt() and 0xFF
        if (first == 0) return null
        var mask = 0x80
        var length = 1
        while (length <= 4 && (first and mask) == 0) {
            mask = mask shr 1
            length++
        }
        if (length > 4 || index + length > bytes.size) return null
        var value = first.toLong()
        for (i in 1 until length) {
            value = (value shl 8) or (bytes[index + i].toInt() and 0xFF).toLong()
        }
        return EbmlId(value, index + length)
    }

    private fun readEbmlVintValue(bytes: ByteArray, index: Int): EbmlSize? {
        if (index >= bytes.size) return null
        val first = bytes[index].toInt() and 0xFF
        if (first == 0) return null
        var mask = 0x80
        var length = 1
        while (length <= 8 && (first and mask) == 0) {
            mask = mask shr 1
            length++
        }
        if (length > 8 || index + length > bytes.size) return null
        var value = (first and (mask - 1)).toLong()
        var allOnes = value == (mask - 1).toLong()
        for (i in 1 until length) {
            val b = bytes[index + i].toInt() and 0xFF
            if (b != 0xFF) allOnes = false
            value = (value shl 8) or b.toLong()
        }
        return EbmlSize(value, index + length, unknownSize = allOnes)
    }

    private fun readUnsignedInt(bytes: ByteArray, start: Int, end: Int): Int {
        if (start >= end || end - start > 8) return 0
        var v = 0L
        for (i in start until end) {
            v = (v shl 8) or (bytes[i].toInt() and 0xFF).toLong()
        }
        return v.toInt().coerceAtLeast(0)
    }

    private fun readBytes(channel: FileChannel, offset: Long, count: Int): ByteArray? {
        if (offset < 0 || count <= 0) return null
        val buf = ByteBuffer.allocate(count)
        var totalRead = 0
        while (totalRead < count) {
            val n = channel.read(buf, offset + totalRead)
            if (n <= 0) break
            totalRead += n
        }
        return if (totalRead == 0) null else buf.array().copyOf(totalRead)
    }
}
