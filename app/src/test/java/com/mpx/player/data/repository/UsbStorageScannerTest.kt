package com.mpx.player.data.repository

import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.VideoFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * USB OTG storage (SAF tree): the pure seams of [UsbStorageScanner] —
 * media classification, "usb:" bucket identity, folder-name decoding
 * and the MediaStore-duplicate filter. The tree walk itself needs a
 * ContentResolver, so it is covered by the phone test, not here.
 */
class UsbStorageScannerTest {

    private fun usbVideo(
        title: String = "Clip",
        sizeBytes: Long = 1000L,
        durationMs: Long = 60_000L,
    ) = VideoFile(
        id = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AClip.mp4",
        title = title,
        path = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AClip.mp4",
        contentUri = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AClip.mp4",
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        bucketId = "usb:content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3A",
        folderName = "USB",
        isRemovable = true,
    )

    private fun usbTrack(
        title: String = "Song",
        durationMs: Long = 180_000L,
    ) = AudioTrack(
        id = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3ASong.mp3",
        title = title,
        artist = "Unknown artist",
        album = "Unknown album",
        durationMs = durationMs,
        path = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3ASong.mp3",
        contentUri = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3ASong.mp3",
        bucketId = "usb:content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3A",
    )

    @Test
    fun `video mime type wins over extension`() {
        assertEquals(UsbMediaKind.VIDEO, usbMediaKind("video/mp4", "clip.bin"))
        assertEquals(UsbMediaKind.VIDEO, usbMediaKind("VIDEO/MKV", "clip"))
    }

    @Test
    fun `audio mime type wins over extension`() {
        assertEquals(UsbMediaKind.AUDIO, usbMediaKind("audio/mpeg", "song.bin"))
    }

    @Test
    fun `extension decides when the provider reports a generic mime type`() {
        assertEquals(UsbMediaKind.VIDEO, usbMediaKind("application/octet-stream", "clip.mkv"))
        assertEquals(UsbMediaKind.AUDIO, usbMediaKind(null, "song.flac"))
        assertEquals(UsbMediaKind.VIDEO, usbMediaKind("", "CLIP.MP4"))
    }

    @Test
    fun `non-media files and directories are none`() {
        assertEquals(UsbMediaKind.NONE, usbMediaKind("text/plain", "notes.txt"))
        assertEquals(UsbMediaKind.NONE, usbMediaKind("image/jpeg", "cover.jpg"))
        assertEquals(UsbMediaKind.NONE, usbMediaKind("application/pdf", "doc.pdf"))
        assertEquals(UsbMediaKind.NONE, usbMediaKind("vnd.android.document/directory", "Movies"))
        assertEquals(UsbMediaKind.NONE, usbMediaKind(null, "README"))
    }

    @Test
    fun `usb bucket id round-trips through its parent document uri`() {
        val parent = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AMusic"
        val bucketId = usbBucketId(parent)
        assertTrue(isUsbBucketId(bucketId))
        assertEquals(parent, usbParentDocumentUri(bucketId))
        assertFalse(isUsbBucketId("123456789"))
        assertFalse(isUsbBucketId("tree:/storage/emulated/0/Movies"))
    }

    @Test
    fun `display title strips the extension`() {
        assertEquals("My Clip", usbDisplayTitle("My Clip.mp4"))
        assertEquals("song", usbDisplayTitle("song"))
        assertEquals("archive.tar", usbDisplayTitle("archive.tar.gz"))
    }

    @Test
    fun `percent decode handles escapes plus signs and malformed sequences`() {
        assertEquals("1234-ABCD:Music/Rock", percentDecode("1234-ABCD%3AMusic%2FRock"))
        assertEquals("a+b", percentDecode("a+b"))
        assertEquals("100%", percentDecode("100%"))
        assertEquals("%2", percentDecode("%2"))
        assertEquals("plain", percentDecode("plain"))
        assertEquals("موسيقى", percentDecode("%D9%85%D9%88%D8%B3%D9%8A%D9%82%D9%89"))
    }

    @Test
    fun `folder display name decodes the document id`() {
        assertEquals(
            "Rock",
            usbFolderDisplayName(
                "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AMusic%2FRock",
            ),
        )
        assertEquals(
            "Music",
            usbFolderDisplayName(
                "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AMusic",
            ),
        )
    }

    @Test
    fun `tree root has no folder name and shows as USB`() {
        assertEquals(
            "USB",
            usbFolderDisplayName(
                "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3A",
            ),
        )
    }

    @Test
    fun `a usb video stable key is its document uri`() {
        // #671 rule, applied to SAF: the document URI is unique across
        // volumes by construction, so it — not a numeric id — is the
        // identity used for list keys, selection and the queue.
        val video = usbVideo()
        assertEquals(video.contentUri, video.stableKey)
    }

    @Test
    fun `a usb track stable key is its document uri`() {
        assertEquals(usbTrack().contentUri, usbTrack().stableKey)
    }

    @Test
    fun `dedup drops usb videos already listed by mediastore`() {
        val known = listOf(usbVideo(title = "Clip", sizeBytes = 1000L, durationMs = 60_000L))
        val usb = listOf(
            usbVideo(title = "Clip", sizeBytes = 1000L, durationMs = 60_000L),
            usbVideo(title = "Other", sizeBytes = 2000L, durationMs = 30_000L),
        )
        val kept = dedupUsbVideos(known, usb)
        assertEquals(listOf("Other"), kept.map { it.title })
    }

    @Test
    fun `dedup keeps usb videos that only share a title`() {
        val known = listOf(usbVideo(title = "Clip", sizeBytes = 1000L, durationMs = 60_000L))
        val usb = listOf(usbVideo(title = "Clip", sizeBytes = 999L, durationMs = 60_000L))
        assertEquals(1, dedupUsbVideos(known, usb).size)
    }

    @Test
    fun `dedup drops usb tracks already listed by mediastore`() {
        val known = listOf(usbTrack(title = "Song", durationMs = 180_000L))
        val usb = listOf(
            usbTrack(title = "Song", durationMs = 180_000L),
            usbTrack(title = "Other", durationMs = 200_000L),
        )
        val kept = dedupUsbTracks(known, usb)
        assertEquals(listOf("Other"), kept.map { it.title })
    }
}
