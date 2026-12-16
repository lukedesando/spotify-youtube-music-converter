package com.lukedesando.spotifyyoutubemusiclinker

// Main-thread only. Identity distinguishes successive shares of the same track.
internal class ResolutionAttempts {
    class Attempt(val trackId: String)

    private var active: Attempt? = null
    private var failedTrack: String? = null

    fun reset() {
        active = null
        failedTrack = null
    }

    fun start(trackId: String): Attempt {
        failedTrack = null
        return Attempt(trackId).also { active = it }
    }

    fun finish(attempt: Attempt, failed: Boolean): Boolean {
        if (active !== attempt) return false
        active = null
        if (failed) failedTrack = attempt.trackId
        return true
    }

    fun retry(): Attempt? = failedTrack?.let { start(it) }
}
