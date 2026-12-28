package com.mpx.player.domain.model

/**
 * Volume-scoped stable identity for one MediaStore row (SD-card support).
 *
 * A MediaStore row `_ID` is unique per volume only: internal storage and a
 * removable SD card can both hold a row with id `42`. Anything that used
 * the bare id as an identity — Lazy list keys, multi-select keys, queue
 * identity, device-playlist member lookup, favourite/history matching —
 * silently confused the two volumes' items: duplicate list keys, selecting
 * one selected the other, a queue could resume or repeat the wrong file,
 * and a device playlist on the SD card resolved its members to internal
 * tracks with the same numeric ids.
 *
 * The volume-qualified `content://` URI (`content://media/<volume>/...`)
 * is unique across volumes by construction (the same precedent as #227's
 * resume key and #278's volume-scoped thumbnail keys), so it is the
 * identity whenever the row has one. The filesystem path is unique too
 * (a different mount point per volume) and covers rows without an `_ID`;
 * the bare id is the last resort for rows with neither.
 *
 * The numeric [id] itself is unchanged — MediaStore lookups and thumbnail
 * loading still need the bare row id.
 */
internal fun mediaStableKey(contentUri: String, path: String, id: String): String =
    contentUri.ifBlank { path.ifBlank { id } }
