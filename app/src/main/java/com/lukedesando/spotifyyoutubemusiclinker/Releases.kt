package com.lukedesando.spotifyyoutubemusiclinker

import org.json.JSONArray
import java.io.IOException
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal fun trustedTransport(uri: URI): Boolean {
    if (uri.scheme == "https") return true
    val parts = uri.host?.split('.') ?: return false
    return uri.scheme == "http" && parts.size == 4 && parts[0] == "100" &&
        parts.all { (it.toIntOrNull() ?: -1) in 0..255 && it.toInt().toString() == it } &&
        parts[1].toInt() in 64..127
}

internal data class Release(val number: Int, val notes: String) {
    val version get() = "0.1.$number"
}

private const val REPO = "lukedesando/spotify-youtube-music-converter"

internal fun parseReleases(json: String): List<Release> {
    val list = JSONArray(json)
    val tag = Regex("android-0[.]1[.]([1-9][0-9]*)")
    return (0 until list.length()).mapNotNull { i ->
        val item = list.getJSONObject(i)
        if (item.optBoolean("draft") || item.optBoolean("prerelease")) return@mapNotNull null
        val match = tag.matchEntire(item.optString("tag_name")) ?: return@mapNotNull null
        val number = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
        val assets = item.getJSONArray("assets")
        val apkCount = (0 until assets.length()).count { assets.getJSONObject(it).optString("name") == "converter.apk" }
        if (apkCount != 1 || number == Int.MAX_VALUE) return@mapNotNull null
        Release(number, item.optString("body").take(500))
    }.sortedByDescending { it.number }
}

internal fun checkReleases(): List<Release> {
    val data = java.io.ByteArrayOutputStream()
    fetch("https://api.github.com/repos/$REPO/releases?per_page=30", 2_000_000) { bytes, size ->
        data.write(bytes, 0, size)
    }
    return parseReleases(data.toString("UTF-8"))
}

internal fun releaseSummary(releases: List<Release>, installed: String, versionCode: Int): String {
    val latest = releases.firstOrNull() ?: return "No published Android release yet."
    if (latest.number + 1 <= versionCode) return "Version $installed is up to date."
    val changes = releases.filter { it.number + 1 > versionCode }
        .joinToString("\n\n") { "v${it.version}  ${it.notes}" }
    return "Installed v$installed · Latest v${latest.version}\n\n" +
        "This app checks for updates but doesn’t install them.\n\nRecent changes\n$changes"
}

private fun fetch(address: String, limit: Int, consume: (ByteArray, Int) -> Unit) {
    var url = URL(address)
    repeat(4) {
        require(url.protocol == "https" && url.userInfo == null &&
            url.host == "api.github.com") { "Unexpected release information host." }
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 20000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "SpotifyYouTubeMusicConverter")
            when (val code = connection.responseCode) {
                301, 302, 303, 307, 308 -> url = URL(url, connection.getHeaderField("Location"))
                200 -> {
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(16384)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            check(total <= limit) { "Release information too large." }
                            consume(buffer, count)
                        }
                    }
                    return
                }
                403, 429 -> throw IOException("GitHub temporarily limited requests. Try again later.")
                else -> throw IOException("GitHub returned HTTP $code.")
            }
        } finally {
            connection.disconnect()
        }
    }
    throw IOException("Too many redirects.")
}
