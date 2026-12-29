package com.lukedesando.spotifyyoutubemusiclinker

import android.app.Activity
import android.app.AlertDialog
import android.widget.Button

internal class AppUpdates(private val activity: Activity) {
    private fun message(text: String) {
        AlertDialog.Builder(activity).setTitle("App updates").setMessage(text)
            .setPositiveButton("Close", null).show()
    }

    fun check(button: Button) {
        button.isEnabled = false
        button.text = "Checking GitHub…"
        Thread {
            val result = runCatching { checkReleases() }
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                button.isEnabled = true
                button.text = "Check for Updates"
                result.fold(
                    onSuccess = { message(releaseSummary(it, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)) },
                    onFailure = { message("Couldn’t check for updates. Please try again later.") },
                )
            }
        }.start()
    }
}
