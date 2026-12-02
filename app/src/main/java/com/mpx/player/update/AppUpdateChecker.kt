package com.mpx.player.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.mpx.player.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * In-app self-updater for the GitHub flavor (`BuildConfig.SELF_UPDATE_ENABLED`).
 *
 * - Supports both Stable (`/releases/latest`) and Beta (`/releases?per_page=10`) channels.
 * - Matches the `github` flavor APK for the device's actual primary ABI (`Build.SUPPORTED_ABIS`).
 * - Compares full semver including `-beta.N` pre-release suffixes (`0.4.77` > `0.4.77-beta.8` > `0.4.77-beta.7`).
 * - Reuses cached APK if its version already matches, and guides Android 8+ users to grant
 *   unknown-app-install permission if not yet enabled.
 */
object AppUpdateChecker {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/mohammedbakri123/MPx-player/releases/latest"
    private const val ALL_RELEASES_URL =
        "https://api.github.com/repos/mohammedbakri123/MPx-player/releases?per_page=10"

    data class Release(
        val tag: String,
        val name: String,
        val publishedAt: String,
        val apkUrl: String,
        val apkName: String,
        val apkSize: Long,
        val notes: String = "",
        val isPreRelease: Boolean = false,
    )

    sealed interface CheckResult {
        data class UpToDate(val latestTag: String) : CheckResult
        data class Available(val release: Release) : CheckResult
        data object Failed : CheckResult
    }

    /** The installed release, e.g. "0.4.77-beta.8". */
    fun currentVersion(): String = BuildConfig.VERSION_NAME

    /** True when the currently installed build is itself a pre-release (e.g. -beta.N). */
    fun isBetaBuild(version: String = currentVersion()): Boolean =
        version.contains("-")

    /**
     * Semver compare supporting both core `major.minor.patch` and pre-release suffixes
     * like `-beta.7` vs `-beta.8`, where stable `0.4.77` > `0.4.77-beta.9` > `0.4.77-beta.8`.
     */
    fun compareVersions(a: String, b: String): Int {
        fun parseCore(version: String): List<Int> =
            version.trim().removePrefix("v").substringBefore("-")
                .split(".").map { it.toIntOrNull() ?: 0 }

        fun parsePreRelease(version: String): Pair<Boolean, Int> {
            val cleaned = version.trim().removePrefix("v")
            if (!cleaned.contains("-")) return Pair(true, Int.MAX_VALUE) // stable > any prerelease
            val suffix = cleaned.substringAfter("-")
            val num = Regex("(\\d+)").findAll(suffix).lastOrNull()?.value?.toIntOrNull() ?: 0
            return Pair(false, num)
        }

        val left = parseCore(a)
        val right = parseCore(b)
        for (i in 0 until maxOf(left.size, right.size)) {
            val diff = left.getOrElse(i) { 0 } - right.getOrElse(i) { 0 }
            if (diff != 0) return diff
        }

        val (leftStable, leftPreNum) = parsePreRelease(a)
        val (rightStable, rightPreNum) = parsePreRelease(b)
        if (leftStable != rightStable) return if (leftStable) 1 else -1
        return leftPreNum.compareTo(rightPreNum)
    }

    private fun preferredAbis(): List<String> =
        try {
            Build.SUPPORTED_ABIS?.toList().orEmpty().ifEmpty { listOf("arm64-v8a", "armeabi-v7a") }
        } catch (_: Exception) {
            listOf("arm64-v8a", "armeabi-v7a")
        }

    private fun parseRelease(root: JSONObject): Release? {
        if (root.optBoolean("draft", false)) return null
        val tag = root.optString("tag_name", "")
        if (tag.isBlank()) return null
        val assets = root.optJSONArray("assets") ?: return null

        val apkAssets = buildList {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val url = asset.optString("browser_download_url", "")
                if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                    add(Triple(name, url, asset.optLong("size", 0L)))
                }
            }
        }
        if (apkAssets.isEmpty()) return null

        // Prefer the `github` flavor APK so self-update stays enabled, matching the device's ABI.
        val githubApks = apkAssets.filter { "github" in it.first.lowercase() }.ifEmpty { apkAssets }
        val abis = preferredAbis()
        val chosen = abis.firstNotNullOfOrNull { abi ->
            githubApks.firstOrNull { abi in it.first.lowercase() }
        } ?: githubApks.firstOrNull { "universal" in it.first.lowercase() }
            ?: githubApks.first()

        return Release(
            tag = tag,
            name = root.optString("name", tag).ifBlank { tag },
            publishedAt = root.optString("published_at", ""),
            apkUrl = chosen.second,
            apkName = chosen.first,
            apkSize = chosen.third,
            notes = root.optString("body", "").trim(),
            isPreRelease = root.optBoolean("prerelease", false) || tag.contains("-"),
        )
    }

    private suspend fun fetchLatestRelease(includePreReleases: Boolean): Release? = withContext(Dispatchers.IO) {
        try {
            val endpoint = if (includePreReleases) ALL_RELEASES_URL else LATEST_RELEASE_URL
            val connection = URL(endpoint).openConnection() as HttpURLConnection
            connection.apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MPx-player")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val body = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            if (!includePreReleases) {
                parseRelease(JSONObject(body))
            } else {
                val array = JSONArray(body)
                var best: Release? = null
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val parsed = parseRelease(item) ?: continue
                    if (best == null || compareVersions(parsed.tag, best.tag) > 0) {
                        best = parsed
                    }
                }
                best
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Compare the latest release against the installed version. */
    suspend fun checkForUpdate(includePreReleases: Boolean = isBetaBuild()): CheckResult {
        val latest = fetchLatestRelease(includePreReleases) ?: return CheckResult.Failed
        return if (compareVersions(latest.tag, currentVersion()) > 0) {
            CheckResult.Available(latest)
        } else {
            CheckResult.UpToDate(latest.tag)
        }
    }

    /** The cached update APK, when one was already downloaded. */
    fun cachedApkFile(context: Context): File =
        File(File(context.cacheDir, "updates").apply { mkdirs() }, "latest.apk")

    private fun apkFileVersion(context: Context, file: File): String? {
        return try {
            @Suppress("DEPRECATION")
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            }
            info?.versionName
        } catch (_: Exception) {
            null
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: Release,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File? = withContext(Dispatchers.IO) {
        val file = cachedApkFile(context)
        val cachedVersion = if (file.exists()) apkFileVersion(context, file) else null
        if (cachedVersion != null && compareVersions(cachedVersion, release.tag) == 0) {
            onProgress(file.length(), file.length())
            return@withContext file
        }
        try {
            val connection = URL(release.apkUrl).openConnection() as HttpURLConnection
            connection.apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "MPx-player")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
            var downloaded = 0L
            connection.inputStream.use { input ->
                FileOutputStream(file).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                }
            }
            file
        } catch (_: Exception) {
            try {
                file.delete()
            } catch (_: Exception) {
            }
            null
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openUnknownSourcesSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Open the package installer for a downloaded APK. False when it cannot start. */
    fun installApk(context: Context, file: File): Boolean {
        return try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
