package com.mpx.player.ui.screens.music

import com.mpx.player.domain.model.AudioFolder
import com.mpx.player.ui.screens.local.MediaSortComparator
import com.mpx.player.ui.screens.local.SortField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicFolderTreeTest {

    private fun folder(
        id: String,
        name: String,
        path: String,
        trackCount: Int = 1,
        removable: Boolean = false,
        latestDate: Long = 0L,
    ) = AudioFolder(
        id = id,
        name = name,
        path = path,
        trackCount = trackCount,
        isStorageRemovable = removable,
        latestTrackDateModified = latestDate,
    )

    @Test
    fun `returns immediate subfolders and ignores prefix siblings`() {
        val folders = listOf(
            folder("1", "Music", "/storage/emulated/0/Music", trackCount = 2),
            folder("2", "Rock", "/storage/emulated/0/Music/Rock", trackCount = 5),
            folder("3", "Jazz", "/storage/emulated/0/Music/Jazz", trackCount = 3),
            folder("4", "Music2", "/storage/emulated/0/Music2", trackCount = 4),
            folder("5", "Podcasts", "/storage/emulated/0/Podcasts", trackCount = 1),
        )

        val children = audioSubfoldersOf(folders, "/storage/emulated/0/Music")

        assertEquals(listOf("Rock", "Jazz"), children.map { it.name })
        assertEquals(listOf("2", "3"), children.map { it.id })
    }

    @Test
    fun `synthesizes intermediate folders with aggregated counts and drills into them`() {
        val folders = listOf(
            folder("1", "Music", "/storage/emulated/0/Music", trackCount = 1),
            folder("2", "Queen", "/storage/emulated/0/Music/Rock/Queen", trackCount = 5, removable = true, latestDate = 200L),
            folder("3", "Pink Floyd", "/storage/emulated/0/Music/Rock/Pink Floyd", trackCount = 3, removable = false, latestDate = 350L),
        )

        val musicChildren = audioSubfoldersOf(folders, "/storage/emulated/0/Music")
        assertEquals(1, musicChildren.size)
        val rock = musicChildren.single()
        assertEquals("${SYNTHETIC_AUDIO_FOLDER_ID_PREFIX}/storage/emulated/0/Music/Rock", rock.id)
        assertEquals("Rock", rock.name)
        assertEquals("/storage/emulated/0/Music/Rock", rock.path)
        assertEquals(8, rock.trackCount)
        assertTrue(rock.isStorageRemovable)
        assertEquals(350L, rock.latestTrackDateModified)

        val rockChildren = audioSubfoldersOf(folders, rock.path)
        assertEquals(listOf("Queen", "Pink Floyd"), rockChildren.map { it.name })
    }

    @Test
    fun `real intermediate folder keeps scanned count instead of summing descendants`() {
        val folders = listOf(
            folder("1", "Music", "/storage/emulated/0/Music", trackCount = 1),
            folder("2", "Rock", "/storage/emulated/0/Music/Rock", trackCount = 2),
            folder("3", "Queen", "/storage/emulated/0/Music/Rock/Queen", trackCount = 5),
        )

        val musicChildren = audioSubfoldersOf(folders, "/storage/emulated/0/Music")
        assertEquals(1, musicChildren.size)
        assertEquals("2", musicChildren.single().id)
        assertEquals(2, musicChildren.single().trackCount)

        val rockChildren = audioSubfoldersOf(folders, "/storage/emulated/0/Music/Rock")
        assertEquals(listOf("Queen"), rockChildren.map { it.name })
    }

    @Test
    fun `handles storage aliases trailing slashes and case-insensitive dedup`() {
        val folders = listOf(
            folder("1", "Queen", "/sdcard/Music/Rock/Queen", trackCount = 5),
            folder("2", "QueenDup", "/storage/emulated/0/Music/Rock/Queen", trackCount = 5),
            folder("3", "Bowie", "/storage/emulated/0/music/rock/Bowie", trackCount = 4),
        )

        val musicChildren = audioSubfoldersOf(folders, "/storage/emulated/0/Music/")
        assertEquals(1, musicChildren.size)
        val rock = musicChildren.single()
        assertEquals("Rock", rock.name)
        // Duplicate Queen path must not be double-counted (5 + 4 = 9).
        assertEquals(9, rock.trackCount)
        assertFalse(rock.isStorageRemovable)

        val rockChildren = audioSubfoldersOf(folders, rock.path)
        assertEquals(listOf("Queen", "Bowie"), rockChildren.map { it.name })
    }

    @Test
    fun `skips usb content uris and applies comparator`() {
        val usbFolders = listOf(
            folder("u1", "USB", "content://com.android.externalstorage.documents/tree/1234/document/1234%3AMusic"),
            folder("u2", "Sub", "content://com.android.externalstorage.documents/tree/1234/document/1234%3AMusic/Sub"),
        )
        assertTrue(
            audioSubfoldersOf(
                usbFolders,
                "content://com.android.externalstorage.documents/tree/1234/document/1234%3AMusic",
            ).isEmpty(),
        )

        val folders = listOf(
            folder("1", "Zebra", "/storage/emulated/0/Music/Zebra", trackCount = 1),
            folder("2", "Alpha", "/storage/emulated/0/Music/Alpha", trackCount = 2),
        )
        val sorted = audioSubfoldersOf(
            folders = folders,
            parentPath = "/storage/emulated/0/Music",
            comparator = MediaSortComparator.audioFolderComparator(primary = SortField.NAME, reverse = false),
        )
        assertEquals(listOf("Alpha", "Zebra"), sorted.map { it.name })
    }

    @Test
    fun `ignores blank or root parent paths and avoids expanding-case slice mismatch`() {
        val folders = listOf(
            folder("1", "Rock", "/storage/emulated/0/Music/Rock", trackCount = 2),
            folder("2", "Blank", "   ", trackCount = 1),
            folder("3", "Dotted", "/storage/emulated/0/mi\u0307sic/Sub", trackCount = 1),
        )

        assertTrue(audioSubfoldersOf(folders, "").isEmpty())
        assertTrue(audioSubfoldersOf(folders, "/").isEmpty())
        assertTrue(audioSubfoldersOf(folders, "/storage/emulated/0/M\u0130sic").isEmpty())
    }

    @Test
    fun `drills through multiple synthetic intermediate levels`() {
        val folders = listOf(
            folder("1", "Album", "/storage/emulated/0/Music/Genre/Artist/Album", trackCount = 4),
        )

        val level1 = audioSubfoldersOf(folders, "/storage/emulated/0/Music")
        assertEquals(listOf("Genre"), level1.map { it.name })
        assertEquals(4, level1.single().trackCount)

        val level2 = audioSubfoldersOf(folders, level1.single().path)
        assertEquals(listOf("Artist"), level2.map { it.name })
        assertEquals(4, level2.single().trackCount)

        val level3 = audioSubfoldersOf(folders, level2.single().path)
        assertEquals(listOf("Album"), level3.map { it.name })
        assertEquals("1", level3.single().id)
    }
}
