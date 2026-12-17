package com.lukedesando.spotifyyoutubemusiclinker

// Main-thread only. Identity distinguishes successive shares of the same track.
internal class ResolutionAttempts {
    class Attempt(val trackId: String)

    private var active: Attempt? = null
    private var failedAttempt: Attempt? = null

    fun reset() {
        active = null
        failedAttempt = null
    }

    fun start(trackId: String): Attempt {
        failedAttempt = null
        return Attempt(trackId).also { active = it }
    }

    fun finish(attempt: Attempt, failed: Boolean): Boolean {
        if (active !== attempt) return false
        active = null
        if (failed) failedAttempt = attempt
        return true
    }

    fun isCurrentFailure(attempt: Attempt) = failedAttempt === attempt

    fun retry(): Attempt? = failedAttempt?.let { start(it.trackId) }
}
