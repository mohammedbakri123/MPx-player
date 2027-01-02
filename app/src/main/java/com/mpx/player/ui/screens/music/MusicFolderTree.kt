package com.mpx.player.ui.screens.music

import com.mpx.player.domain.model.AudioFolder
import com.mpx.player.ui.screens.local.normalizedTreePath
import java.util.Locale

internal const val SYNTHETIC_AUDIO_FOLDER_ID_PREFIX = "tree:"

/**
 * Returns the immediate subfolders of [parentPath] derived from the flat
 * scanned [folders] list (mirroring Local's subfolder drill-in, #375 / #686).
 *
 * - Paths are canonicalized via [normalizedTreePath] (handling primary-storage
 *   aliases like `/sdcard` -> `/storage/emulated/0` and trailing slashes), with
 *   case-insensitive prefix matching and deduplication.
 * - Intermediate directories that hold no audio files directly — only deeper
 *   subfolders with audio files — are synthesized with `"tree:<path>"` ids and
 *   aggregated subtree track counts / latest modified timestamps so the user
 *   can browse into them like a file manager.
 * - USB OTG (`content://`) paths are skipped because SAF document URIs do not
 *   use POSIX `/` path hierarchy.
 */
internal fun audioSubfoldersOf(
    folders: List<AudioFolder>,
    parentPath: String,
    comparator: Comparator<AudioFolder>? = null,
): List<AudioFolder> {
    if (parentPath.isBlank() || parentPath.startsWith("content://")) return emptyList()
    val target = normalizedTreePath(parentPath)
    if (target.isBlank()) return emptyList()
    val targetPrefix = "$target/"
    val targetLowerPrefix = targetPrefix.lowercase(Locale.US)

    val seenNormalizedLower = mutableSetOf<String>()
    val orderedChildKeys = LinkedHashSet<String>()
    val directChildren = mutableMapOf<String, AudioFolder>()
    val syntheticSegmentNames = mutableMapOf<String, String>()
    val syntheticDescendants = mutableMapOf<String, MutableList<AudioFolder>>()

    for (folder in folders) {
        if (folder.path.isBlank() || folder.path.startsWith("content://")) continue
        val normPath = normalizedTreePath(folder.path)
        val normLower = normPath.lowercase(Locale.US)
        if (!seenNormalizedLower.add(normLower)) continue
        if (normPath.length <= targetPrefix.length) continue
        val matchesPrefix = normPath.startsWith(targetPrefix) ||
            normLower.startsWith(targetLowerPrefix)
        if (!matchesPrefix) continue

        val relative = normPath.substring(targetPrefix.length)
        if (relative.isEmpty()) continue
        val slashIndex = relative.indexOf('/')
        if (slashIndex < 0) {
            val childKey = relative.lowercase(Locale.US)
            orderedChildKeys.add(childKey)
            directChildren.putIfAbsent(childKey, folder)
        } else {
            val childSegment = relative.substring(0, slashIndex)
            if (childSegment.isEmpty()) continue
            val childKey = childSegment.lowercase(Locale.US)
            orderedChildKeys.add(childKey)
            syntheticSegmentNames.putIfAbsent(childKey, childSegment)
            syntheticDescendants.getOrPut(childKey) { mutableListOf() }.add(folder)
        }
    }

    val result = orderedChildKeys.mapNotNull { childKey ->
        directChildren[childKey] ?: syntheticSegmentNames[childKey]?.let { segment ->
            val childPath = "$target/$segment"
            val descendants = syntheticDescendants[childKey].orEmpty()
            AudioFolder(
                id = "$SYNTHETIC_AUDIO_FOLDER_ID_PREFIX$childPath",
                name = segment,
                path = childPath,
                trackCount = descendants.sumOf { it.trackCount },
                isStorageRemovable = descendants.any { it.isStorageRemovable },
                latestTrackDateModified = descendants.maxOfOrNull { it.latestTrackDateModified } ?: 0L,
            )
        }
    }

    return if (comparator != null && result.size > 1) {
        result.sortedWith(comparator)
    } else {
        result
    }
}
