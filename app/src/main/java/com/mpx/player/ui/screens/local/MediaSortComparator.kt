package com.mpx.player.ui.screens.local

import com.mpx.player.domain.model.AudioAlbum
import com.mpx.player.domain.model.AudioArtist
import com.mpx.player.domain.model.AudioFolder
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.Playlist
import com.mpx.player.domain.model.VideoFile
import java.util.Locale

/**
 * Sort comparators for media files, folders, and audio collections.
 */
object MediaSortComparator {

    private fun stripExtension(name: String): String {
        val dotIndex = name.lastIndexOf('.')
        return if (dotIndex > 0) name.substring(0, dotIndex) else name
    }

    fun naturalCompare(
        s1: String,
        s2: String,
        caseSensitive: Boolean = false,
        ignoreExtension: Boolean = false,
    ): Int {
        val str1 = if (ignoreExtension) stripExtension(s1) else s1
        val str2 = if (ignoreExtension) stripExtension(s2) else s2

        var i = 0
        var j = 0
        val len1 = str1.length
        val len2 = str2.length

        while (i < len1 && j < len2) {
            val c1 = str1[i]
            val c2 = str2[j]

            if (c1.isDigit() && c2.isDigit()) {
                val start1 = i
                while (i < len1 && str1[i].isDigit()) i++
                val num1 = str1.substring(start1, i)

                val start2 = j
                while (j < len2 && str2[j].isDigit()) j++
                val num2 = str2.substring(start2, j)

                val numCmp = compareNumericStrings(num1, num2)
                if (numCmp != 0) return numCmp
            } else {
                val charCmp = if (caseSensitive) {
                    c1.compareTo(c2)
                } else {
                    c1.lowercaseChar().compareTo(c2.lowercaseChar())
                }
                if (charCmp != 0) return charCmp
                i++
                j++
            }
        }
        return len1.compareTo(len2)
    }

    private fun compareNumericStrings(n1: String, n2: String): Int {
        val t1 = n1.trimStart('0')
        val t2 = n2.trimStart('0')
        if (t1.length != t2.length) return t1.length.compareTo(t2.length)
        val cmp = t1.compareTo(t2)
        if (cmp != 0) return cmp
        return n1.length.compareTo(n2.length)
    }

    private fun compareNames(
        a: String,
        b: String,
        numeric: Boolean,
        caseSensitive: Boolean,
        ignoreExtension: Boolean = false,
    ): Int = when {
        numeric -> naturalCompare(a, b, caseSensitive, ignoreExtension)
        caseSensitive -> a.compareTo(b)
        else -> a.lowercase(Locale.US).compareTo(b.lowercase(Locale.US))
    }

    private fun compareIds(a: String, b: String): Int {
        val numA = a.toLongOrNull()
        val numB = b.toLongOrNull()
        return if (numA != null && numB != null) numA.compareTo(numB) else a.compareTo(b)
    }

    private fun fileExtension(path: String): String {
        val name = path.substringAfterLast('/', path)
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(dot + 1).lowercase(Locale.US) else ""
    }

    internal fun fileNameOf(path: String, fallback: String): String {
        if (path.isNotBlank() && !path.startsWith("content://")) {
            val segment = path.substringAfterLast('/').substringAfterLast('\\')
            if (segment.isNotBlank()) return segment
        }
        return fallback
    }

    internal fun audioTrackFileName(track: AudioTrack): String =
        track.displayName.ifBlank { fileNameOf(track.path, track.title) }

    private inline fun <T> buildMediaComparator(
        primary: SortField,
        secondary: SortField,
        reverse: Boolean,
        secondaryReverse: Boolean,
        crossinline compareByField: (T, T, SortField) -> Int,
        crossinline tieBreak: (T, T) -> Int,
    ): Comparator<T> = Comparator { a, b ->
        var cmp = compareByField(a, b, primary)
        if (reverse) cmp = -cmp
        if (cmp != 0) return@Comparator cmp

        if (secondary != SortField.NONE && secondary != primary) {
            var secCmp = compareByField(a, b, secondary)
            if (secondaryReverse) secCmp = -secCmp
            if (secCmp != 0) return@Comparator secCmp
        }
        tieBreak(a, b)
    }

