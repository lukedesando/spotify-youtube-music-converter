package com.lukedesando.spotifyyoutubemusiclinker

import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

internal fun trustedTransport(uri: URI): Boolean {
    if (uri.scheme == "https") return true
    val parts = uri.host?.split('.') ?: return false
    return uri.scheme == "http" && parts.size == 4 && parts[0] == "100" &&
        parts.all { (it.toIntOrNull() ?: -1) in 0..255 && it.toInt().toString() == it } &&
        parts[1].toInt() in 64..127
}

internal data class Release(val number: Int, val notes: String, val digest: String) {
    val version get() = "0.1.$number"
    val url get() = "https://github.com/$REPO/releases/download/android-$version/converter.apk"
}

private const val REPO = "lukedesando/spotify-youtube-music-converter"
private const val MAX_APK = 64 * 1024 * 1024

internal fun parseReleases(json: String): List<Release> {
    val list = JSONArray(json)
    val tag = Regex("android-0[.]1[.]([1-9][0-9]*)")
    return (0 until list.length()).mapNotNull { i ->
        val item = list.getJSONObject(i)
        if (item.optBoolean("draft") || item.optBoolean("prerelease")) return@mapNotNull null
        val match = tag.matchEntire(item.optString("tag_name")) ?: return@mapNotNull null
        val number = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
        val assets = item.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .singleOrNull { it.optString("name") == "converter.apk" } ?: return@mapNotNull null
        Release(number, item.optString("body").take(500), apk.optString("digest"))
    }.sortedByDescending { it.number }
}

internal fun checkReleases(): List<Release> {
    val data = java.io.ByteArrayOutputStream()
    fetch("https://api.github.com/repos/$REPO/releases?per_page=30", 2_000_000) { bytes, size ->
        data.write(bytes, 0, size)
    }
    return parseReleases(data.toString("UTF-8"))
}

internal fun download(release: Release, file: File) {
    require(Regex("sha256:[0-9a-f]{64}").matches(release.digest)) { "Missing APK checksum." }
    val digest = MessageDigest.getInstance("SHA-256")
    file.outputStream().use { output ->
        fetch(release.url, MAX_APK) { bytes, count ->
            digest.update(bytes, 0, count)
            output.write(bytes, 0, count)
        }
    }
    val hash = digest.digest().joinToString("") { "%02x".format(it) }
    check("sha256:$hash" == release.digest) { "APK checksum failed." }
}

private fun fetch(address: String, limit: Int, consume: (ByteArray, Int) -> Unit) {
    var url = URL(address)
    repeat(4) {
        require(url.protocol == "https" && url.userInfo == null &&
            url.host in setOf("api.github.com", "github.com", "release-assets.githubusercontent.com",
                "objects.githubusercontent.com")) { "Unexpected download host." }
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
                            check(total <= limit) { "Download too large." }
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
