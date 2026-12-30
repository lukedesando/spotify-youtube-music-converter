package com.lukedesando.spotifyyoutubemusiclinker

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.widget.EditText
import androidx.core.view.WindowCompat
import java.net.URI

class MainActivity : Activity() {
    private val updates by lazy { AppUpdates(this) }

    private lateinit var screen: ConverterScreen
    private val appearance by lazy { getSharedPreferences("appearance", MODE_PRIVATE) }
    private val themes by lazy {
        ThemeSelection(
            read = { appearance.getString("theme", null) },
            save = { appearance.edit().putString("theme", it).apply() },
        )
    }
    private val settings by lazy { getSharedPreferences("resolver", MODE_PRIVATE) }
    private val resolverUrl: String
        get() = settings.getString("url", null) ?: BuildConfig.RESOLVER_BASE_URL
    private var currentYoutubeMusicUrl: String? = null
    private val attempts = ResolutionAttempts()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        screen = ConverterScreen(this) { previous -> applyTheme(themes.step(previous)) }
        screen.retry.setOnClickListener { attempts.retry()?.let { resolveWithBackend(it) } }
        screen.share.setOnClickListener { shareYoutubeMusicLink() }
        screen.resolver.setOnClickListener { editResolver() }
        screen.changes.setOnClickListener { showChanges() }
        screen.updates.setOnClickListener { updates.check(screen.updates) }
        // Paint the saved scene before the first frame. The system bars belong to the attached window.
        screen.applyTheme(themes.current)
        setContentView(screen)
        screen.post { applyWindowTheme(themes.current) }
        renderIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        // A separate share-target activity may have changed the device-wide selection.
        if (themes.refresh()) applyTheme(themes.current)
    }

    private fun applyTheme(scene: GalleryTheme) {
        screen.applyTheme(scene)
        applyWindowTheme(scene)
    }

    private fun applyWindowTheme(scene: GalleryTheme) {
        if (!screen.isAttachedToWindow || isFinishing || isDestroyed) return
        window.setBackgroundDrawable(ColorDrawable(scene.background.opaque))
        WindowCompat.getInsetsController(window, screen).apply {
            isAppearanceLightStatusBars = scene.light
            isAppearanceLightNavigationBars = scene.light
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderIntent(intent)
    }

    private fun showChanges() {
        val notes = try {
            assets.open("recent-changes.txt").bufferedReader().use { it.readText() }
        } catch (_: java.io.IOException) {
            "Local build. Change history is included in CI builds."
        }
        AlertDialog.Builder(this)
            .setTitle("Recent changes · v${BuildConfig.VERSION_NAME}")
            .setMessage(notes.trimEnd() + "\n\nLauncher icon: Twemoji Musical Notes by Twitter, Inc. " +
                "and contributors · CC BY 4.0")
            .setPositiveButton("Close", null)
            .show()
    }

    private fun editResolver() {
        val input = EditText(this).apply {
            setSingleLine()
            hint = "https://host:port"
            setText(resolverUrl)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Resolver URL")
            .setMessage("Use a trusted server. It receives your track IDs. HTTP is unencrypted.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val url = input.text.toString().trim().trimEnd('/')
            val uri = runCatching { URI(url) }.getOrNull()
            if (uri == null || uri.scheme !in listOf("http", "https") ||
                uri.host.isNullOrBlank() || uri.userInfo != null || uri.query != null ||
                uri.fragment != null || uri.port == 0 || uri.port > 65535
            ) {
                input.error = "Enter an HTTP or HTTPS base URL without credentials or query parameters."
                return@setOnClickListener
            }
            if (!BuildConfig.DEBUG && !trustedTransport(uri)) {
                input.error = "Use HTTPS or your private Tailscale IPv4 address."
                return@setOnClickListener
            }
            settings.edit().putString("url", url).apply()
            dialog.dismiss()
            renderIntent(intent)
        }
    }

    private fun renderIntent(intent: Intent?) {
        val sharedText = intent?.sharedText()
        val trackId = SpotifyTrackUrlParser.extractTrackId(sharedText)
        attempts.reset()
        screen.retry.visibility = View.GONE
        screen.share.visibility = View.VISIBLE
        currentYoutubeMusicUrl = null

        screen.source.text = when {
            sharedText.isNullOrBlank() -> "Share a track from Spotify to convert its link."
            trackId == null -> "That isn’t a Spotify track link. Share a song from Spotify."
            else -> sharedText
        }
        screen.track.visibility = if (trackId == null) View.GONE else View.VISIBLE
        screen.track.text = if (trackId == null) "" else "Spotify track ID: $trackId"
        screen.result.visibility = if (trackId == null) View.GONE else View.VISIBLE
        screen.share.isEnabled = false
        when {
            trackId == null -> screen.result.text = ""
            resolverUrl.isBlank() -> screen.result.text = "Enter your server address in Resolver settings."
            else -> resolveWithBackend(attempts.start(trackId))
        }
    }

    private fun Intent.sharedText(): String? {
        if (action != Intent.ACTION_SEND || type != "text/plain") {
            return null
        }

        return getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
    }

    private fun shareYoutubeMusicLink() {
        val musicUrl = currentYoutubeMusicUrl ?: return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, musicUrl)
        }

        startActivity(Intent.createChooser(shareIntent, "Share YouTube Music link"))
    }

    private fun resolveWithBackend(attempt: ResolutionAttempts.Attempt) {
        screen.retry.visibility = View.GONE
        screen.share.visibility = View.VISIBLE
        screen.result.text = "Finding your track on YouTube Music…"
        val resolverClient = BackendResolverClient(resolverUrl)
        Thread {
            val result = resolverClient.resolve(attempt.trackId)
            runOnUiThread {
                if (isDestroyed || isFinishing || !attempts.finish(attempt, result.isFailure)) {
                    return@runOnUiThread
                }

                result.fold(
                    onSuccess = { resolved ->
                        currentYoutubeMusicUrl = resolved.musicUrl
                        screen.result.text =
                            "YouTube Music URL: ${resolved.musicUrl}\nConfidence: ${resolved.confidence}"
                        screen.share.isEnabled = true
                    },
                    onFailure = { error ->
                        currentYoutubeMusicUrl = null
                        showFailure(attempt, error.resolutionMessage(), resolverClient)
                        screen.share.visibility = View.GONE
                        screen.retry.visibility = View.VISIBLE
                    },
                )
            }
        }.start()
    }

    private fun showFailure(attempt: ResolutionAttempts.Attempt, message: String, resolverClient: BackendResolverClient) {
        screen.result.text = "$message\nChecking resolver…"
        Thread {
            val status = resolverClient.checkHealth()
            runOnUiThread {
                if (!isDestroyed && !isFinishing && attempts.isCurrentFailure(attempt)) {
                    screen.result.text = "$message\n$status"
                }
            }
        }.start()
    }
}