    fun videoComparator(
        primary: SortField,
        secondary: SortField = SortField.NAME,
        reverse: Boolean = false,
        secondaryReverse: Boolean = false,
        numeric: Boolean = true,
        caseSensitive: Boolean = false,
        ignoreExtension: Boolean = true,
    ): Comparator<VideoFile> = buildMediaComparator(
        primary = primary,
        secondary = secondary,
        reverse = reverse,
        secondaryReverse = secondaryReverse,
        compareByField = { a, b, field -> compareVideoByField(a, b, field, numeric, caseSensitive, ignoreExtension) },
        tieBreak = { a, b ->
            val titleCmp = a.title.compareTo(b.title, ignoreCase = true)
            if (titleCmp != 0) titleCmp else compareIds(a.id, b.id)
        },
    )

    private fun compareVideoByField(
        a: VideoFile,
        b: VideoFile,
        field: SortField,
        numeric: Boolean,
        caseSensitive: Boolean,
        ignoreExtension: Boolean,
    ): Int = when (field) {
        SortField.NAME -> compareNames(a.title, b.title, numeric, caseSensitive, ignoreExtension)
        SortField.FILENAME -> compareNames(
            fileNameOf(a.path, a.title),
            fileNameOf(b.path, b.title),
            numeric,
            caseSensitive,
            ignoreExtension,
        )
        SortField.DATE -> b.dateModified.compareTo(a.dateModified)
        SortField.DATE_DURATION -> {
            val dateCmp = b.dateModified.compareTo(a.dateModified)
            if (dateCmp != 0) dateCmp else b.durationMs.compareTo(a.durationMs)
        }
        SortField.SIZE -> b.sizeBytes.compareTo(a.sizeBytes)
        SortField.DURATION -> b.durationMs.compareTo(a.durationMs)
        SortField.RESOLUTION_FRAMERATE -> {
            val pixelsCmp = (b.widthPx.toLong() * b.heightPx.toLong())
                .compareTo(a.widthPx.toLong() * a.heightPx.toLong())
            if (pixelsCmp != 0) pixelsCmp
            else {
                val fpsCmp = b.frameRateFps.compareTo(a.frameRateFps)
                if (fpsCmp != 0) fpsCmp else b.widthPx.compareTo(a.widthPx)
            }
        }
        SortField.STATUS_TYPE_LOCATION -> {
            val statusCmp = b.isNew.compareTo(a.isNew)
            if (statusCmp != 0) statusCmp
            else {
                val typeCmp = fileExtension(a.path).compareTo(fileExtension(b.path))
                if (typeCmp != 0) typeCmp else a.path.compareTo(b.path)
            }
        }
        SortField.COUNT, SortField.NONE -> 0
    }

    fun folderComparator(
        primary: SortField,
        secondary: SortField = SortField.NAME,
        reverse: Boolean = false,
        secondaryReverse: Boolean = false,
        numeric: Boolean = true,
        caseSensitive: Boolean = false,
    ): Comparator<MediaFolder> = buildMediaComparator(
        primary = primary,
        secondary = secondary,
        reverse = reverse,
        secondaryReverse = secondaryReverse,
        compareByField = { a, b, field -> compareFolderByField(a, b, field, numeric, caseSensitive) },
        tieBreak = { a, b ->
            val nameCmp = a.name.compareTo(b.name, ignoreCase = true)
            if (nameCmp != 0) nameCmp else compareIds(a.id, b.id)
        },
    )

