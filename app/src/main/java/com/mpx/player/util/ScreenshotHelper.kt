package com.mpx.player.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Captures a video frame screenshot via mpv's `screenshot-to-file` into a temporary
 * cache file and publishes it to `Pictures/MPx Player` via MediaStore (Android 10+)
 * or the public Pictures directory (legacy Android).
 */
object ScreenshotHelper {
    private const val TAG = "ScreenshotHelper"
    private const val FOLDER_NAME = "MPx Player"

    fun captureAndSave(
        context: Context,
        takeScreenshot: (String) -> Boolean,
    ): Boolean {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "MPx_$timestamp.png"
        val tempFile = File(context.cacheDir, "shot_$timestamp.png")
        try {
            if (tempFile.exists()) tempFile.delete()
            val ok = takeScreenshot(tempFile.absolutePath)
            if (!ok) return false
            // mpv executes screenshot-to-file synchronously on the command thread,
            // but wait briefly if the file is still flushing to disk.
            var attempts = 0
            while ((!tempFile.exists() || tempFile.length() == 0L) && attempts < 10) {
                Thread.sleep(50L)
                attempts++
            }
            if (!tempFile.exists() || tempFile.length() == 0L) return false

            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/$FOLDER_NAME",
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return false
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        tempFile.inputStream().use { input -> input.copyTo(out) }
                    } ?: return false
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, doneValues, null, null)
                    true
                } catch (e: Exception) {
                    Log.w(TAG, "Failed writing screenshot to MediaStore", e)
                    resolver.delete(uri, null, null)
                    false
                }
            } else {
                @Suppress("DEPRECATION")
                val picturesDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    FOLDER_NAME,
                ).apply { mkdirs() }
                val destFile = File(picturesDir, fileName)
                tempFile.copyTo(destFile, overwrite = true)
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf("image/png"),
                    null,
                )
                true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Screenshot capture failed", e)
            return false
        } finally {
            try {
                if (tempFile.exists()) tempFile.delete()
            } catch (_: Exception) {
            }
        }
    }
}
