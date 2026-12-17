package com.lukedesando.spotifyyoutubemusiclinker

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

data class BackendResolveResult(
    val musicUrl: String,
    val confidence: Double,
)

class BackendResolverClient private constructor(
    private val baseUrl: String,
    private val connectionFactory: (URL) -> HttpURLConnection,
    private val retryDelayMs: Long,
    private val sleeper: (Long) -> Unit,
) {
    constructor(baseUrl: String) : this(
        baseUrl = baseUrl,
        connectionFactory = { url -> url.openConnection() as HttpURLConnection },
        retryDelayMs = RETRY_DELAY_MS,
        sleeper = { delayMs -> Thread.sleep(delayMs) },
    )

    internal constructor(
        baseUrl: String,
        connectionFactory: (URL) -> HttpURLConnection,
        sleeper: (Long) -> Unit,
    ) : this(
        baseUrl = baseUrl,
        connectionFactory = connectionFactory,
        retryDelayMs = RETRY_DELAY_MS,
        sleeper = sleeper,
    )

    fun resolve(spotifyTrackId: String): Result<BackendResolveResult> {
        if (baseUrl.isBlank()) {
            return Result.failure(IllegalStateException("Backend URL is not configured."))
        }

        return runCatching {
            try {
                resolveOnce(spotifyTrackId)
            } catch (error: IOException) {
                if (!error.isRetryableTransportFailure()) {
                    throw error
                }

                sleeper(retryDelayMs)
                resolveOnce(spotifyTrackId, RETRY_CONNECT_TIMEOUT_MS)
            }
        }
    }

    internal fun checkHealth(): String = try {
        val connection = connectionFactory(URL("${baseUrl.trimEnd('/')}/health"))
        try {
            connection.requestMethod = "GET"
            connection.useCaches = false
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 3_000
            connection.readTimeout = 3_000
            val code = connection.responseCode
            when {
                code != 200 -> "Resolver health check returned HTTP $code."
                connection.inputStream.bufferedReader().use { reader ->
                    HEALTH_OK.matches(reader.readText())
                } -> "Resolver is responding now. You can try again."
                else -> "Unexpected health response. Check the resolver address."
            }
        } finally {
            connection.disconnect()
        }
    } catch (error: SocketTimeoutException) {
        "Resolver check timed out. Check your network, VPN and resolver service."
    } catch (error: IOException) {
        "Couldn’t reach the resolver. Check your network, VPN and resolver service."
    } catch (error: SecurityException) {
        "Network access to the resolver is blocked."
    }

    private fun resolveOnce(spotifyTrackId: String, connectTimeoutMs: Int = TIMEOUT_MS): BackendResolveResult {
        val endpoint = URL("${baseUrl.trimEnd('/')}/resolve")
        val connection = connectionFactory(endpoint)

        return try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { output ->
                output.write("""{"spotify_track_id":"${spotifyTrackId.escapeJson()}"}""".toByteArray())
            }

            val responseCode = connection.responseCode
            val body = if (responseCode in 200..299) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                val errorBody = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException("Backend returned HTTP $responseCode: $errorBody")
            }

            BackendResolveResult(
                musicUrl = body.requiredStringField("music_url"),
                confidence = body.requiredNumberField("confidence"),
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun String.escapeJson(): String {
        return replace("\\", "\\\\").replace("\"", "\\\"")
    }

    private fun String.requiredStringField(name: String): String {
        val pattern = Regex("\"$name\"\\s*:\\s*\"([^\"]+)\"")
        return pattern.find(this)?.groupValues?.get(1)
            ?: throw IOException("Backend response missing $name.")
    }

    private fun String.requiredNumberField(name: String): Double {
        val pattern = Regex("\"$name\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)")
        return pattern.find(this)?.groupValues?.get(1)?.toDouble()
            ?: throw IOException("Backend response missing $name.")
    }

    private companion object {
        val HEALTH_OK = Regex("""\s*\{\s*"status"\s*:\s*"ok"\s*\}\s*""")
        const val TIMEOUT_MS = 5_000
        const val RETRY_CONNECT_TIMEOUT_MS = 10_000
        const val RETRY_DELAY_MS = 1_000L
    }
}

private fun Throwable.isRetryableTransportFailure(): Boolean =
    this is SocketTimeoutException || this is SocketException || this is UnknownHostException

internal fun Throwable.resolutionMessage(): String = when {
    isRetryableTransportFailure() ->
        "Conversion failed during the network request."
    else -> "Could not resolve YouTube Music link: ${message ?: "unknown error"}"
}