    private fun compareFolderByField(
        a: MediaFolder,
        b: MediaFolder,
        field: SortField,
        numeric: Boolean,
        caseSensitive: Boolean,
    ): Int = when (field) {
        SortField.NAME, SortField.FILENAME -> compareNames(a.name, b.name, numeric, caseSensitive)
        SortField.DATE -> b.lastModified.compareTo(a.lastModified)
        SortField.DATE_DURATION -> {
            val dateCmp = b.lastModified.compareTo(a.lastModified)
            if (dateCmp != 0) dateCmp else b.totalDurationMs.compareTo(a.totalDurationMs)
        }
        SortField.COUNT -> b.videoCount.compareTo(a.videoCount)
        SortField.SIZE -> b.totalSizeBytes.compareTo(a.totalSizeBytes)
        SortField.DURATION -> b.totalDurationMs.compareTo(a.totalDurationMs)
        SortField.RESOLUTION_FRAMERATE -> 0
        SortField.STATUS_TYPE_LOCATION -> {
            val statusCmp = b.isNew.compareTo(a.isNew)
            if (statusCmp != 0) statusCmp else a.path.compareTo(b.path)
        }
        SortField.NONE -> 0
    }

    fun audioTrackComparator(
        primary: SortField,
        secondary: SortField = SortField.NAME,
        reverse: Boolean = false,
        secondaryReverse: Boolean = false,
        numeric: Boolean = true,
        caseSensitive: Boolean = false,
        ignoreExtension: Boolean = true,
    ): Comparator<AudioTrack> = buildMediaComparator(
        primary = primary,
        secondary = secondary,
        reverse = reverse,
        secondaryReverse = secondaryReverse,
        compareByField = { a, b, field -> compareAudioByField(a, b, field, numeric, caseSensitive, ignoreExtension) },
        tieBreak = { a, b ->
            val titleCmp = a.title.compareTo(b.title, ignoreCase = true)
            if (titleCmp != 0) titleCmp else compareIds(a.id, b.id)
        },
    )

    fun audioAlbumComparator(
        primary: SortField,
        secondary: SortField = SortField.NAME,
        reverse: Boolean = false,
        secondaryReverse: Boolean = false,
        numeric: Boolean = true,
        caseSensitive: Boolean = false,
        ignoreExtension: Boolean = true,
    ): Comparator<AudioAlbum> = buildMediaComparator(
        primary = primary,
        secondary = secondary,
        reverse = reverse,
        secondaryReverse = secondaryReverse,
        compareByField = { a, b, field -> compareAlbumByField(a, b, field, numeric, caseSensitive, ignoreExtension) },
        tieBreak = { a, b ->
            val titleCmp = a.title.compareTo(b.title, ignoreCase = true)
            if (titleCmp != 0) titleCmp
            else {
                val artistCmp = a.artist.compareTo(b.artist, ignoreCase = true)
                if (artistCmp != 0) artistCmp else compareIds(a.id, b.id)
            }
        },
    )

    private fun compareAlbumByField(
        a: AudioAlbum,
        b: AudioAlbum,
        field: SortField,
        numeric: Boolean,
        caseSensitive: Boolean,
        ignoreExtension: Boolean,
    ): Int = when (field) {
        SortField.NAME, SortField.FILENAME -> compareNames(a.title, b.title, numeric, caseSensitive, ignoreExtension)
        SortField.DATE -> b.latestTrackDateModified.compareTo(a.latestTrackDateModified)
        SortField.DATE_DURATION -> {
            val dateCmp = b.latestTrackDateModified.compareTo(a.latestTrackDateModified)
            if (dateCmp != 0) dateCmp else b.trackCount.compareTo(a.trackCount)
        }
        SortField.SIZE, SortField.DURATION -> b.trackCount.compareTo(a.trackCount)
        SortField.RESOLUTION_FRAMERATE -> 0
        SortField.STATUS_TYPE_LOCATION -> a.artist.compareTo(b.artist, ignoreCase = true)
        SortField.COUNT, SortField.NONE -> 0
    }

