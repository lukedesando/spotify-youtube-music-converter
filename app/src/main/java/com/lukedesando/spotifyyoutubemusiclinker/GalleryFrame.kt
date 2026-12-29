package com.lukedesando.spotifyyoutubemusiclinker

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

internal fun Context.dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

internal fun Context.panel(fill: Int, border: Int? = null) = GradientDrawable().apply {
    cornerRadius = dp(16).toFloat()
    setColor(fill)
    if (border != null) setStroke(dp(1), border)
}

internal class GalleryFrame(context: Context, private val onStep: (previous: Boolean) -> Unit) : FrameLayout(context) {
    private val picture = ImageView(context).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val caption = TextView(context).apply {
        gravity = Gravity.CENTER
        textSize = 15f
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private val credit = TextView(context).apply {
        gravity = Gravity.CENTER
        textSize = 14f
        setPadding(0, context.dp(2), 0, 0)
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val captionBlock = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(context.dp(48), context.dp(8), context.dp(48), context.dp(8))
        addView(caption, MATCH_PARENT, WRAP_CONTENT)
        addView(credit, MATCH_PARENT, WRAP_CONTENT)
    }

    // The two real buttons cover the entire frame, including its caption.
    // Physical left stays "previous" even in a right-to-left locale.
    private fun control(previous: Boolean) = Button(context).apply {
        text = if (previous) "‹" else "›"
        textSize = 28f
        gravity = Gravity.BOTTOM or (if (previous) Gravity.LEFT else Gravity.RIGHT)
        setPadding(context.dp(16), 0, context.dp(16), context.dp(5))
        contentDescription = if (previous) "Previous theme" else "Next theme"
        val selection = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, selection, true)
        setBackgroundResource(selection.resourceId)
        stateListAnimator = null
        setOnClickListener { onStep(previous) }
    }

    private val back = control(true)
    private val forward = control(false)

    init {
        clipToOutline = true
        val height = (resources.displayMetrics.heightPixels / 4).coerceIn(context.dp(120), context.dp(224))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(picture, MATCH_PARENT, height)
            addView(captionBlock, MATCH_PARENT, WRAP_CONTENT)
        })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            addView(back, LinearLayout.LayoutParams(0, MATCH_PARENT, 2f))
            addView(forward, LinearLayout.LayoutParams(0, MATCH_PARENT, 3f))
        }, MATCH_PARENT, MATCH_PARENT)
    }

    fun show(scene: GalleryTheme) {
        background = context.panel(scene.frame.opaque, scene.line.opaque)
        picture.scaleType = if (scene.showFullArtwork) ImageView.ScaleType.FIT_CENTER
            else ImageView.ScaleType.CENTER_CROP
        picture.setImageResource(scene.art)
        if (scene == GalleryTheme.DUSK || scene == GalleryTheme.NEON) {
            (picture.drawable as? BitmapDrawable)?.setFilterBitmap(false)
        }
        caption.text = scene.title
        caption.setTextColor(scene.ink.opaque)
        credit.text = "${scene.artist} · ${scene.source}"
        credit.setTextColor(scene.muted.opaque)
        back.setTextColor(scene.accent.opaque)
        forward.setTextColor(scene.accent.opaque)
    }
}
