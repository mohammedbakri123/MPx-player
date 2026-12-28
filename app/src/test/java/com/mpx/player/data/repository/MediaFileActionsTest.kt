package com.mpx.player.data.repository

import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.ui.screens.local.components.moveFolderOptionsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * File actions (move / delete / rename): the pure seams of
 * [MediaFileActions] — file-name handling, volume / relative-path
 * resolution, SAF document-id math and storage-kind classification.
 * The ContentResolver calls themselves (MediaStore delete/update,
 * DocumentsContract) need a phone, not this test.
 */
class MediaFileActionsTest {

    private fun mediaStoreVideo(
        path: String = "/storage/emulated/0/Movies/Clip.mp4",
        contentUri: String = "content://media/external_primary/video/media/42",
    ) = VideoFile(
        id = "42",
        title = "Clip",
        path = path,
        contentUri = contentUri,
        bucketId = "123",
        folderName = "Movies",
    )

    private fun usbVideo() = VideoFile(
        id = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AMusic%2FClip.mp4",
        title = "Clip",
        path = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AMusic%2FClip.mp4",
        contentUri = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AMusic%2FClip.mp4",
        bucketId = "usb:content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AMusic",
        folderName = "Music",
        isRemovable = true,
    )

    // -- File names -------------------------------------------------------

    @Test
    fun `file name from a filesystem path`() {
        assertEquals("Clip.mp4", fileNameFromPathOrUri("/storage/emulated/0/Movies/Clip.mp4"))
        assertEquals("", fileNameFromPathOrUri(""))
    }

    @Test
    fun `file name from a SAF document URI decodes the document id`() {
        assertEquals(
            "Clip.mp4",
            fileNameFromPathOrUri(
                "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AMusic%2FClip.mp4",
            ),
        )
        // A file at the tree root has no '/' in its document id —
        // the volume prefix must not leak into the name.
        assertEquals(
            "Song.mp3",
            fileNameFromPathOrUri(
                "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3ASong.mp3",
            ),
        )
    }

    @Test
    fun `extension helpers`() {
        assertEquals("mp4", fileExtension("Clip.mp4"))
        assertEquals("", fileExtension("Clip"))
        assertEquals("", fileExtension("Clip."))
        assertEquals("Clip", fileNameWithoutExtension("Clip.mp4"))
        assertEquals("Clip", fileNameWithoutExtension("Clip"))
    }

    @Test
    fun `rename keeps the extension unless the new name has one`() {
        assertEquals("New name.mp4", ensureExtension("New name", "mp4"))
        assertEquals("New name.mkv", ensureExtension("New name.mkv", "mp4"))
        assertEquals("New name", ensureExtension("New name", ""))
    }

    @Test
    fun `invalid file names are rejected`() {
        assertFalse(isValidFileName(""))
        assertFalse(isValidFileName("   "))
        assertFalse(isValidFileName("."))
        assertFalse(isValidFileName(".."))
        assertFalse(isValidFileName("a/b.mp4"))
        assertFalse(isValidFileName("a\\b.mp4"))
        assertTrue(isValidFileName("My Clip (2024).mp4"))
    }

    // -- Volumes and relative paths ---------------------------------------

    @Test
    fun `volume root of internal and SD paths`() {
        assertEquals("/storage/emulated/0", volumeRootOf("/storage/emulated/0/Movies/Clip.mp4"))
        assertEquals("/storage/1234-ABCD", volumeRootOf("/storage/1234-ABCD/Music/Song.mp3"))
        assertEquals("/mnt/media_rw/1234-ABCD", volumeRootOf("/mnt/media_rw/1234-ABCD/Music/Song.mp3"))
        assertNull(volumeRootOf("/data/data/com.mpx.player/files/x.mp4"))
    }

    @Test
    fun `relative path of a folder under its volume root`() {
        assertEquals("Music/Pop/", relativePathOf("/storage/emulated/0/Music/Pop", "/storage/emulated/0"))
        assertNull(relativePathOf("/storage/emulated/0", "/storage/emulated/0"))
        assertNull(relativePathOf("/storage/1234-ABCD/Music", "/storage/emulated/0"))
    }

    @Test
    fun `a file's own relative path`() {
        val ref = mediaFileRef(
            mediaStoreVideo(path = "/storage/emulated/0/Music/Pop/Song.mp3"),
        )
        assertEquals("Music/Pop/", mediaStoreRelativePath(ref))
        val rootFile = mediaFileRef(mediaStoreVideo(path = "/storage/emulated/0/Song.mp3"))
        assertNull(mediaStoreRelativePath(rootFile))
    }