    fun audioArtistComparator(
        primary: SortField,
        secondary: SortField = SortField.NAME,
        reverse: Boolean = false,
        secondaryReverse: Boolean = false,
        numeric: Boolean = true,
        caseSensitive: Boolean = false,
        ignoreExtension: Boolean = true,
    ): Comparator<AudioArtist> = buildMediaComparator(
        primary = primary,
        secondary = secondary,
        reverse = reverse,
        secondaryReverse = secondaryReverse,
        compareByField = { a, b, field -> compareArtistByField(a, b, field, numeric, caseSensitive, ignoreExtension) },
        tieBreak = { a, b ->
            val nameCmp = a.name.compareTo(b.name, ignoreCase = true)
            if (nameCmp != 0) nameCmp else compareIds(a.id, b.id)
        },
    )

    private fun compareArtistByField(
        a: AudioArtist,
        b: AudioArtist,
        field: SortField,
        numeric: Boolean,
        caseSensitive: Boolean,
        ignoreExtension: Boolean,
    ): Int = when (field) {
        SortField.NAME, SortField.FILENAME -> compareNames(a.name, b.name, numeric, caseSensitive, ignoreExtension)
        SortField.DATE -> b.latestTrackDateModified.compareTo(a.latestTrackDateModified)
        SortField.DATE_DURATION -> {
            val dateCmp = b.latestTrackDateModified.compareTo(a.latestTrackDateModified)
            if (dateCmp != 0) dateCmp else b.trackCount.compareTo(a.trackCount)
        }
        SortField.SIZE, SortField.DURATION -> b.trackCount.compareTo(a.trackCount)
        SortField.RESOLUTION_FRAMERATE, SortField.STATUS_TYPE_LOCATION, SortField.COUNT, SortField.NONE -> 0
    }

    private fun comparePlaylistIdsByDate(idA: String, idB: String): Int {
        val numA = idA.toLongOrNull()
        val numB = idB.toLongOrNull()
        return when {
            numA != null && numB != null -> numB.compareTo(numA)
            numA != null -> -1
            numB != null -> 1
            else -> {
                val customA = idA.removePrefix("custom:").toLongOrNull()
                val customB = idB.removePrefix("custom:").toLongOrNull()
                if (customA != null && customB != null) customB.compareTo(customA)
                else idB.compareTo(idA)
            }
        }
    }

    fun audioPlaylistComparator(
        primary: SortField,
        secondary: SortField = SortField.NAME,
        reverse: Boolean = false,
        secondaryReverse: Boolean = false,
        numeric: Boolean = true,
        caseSensitive: Boolean = false,
        ignoreExtension: Boolean = true,
    ): Comparator<Playlist> = Comparator { a, b ->
        if (primary == SortField.DATE || primary == SortField.DATE_DURATION) {
            val isCustomA = a.id.startsWith("custom:")
            val isCustomB = b.id.startsWith("custom:")
            if (isCustomA != isCustomB) return@Comparator if (isCustomA) 1 else -1
        }
        buildMediaComparator(
            primary = primary,
            secondary = secondary,
            reverse = reverse,
            secondaryReverse = secondaryReverse,
            compareByField = { x: Playlist, y: Playlist, field ->
                comparePlaylistByField(x, y, field, numeric, caseSensitive, ignoreExtension)
            },
            tieBreak = { x, y ->
                val titleCmp = x.title.compareTo(y.title, ignoreCase = true)
                if (titleCmp != 0) titleCmp else compareIds(x.id, y.id)
            },
        ).compare(a, b)
    }

