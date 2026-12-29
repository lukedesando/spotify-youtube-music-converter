package com.lukedesando.spotifyyoutubemusiclinker

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

internal class ConverterScreen(context: Context, onStep: (Boolean) -> Unit) : ScrollView(context) {
    private val title = TextView(context).apply {
        text = "Spotify to YouTube Music"
        textSize = 22f
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        letterSpacing = -0.02f
    }
    private val gallery = GalleryFrame(context, onStep)
    val source = TextView(context).apply {
        textSize = 16f
        maxLines = 3
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    val track = TextView(context).apply {
        textSize = 14f
        setPadding(0, context.dp(6), 0, 0)
    }
    val result = TextView(context).apply {
        textSize = 16f
        setPadding(0, context.dp(12), 0, 0)
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun button(label: String) = Button(context).apply {
        text = label
        setAllCaps(false)
        textSize = 16f
        minHeight = context.dp(50)
        setPadding(context.dp(12), context.dp(10), context.dp(12), context.dp(10))
        stateListAnimator = null
        backgroundTintList = null
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    val share = button("Share YouTube Music Link")
    val retry = button("Try Again")
    val resolver = button("Resolver settings")
    val changes = button("What’s new · v${BuildConfig.VERSION_NAME}")
    val updates = button("Check for Updates")

    private val actions = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val p = context.dp(18)
        setPadding(p, p, p, p)
        addView(source)
        addView(track)
        addView(result)
        addView(share, row(16))
        addView(retry, row(16))
    }

    private fun row(top: Int) = LinearLayout.LayoutParams(
        MATCH_PARENT, WRAP_CONTENT,
    ).apply { topMargin = context.dp(top) }

    init {
        isFillViewport = true
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(title, row(0))
            addView(gallery, row(18))
            addView(actions, row(16))
            addView(resolver, row(16))
            addView(updates, row(8))
            addView(changes, row(4))
        })
        ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val margin = context.dp(20)
            view.setPadding(safe.left + margin, safe.top + margin, safe.right + margin, safe.bottom + margin)
            insets
        }
    }

    fun applyTheme(scene: GalleryTheme) {
        setBackgroundColor(scene.background.opaque)
        title.setTextColor(scene.ink.opaque)
        gallery.show(scene)
        actions.background = context.panel(scene.frame.opaque, scene.line.opaque)
        source.setTextColor(scene.ink.opaque)
        track.setTextColor(scene.muted.opaque)
        result.setTextColor(scene.ink.opaque)

        val disabled = intArrayOf(-android.R.attr.state_enabled)
        val ripple = ColorStateList.valueOf(scene.accent or 0x33000000)
        for (primary in listOf(share, retry)) {
            primary.setTextColor(ColorStateList(
                arrayOf(disabled, intArrayOf()), intArrayOf(scene.muted.opaque, scene.background.opaque),
            ))
            val fills = StateListDrawable().apply {
                addState(disabled, context.panel(scene.frame.opaque, scene.line.opaque))
                addState(intArrayOf(), context.panel(scene.accent.opaque))
            }
            primary.background = RippleDrawable(ColorStateList.valueOf(0x33000000), fills, null)
        }
        for (secondary in listOf(resolver, updates, changes)) {
            secondary.setTextColor(scene.accent.opaque)
            val surface = if (secondary === resolver) context.panel(scene.background.opaque, scene.line.opaque)
                else context.panel(scene.background.opaque)
            secondary.background = RippleDrawable(ripple, surface, null)
        }
    }
}
