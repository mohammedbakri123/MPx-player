package com.mpx.player.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

class VideoGeometryProbeTest {

    @Test
    fun `parses Matroska display and pixel dimensions from EBML header`() {
        val videoElem = ebmlElement(
            0xE0L,
            ebmlUInt(0xB0L, 1920) +
                ebmlUInt(0xBAL, 1080) +
                ebmlUInt(0x54B0L, 1080) +
                ebmlUInt(0x54BAL, 1920),
        )
        val trackEntry = ebmlElement(0xAEL, videoElem)
        val tracks = ebmlElement(0x1654AE6BL, trackEntry)
        val segment = ebmlElement(0x18538067L, tracks)
        val ebmlHeader = ebmlElement(0x1A45DFA3L, byteArrayOf(0x42, 0x86.toByte(), 0x81.toByte(), 0x01))

        val geom = VideoGeometryProbe.parseMatroskaBytes(ebmlHeader + segment)
        assertNotNull(geom)
        assertEquals(1080, geom!!.width)
        assertEquals(1920, geom.height)
        assertEquals(0, geom.rotationDegrees)
    }

    @Test
    fun `parses ISO-BMFF tkhd dimensions and 90-degree matrix rotation`() {
        val tkhdPayload = ByteArray(84)
        val bb = ByteBuffer.wrap(tkhdPayload)
        val matrixOffset = 4 + 20 + 16
        // 90-degree rotation matrix: a=0, b=+0x10000, c=-0x10000, d=0
        bb.putInt(matrixOffset, 0)
        bb.putInt(matrixOffset + 4, 0x10000)
        bb.putInt(matrixOffset + 12, -0x10000)
        bb.putInt(matrixOffset + 16, 0)
        bb.putInt(matrixOffset + 36, 1920 shl 16)
        bb.putInt(matrixOffset + 40, 1080 shl 16)

        val tkhd = isoBox("tkhd", tkhdPayload)
        val trak = isoBox("trak", tkhd)
        val moov = isoBox("moov", trak)
        val ftyp = isoBox("ftyp", ByteArray(8))

        val tmp = File.createTempFile("mpx-geom-test", ".mp4")
        try {
            tmp.writeBytes(ftyp + moov)
            val geom = RandomAccessFile(tmp, "r").use { raf ->
                VideoGeometryProbe.probeChannel(raf.channel)
            }
            assertNotNull(geom)
            assertEquals(1920, geom!!.width)
            assertEquals(1080, geom.height)
            assertEquals(90, geom.rotationDegrees)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `returns null for empty or unknown bytes`() {
        assertNull(VideoGeometryProbe.parseMatroskaBytes(byteArrayOf()))
        assertNull(VideoGeometryProbe.parseMatroskaBytes(byteArrayOf(1, 2, 3, 4)))
    }

    private fun isoBox(type: String, payload: ByteArray): ByteArray {
        val totalSize = 8 + payload.size
        val out = ByteBuffer.allocate(totalSize)
        out.putInt(totalSize)
        out.put(type.toByteArray(Charsets.US_ASCII))
        out.put(payload)
        return out.array()
    }

    private fun ebmlElement(id: Long, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        writeRawId(out, id)
        writeVintSize(out, payload.size)
        out.write(payload)
        return out.toByteArray()
    }

    private fun ebmlUInt(id: Long, value: Int): ByteArray {
        val bytes = when {
            value <= 0xFF -> byteArrayOf(value.toByte())
            value <= 0xFFFF -> byteArrayOf((value shr 8).toByte(), value.toByte())
            else -> byteArrayOf(
                (value shr 24).toByte(),
                (value shr 16).toByte(),
                (value shr 8).toByte(),
                value.toByte(),
            )
        }
        return ebmlElement(id, bytes)
    }

    private fun writeRawId(out: ByteArrayOutputStream, id: Long) {
        val buf = mutableListOf<Byte>()
        var v = id
        while (v > 0L) {
            buf.add(0, (v and 0xFFL).toByte())
            v = v ushr 8
        }
        buf.forEach { out.write(it.toInt()) }
    }

    private fun writeVintSize(out: ByteArrayOutputStream, size: Int) {
        if (size < 0x7F) {
            out.write(0x80 or size)
        } else {
            out.write(0x40 or ((size shr 8) and 0x3F))
            out.write(size and 0xFF)
        }
    }
}