    @Test
    fun `MediaStore volume name from a row URI`() {
        assertEquals("external_primary", mediaStoreVolumeName("content://media/external_primary/video/media/42"))
        assertEquals("1234-ABCD", mediaStoreVolumeName("content://media/1234-ABCD/audio/media/7"))
        assertNull(mediaStoreVolumeName("content://com.android.externalstorage.documents/tree/1/document/2"))
        assertNull(mediaStoreVolumeName(""))
    }

    // -- SAF document ids ---------------------------------------------------

    @Test
    fun `SAF tree URI and document id split`() {
        val (treeUri, docId) = usbTreeUriAndDocumentId(
            "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AMusic%2FClip.mp4",
        )!!
        assertEquals(
            "content://com.android.externalstorage.documents/tree/1234-ABCD%3A",
            treeUri,
        )
        assertEquals("1234-ABCD:Music/Clip.mp4", docId)
        assertNull(usbTreeUriAndDocumentId("content://media/external_primary/video/media/42"))
    }

    @Test
    fun `SAF parent document id`() {
        assertEquals("1234-ABCD:Music", usbParentDocumentId("1234-ABCD:Music/Clip.mp4"))
        assertEquals("1234-ABCD:", usbParentDocumentId("1234-ABCD:Clip.mp4"))
        assertEquals(
            "1234-ABCD:Music/Clip.mp4",
            usbDocumentId(
                "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3AMusic%2FClip.mp4",
            ),
        )
    }

    @Test
    fun `descendant check does not match a sibling prefix`() {
        assertTrue(isDescendantOrSelf("1234-ABCD:Music/Clip.mp4", "1234-ABCD:"))
        assertTrue(isDescendantOrSelf("1234-ABCD:Music/Clip.mp4", "1234-ABCD:Music"))
        assertFalse(isDescendantOrSelf("1234-ABCD:Music2/Clip.mp4", "1234-ABCD:Music"))
        assertFalse(isDescendantOrSelf("5678-EFGH:Music/Clip.mp4", "1234-ABCD:"))
    }

    @Test
    fun `same-volume check compares the volume prefix only`() {
        assertTrue(isSameUsbVolume("1234-ABCD:Music/Clip.mp4", "1234-ABCD:Movies"))
        assertFalse(isSameUsbVolume("1234-ABCD:Music/Clip.mp4", "5678-EFGH:Music"))
    }

    // -- Storage kind and refs ----------------------------------------------

    @Test
    fun `MediaStore vs USB classification`() {
        assertEquals(MediaStorageKind.MEDIA_STORE, storageKindOf(mediaFileRef(mediaStoreVideo())))
        assertEquals(MediaStorageKind.USB_SAF, storageKindOf(mediaFileRef(usbVideo())))
        val usbTrack = AudioTrack(
            id = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3ASong.mp3",
            title = "Song",
            artist = "Unknown artist",
            album = "Unknown album",
            path = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3ASong.mp3",
            contentUri = "content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3ASong.mp3",
            bucketId = "usb:content://com.android.externalstorage.documents/tree/1234-ABCD%3A/document/1234-ABCD%3A",
        )
        assertEquals(MediaStorageKind.USB_SAF, storageKindOf(mediaFileRef(usbTrack)))
        assertEquals("Song.mp3", mediaFileRef(usbTrack).displayName)
    }

    // -- Move destinations ----------------------------------------------------

    @Test
    fun `move options are same-volume folders, excluding the current folder`() {
        val ref = mediaFileRef(
            mediaStoreVideo(
                path = "/storage/emulated/0/Music/Pop/Song.mp3",
                contentUri = "content://media/external_primary/audio/media/42",
            ),
        )
        val folders = listOf(
            "Pop" to "/storage/emulated/0/Music/Pop",
            "Rock" to "/storage/emulated/0/Music/Rock",
            "Movies" to "/storage/emulated/0/Movies",
            "SD Music" to "/storage/1234-ABCD/Music",
            "Root" to "/storage/emulated/0",
        )
        val options = moveFolderOptionsFor(folders, ref)
        assertEquals(
            listOf("Movies", "Music/Rock"),
            options.map { it.subtitle },
        )
        assertEquals("Music/Rock/", options.first { it.name == "Rock" }.relativePath)
    }

    @Test
    fun `USB files get no in-app move destinations`() {
        val folders = listOf("Music" to "/storage/emulated/0/Music")
        assertTrue(moveFolderOptionsFor(folders, mediaFileRef(usbVideo())).isEmpty())
    }
}