    private fun comparePlaylistByField(
        a: Playlist,
        b: Playlist,
        field: SortField,
        numeric: Boolean,
        caseSensitive: Boolean,
        ignoreExtension: Boolean,
    ): Int = when (field) {
        SortField.NAME, SortField.FILENAME -> compareNames(a.title, b.title, numeric, caseSensitive, ignoreExtension)
        SortField.DATE -> comparePlaylistIdsByDate(a.id, b.id)
        SortField.DATE_DURATION -> {
            val idCmp = comparePlaylistIdsByDate(a.id, b.id)
            if (idCmp != 0) idCmp else b.itemCount.compareTo(a.itemCount)
        }
        SortField.SIZE, SortField.DURATION, SortField.COUNT -> b.itemCount.compareTo(a.itemCount)
        SortField.RESOLUTION_FRAMERATE -> 0
        SortField.STATUS_TYPE_LOCATION -> a.subtitle.compareTo(b.subtitle, ignoreCase = true)
        SortField.NONE -> 0
    }

    fun audioFolderComparator(
        primary: SortField,
        secondary: SortField = SortField.NAME,
        reverse: Boolean = false,
        secondaryReverse: Boolean = false,
        numeric: Boolean = true,
        caseSensitive: Boolean = false,
        ignoreExtension: Boolean = true,
    ): Comparator<AudioFolder> = buildMediaComparator(
        primary = primary,
        secondary = secondary,
        reverse = reverse,
        secondaryReverse = secondaryReverse,
        compareByField = { a, b, field -> compareAudioFolderByField(a, b, field, numeric, caseSensitive, ignoreExtension) },
        tieBreak = { a, b ->
            val nameCmp = a.name.compareTo(b.name, ignoreCase = true)
            if (nameCmp != 0) nameCmp else compareIds(a.id, b.id)
        },
    )

    private fun compareAudioFolderByField(
        a: AudioFolder,
        b: AudioFolder,
        field: SortField,
        numeric: Boolean,
        caseSensitive: Boolean,
        ignoreExtension: Boolean,
    ): Int = when (field) {
        SortField.NAME, SortField.FILENAME -> compareNames(a.name, b.name, numeric, caseSensitive, ignoreExtension)
        SortField.DATE -> b.latestTrackDateModified.compareTo(a.latestTrackDateModified)
        SortField.DATE_DURATION -> {
            val dateCmp = b.latestTrackDateModified.compareTo(a.latestTrackDateModified)
            if (dateCmp != 0) dateCmp else b.trackCount.compareTo(a.trackCount)
        }
        SortField.SIZE, SortField.DURATION, SortField.COUNT -> b.trackCount.compareTo(a.trackCount)
        SortField.RESOLUTION_FRAMERATE -> 0
        SortField.STATUS_TYPE_LOCATION -> a.path.compareTo(b.path)
        SortField.NONE -> 0
    }

    private fun compareAudioByField(
        a: AudioTrack,
        b: AudioTrack,
        field: SortField,
        numeric: Boolean,
        caseSensitive: Boolean,
        ignoreExtension: Boolean,
    ): Int = when (field) {
        SortField.NAME -> compareNames(a.title, b.title, numeric, caseSensitive, ignoreExtension)
        SortField.FILENAME -> compareNames(
            audioTrackFileName(a),
            audioTrackFileName(b),
            numeric,
            caseSensitive,
            ignoreExtension,
        )
        SortField.DATE -> compareIds(b.id, a.id)
        SortField.DATE_DURATION -> {
            val idCmp = compareIds(b.id, a.id)
            if (idCmp != 0) idCmp else b.durationMs.compareTo(a.durationMs)
        }
        SortField.SIZE, SortField.DURATION -> b.durationMs.compareTo(a.durationMs)
        SortField.RESOLUTION_FRAMERATE -> 0
        SortField.STATUS_TYPE_LOCATION -> {
            val typeCmp = fileExtension(a.path).compareTo(fileExtension(b.path))
            if (typeCmp != 0) typeCmp else a.path.compareTo(b.path)
        }
        SortField.COUNT, SortField.NONE -> 0
    }
}
