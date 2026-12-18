package com.lukedesando.spotifyyoutubemusiclinker

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Button
import androidx.core.content.FileProvider
import java.io.File

internal class AppUpdates(private val activity: Activity) {
    private var pending: File? = null

    private fun message(text: String) {
        AlertDialog.Builder(activity).setTitle("App updates").setMessage(text)
            .setPositiveButton("Close", null).show()
    }

    private fun <T> runTask(button: Button, label: String, work: () -> T, done: (T) -> Unit) {
        button.isEnabled = false
        button.text = label
        Thread {
            val result = runCatching(work)
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                button.isEnabled = true
                button.text = "Check for Updates"
                result.fold(done) { message(it.message ?: "Update failed. Please try again.") }
            }
        }.start()
    }

    fun check(button: Button) {
        runTask(button, "Checking GitHub…", ::checkReleases) { releases ->
            val latest = releases.firstOrNull()
            val installed = BuildConfig.VERSION_NAME
            when {
                latest == null -> message("No published Android release yet.")
                BuildConfig.DEBUG -> message("Installed debug build $installed. Install the signed release " +
                    "${latest.version} from GitHub once to enable updates.")
                latest.number + 1 <= BuildConfig.VERSION_CODE -> message("Version $installed is up to date.")
                else -> {
                    val changes = releases.filter { it.number + 1 > BuildConfig.VERSION_CODE }
                        .joinToString("\n\n") { "v${it.version}  ${it.notes}" }
                    AlertDialog.Builder(activity)
                        .setTitle("Update to v${latest.version}")
                        .setMessage("Installed v$installed\n\nRecent changes\n$changes")
                        .setNegativeButton("Later", null)
                        .setPositiveButton("Download and Install") { _, _ ->
                            runTask(button, "Downloading and verifying…", { verifiedApk(latest) }) {
                                install(it)
                            }
                        }.show()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifiedApk(release: Release): File {
        val dir = File(activity.cacheDir, "updates").apply { mkdirs() }
        val file = File.createTempFile("converter-", ".apk", dir)
        try {
            download(release, file)
            val pm = activity.packageManager
            val installed = pm.getPackageInfo(activity.packageName, PackageManager.GET_SIGNATURES)
            val apk = pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)
            val signer = installed.signatures?.singleOrNull()
            check(apk != null && apk.packageName == activity.packageName &&
                apk.versionCode == release.number + 1 && apk.versionCode > installed.versionCode &&
                signer != null && signer == apk.signatures?.singleOrNull()) {
                "The package, version or signing certificate does not match. Update stopped."
            }
            dir.listFiles()?.filter { it != file && it.lastModified() < System.currentTimeMillis() - 86400000L }
                ?.forEach { it.delete() }
            return file
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    fun resumeInstall() {
        val file = pending ?: return
        pending = null
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            message("Installation permission was not granted. Your current version is unchanged.")
            return
        }
        install(file)
    }

    private fun install(file: File) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
                pending = file
                activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activity.packageName}")))
                return
            }
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.updates", file)
            activity.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: RuntimeException) {
            pending = null
            message("Could not open Android’s installer. Check installation permissions and try again.")
        }
    }
}
