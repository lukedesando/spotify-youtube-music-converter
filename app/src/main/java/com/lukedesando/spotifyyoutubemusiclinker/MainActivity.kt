package com.lukedesando.spotifyyoutubemusiclinker

import android.app.Activity
import android.app.AlertDialog
import android.widget.EditText
import java.net.URI
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val updates by lazy { AppUpdates(this) }

    override fun onResume() {
        super.onResume()
        updates.resumeInstall()
    }

    private lateinit var sharedTextView: TextView
    private lateinit var trackIdView: TextView
    private lateinit var youtubeMusicUrlView: TextView
    private lateinit var shareButton: Button
    private val settings by lazy { getSharedPreferences("resolver", MODE_PRIVATE) }
    private val resolverUrl: String
        get() = settings.getString("url", null) ?: BuildConfig.RESOLVER_BASE_URL
    private var currentYoutubeMusicUrl: String? = null
    private lateinit var retryButton: Button
    private val attempts = ResolutionAttempts()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(createContentView())
        })
        renderIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderIntent(intent)
    }

    private fun createContentView(): LinearLayout {
        val padding = (24 * resources.displayMetrics.density).toInt()

        sharedTextView = TextView(this).apply {
            textSize = 16f
        }
        trackIdView = TextView(this).apply {
            textSize = 20f
        }
        youtubeMusicUrlView = TextView(this).apply {
            textSize = 16f
        }
        retryButton = Button(this).apply {
            text = "Try Again"
            visibility = View.GONE
            setOnClickListener {
                attempts.retry()?.let { resolveWithBackend(it) }
            }
        }
        shareButton = Button(this).apply {
            text = "Share YouTube Music Link"
            isEnabled = false
            setOnClickListener {
                shareYoutubeMusicLink()
            }
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padding, padding, padding, padding)
            addView(
                TextView(context).apply {
                    text = "Shared Spotify link"
                    textSize = 24f
                },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
            addView(sharedTextView)
            addView(trackIdView)
            addView(youtubeMusicUrlView)
            addView(retryButton)
            addView(shareButton)
            addView(Button(context).apply {
                text = "Resolver settings"
                setOnClickListener { editResolver() }
            })
            addView(Button(context).apply {
                text = "What’s new · v${BuildConfig.VERSION_NAME}"
                setOnClickListener {
                    val notes = try {
                        assets.open("recent-changes.txt").bufferedReader().use { it.readText() }
                    } catch (_: java.io.IOException) {
                        "Local build. Change history is included in CI builds."
                    }
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Recent changes · v${BuildConfig.VERSION_NAME}")
                        .setMessage(notes)
                        .setPositiveButton("Close", null)
                        .show()
                }
            })
            addView(Button(context).apply {
                text = "Check for Updates"
                setOnClickListener { updates.check(this) }
            })
        }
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
        retryButton.visibility = View.GONE
        shareButton.visibility = View.VISIBLE
        currentYoutubeMusicUrl = null

        sharedTextView.text = "Shared text: ${sharedText ?: "None"}"
        trackIdView.text = if (trackId == null) {
            "Spotify track ID: not found"
        } else {
            "Spotify track ID: $trackId"
        }

        shareButton.isEnabled = false
        when {
            trackId == null -> {
                youtubeMusicUrlView.text = "YouTube Music URL: not available"
            }
            resolverUrl.isBlank() -> {
                youtubeMusicUrlView.text =
                    "Open Resolver settings to enter your server address."
            }
            else -> {
                resolveWithBackend(attempts.start(trackId))
            }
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
        retryButton.visibility = View.GONE
        shareButton.visibility = View.VISIBLE
        youtubeMusicUrlView.text = "Resolving with backend..."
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
                        youtubeMusicUrlView.text =
                            "YouTube Music URL: ${resolved.musicUrl}\nConfidence: ${resolved.confidence}"
                        shareButton.isEnabled = true
                    },
                    onFailure = { error ->
                        currentYoutubeMusicUrl = null
                        showFailure(attempt, error.resolutionMessage(), resolverClient)
                        shareButton.visibility = View.GONE
                        retryButton.visibility = View.VISIBLE
                    },
                )
            }
        }.start()
    }

    private fun showFailure(attempt: ResolutionAttempts.Attempt, message: String, resolverClient: BackendResolverClient) {
        youtubeMusicUrlView.text = "$message\nChecking resolver…"
        Thread {
            val status = resolverClient.checkHealth()
            runOnUiThread {
                if (!isDestroyed && !isFinishing && attempts.isCurrentFailure(attempt)) {
                    youtubeMusicUrlView.text = "$message\n$status"
                }
            }
        }.start()
    }
}
