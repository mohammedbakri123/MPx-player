package com.mpx.player.network

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

data class SavedNetworkServer(
    val id: String,
    val name: String,
    val url: String,
    val username: String = "",
    val password: String = "",
)

data class NetworkDirectoryEntry(
    val name: String,
    val url: String,
    val isDirectory: Boolean,
)

/**
 * Lightweight zero-dependency WebDAV (`PROPFIND`) + HTTP directory index browser
 * and SharedPreferences store for saved media servers (Tier 3).
 */
object WebDavBrowser {
    private const val PREFS_NAME = "mpx_network_servers"
    private const val KEY_SERVERS = "servers_json"

    private val MEDIA_EXTENSIONS = setOf(
        "mp4", "mkv", "avi", "webm", "mov", "m4v", "ts", "m2ts", "flv", "wmv", "3gp", "m3u", "m3u8", "mpd",
        "mp3", "flac", "opus", "ogg", "m4a", "aac", "wav", "wma", "alac",
    )

    fun loadServers(context: Context): List<SavedNetworkServer> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SERVERS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        SavedNetworkServer(
                            id = obj.optString("id", i.toString()),
                            name = obj.optString("name", ""),
                            url = obj.optString("url", ""),
                            username = obj.optString("username", ""),
                            password = obj.optString("password", ""),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveServers(context: Context, servers: List<SavedNetworkServer>) {
        val arr = JSONArray()
        servers.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("url", s.url)
                    put("username", s.username)
                    put("password", s.password)
                },
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SERVERS, arr.toString())
            .apply()
    }

    fun buildPlayableUrl(rawUrl: String, username: String, password: String): String {
        if (username.isBlank()) return rawUrl
        val schemeIdx = rawUrl.indexOf("://")
        if (schemeIdx <= 0) return rawUrl
        val afterScheme = rawUrl.substring(schemeIdx + 3)
        if (afterScheme.substringBefore("/").contains("@")) return rawUrl
        val encUser = URLEncoder.encode(username, "UTF-8")
        val encPass = URLEncoder.encode(password, "UTF-8")
        val prefix = rawUrl.substring(0, schemeIdx + 3)
        return "$prefix$encUser:$encPass@$afterScheme"
    }

    fun listDirectory(
        directoryUrl: String,
        username: String = "",
        password: String = "",
    ): Result<List<NetworkDirectoryEntry>> = runCatching {
        val normalized = if (directoryUrl.endsWith("/")) directoryUrl else "$directoryUrl/"
        val authHeader = if (username.isNotBlank()) {
            val token = Base64.encodeToString("$username:$password".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            "Basic $token"
        } else null

        // 1. Try WebDAV PROPFIND (Depth: 1) first
        val davEntries = tryPropfind(normalized, authHeader)
        if (davEntries != null) {
            return@runCatching davEntries
        }

        // 2. Fallback to standard HTTP GET HTML directory index
        listHttpIndex(normalized, authHeader)
    }

    private fun tryPropfind(urlStr: String, authHeader: String?): List<NetworkDirectoryEntry>? {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "PROPFIND"
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Depth", "1")
                setRequestProperty("Accept", "application/xml, text/xml")
                if (authHeader != null) setRequestProperty("Authorization", authHeader)
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) return null
                val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                if (!xml.contains("href", ignoreCase = true)) return null
                parseWebDavXml(urlStr, xml)
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun listHttpIndex(urlStr: String, authHeader: String?): List<NetworkDirectoryEntry> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 10_000
            if (authHeader != null) setRequestProperty("Authorization", authHeader)
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code")
            }
            val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parseHtmlIndex(urlStr, html)
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseWebDavXml(baseUrl: String, xml: String): List<NetworkDirectoryEntry> {
        val baseUri = URI(baseUrl)
        val basePath = baseUri.path.trimEnd('/')
        val responseRegex = Regex("""<[^>]*response[^>]*>(.*?)</[^>]*response>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val hrefRegex = Regex("""<[^>]*href[^>]*>(.*?)</[^>]*href>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val entries = mutableListOf<NetworkDirectoryEntry>()

        for (match in responseRegex.findAll(xml)) {
            val block = match.groupValues[1]
            val hrefRaw = hrefRegex.find(block)?.groupValues?.get(1)?.trim() ?: continue
            val resolved = runCatching { baseUri.resolve(hrefRaw) }.getOrNull() ?: continue
            val resolvedPath = resolved.path.trimEnd('/')
            if (resolvedPath == basePath || resolvedPath.isEmpty()) continue

            val isDir = block.contains("collection", ignoreCase = true) || hrefRaw.endsWith("/")
            val decodedName = runCatching {
                URLDecoder.decode(resolvedPath.substringAfterLast('/'), "UTF-8")
            }.getOrDefault(resolvedPath.substringAfterLast('/'))
            if (decodedName.isBlank()) continue
            if (!isDir && !isMediaFile(decodedName)) continue

            entries.add(
                NetworkDirectoryEntry(
                    name = decodedName,
                    url = resolved.toString(),
                    isDirectory = isDir,
                ),
            )
        }
        return entries.sortedWith(compareByDescending<NetworkDirectoryEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    internal fun parseHtmlIndex(baseUrl: String, html: String): List<NetworkDirectoryEntry> {
        val baseUri = URI(baseUrl)
        val linkRegex = Regex("""href\s*=\s*["']([^"'#?]+)["']""", RegexOption.IGNORE_CASE)
        val seen = HashSet<String>()
        val entries = mutableListOf<NetworkDirectoryEntry>()

        for (match in linkRegex.findAll(html)) {
            val href = match.groupValues[1].trim()
            if (href.isEmpty() || href == "/" || href == "./" || href == "../" || href.startsWith("..")) continue
            val resolved = runCatching { baseUri.resolve(href) }.getOrNull() ?: continue
            val urlStr = resolved.toString()
            if (urlStr == baseUrl || !seen.add(urlStr)) continue

            val isDir = href.endsWith("/")
            val rawName = resolved.path.trimEnd('/').substringAfterLast('/')
            val decodedName = runCatching { URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName)
            if (decodedName.isBlank()) continue
            if (!isDir && !isMediaFile(decodedName)) continue

            entries.add(
                NetworkDirectoryEntry(
                    name = decodedName,
                    url = urlStr,
                    isDirectory = isDir,
                ),
            )
        }
        return entries.sortedWith(compareByDescending<NetworkDirectoryEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    internal fun isMediaFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in MEDIA_EXTENSIONS
    }
}
