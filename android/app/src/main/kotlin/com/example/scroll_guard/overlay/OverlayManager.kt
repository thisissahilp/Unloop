package com.example.scroll_guard.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

class OverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var greyscaleView: View? = null
    private var promptView: View? = null
    private var cooldownView: View? = null
    private var promptAnimator: ValueAnimator? = null

    companion object {
        private val COLOR_VEIL_BACKDROP = Color.argb(195, 246, 239, 237)
        private val COLOR_CARD_BG = Color.parseColor("#FFFFFF")
        private val COLOR_CARD_BORDER = Color.parseColor("#EFE5E1")
        private val COLOR_BLUSH_SURFACE = Color.parseColor("#FBF6F5")
        private val COLOR_BTN_BORDER = Color.parseColor("#E4DDD0")
        private val COLOR_INK = Color.parseColor("#221A1A")
        private val COLOR_MUTED = Color.parseColor("#8F8282")
        private val COLOR_CORAL = Color.parseColor("#FF5353")
        private val COLOR_CORAL_SOFT = Color.parseColor("#FDECEB")
        private val COLOR_MOSS = Color.parseColor("#14B8A6")
        private val COLOR_MOSS_SOFT = Color.parseColor("#E8F7F4")
        private val COLOR_AMBER = Color.parseColor("#F5A524")
    }

    private fun canDraw(): Boolean = Settings.canDrawOverlays(context)

    fun showGreyscaleOverlay() {
        mainHandler.post {
            if (!canDraw() || greyscaleView != null) return@post
            val overlay = View(context).apply {
                // Warm muted desaturated tint that softens visual reward without blocking touches.
                setBackgroundColor(Color.argb(95, 34, 26, 26))
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            try {
                windowManager.addView(overlay, params)
                greyscaleView = overlay
            } catch (_: Exception) {
                greyscaleView = null
            }
        }
    }

    fun hideGreyscaleOverlay() {
        mainHandler.post {
            val view = greyscaleView ?: return@post
            try {
                windowManager.removeViewImmediate(view)
            } catch (_: Exception) {
            } finally {
                greyscaleView = null
            }
        }
    }

    fun showIntentionalityPrompt(
        appLabel: String,
        onDmOrSearch: () -> Unit,
        onStudyOrLecture: () -> Unit,
        onJustBored: () -> Unit
    ) {
        mainHandler.post {
            if (!canDraw() || promptView != null || cooldownView != null) return@post

            val backdrop = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(COLOR_VEIL_BACKDROP)
                setPadding(dp(22), dp(32), dp(22), dp(32))
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(24), dp(24), dp(24), dp(24))
                elevation = dp(14).toFloat()
                background = roundedBox(COLOR_CARD_BG, COLOR_CARD_BORDER, dp(26))
            }

            // Header badge row: coral dot + UNLOOP PAUSE · <appIconBadge> <App>
            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(COLOR_CORAL)
                }
            }

            val badgeText = TextView(context).apply {
                text = "UNLOOP PAUSE  ·  "
                setTextColor(COLOR_INK)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.04f
            }

            val appBadge = makeMiniAppBadge(appLabel)

            val appNameText = TextView(context).apply {
                text = appLabel
                setTextColor(COLOR_INK)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
            }

            headerRow.addView(
                dot,
                LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(8) }
            )
            headerRow.addView(badgeText)
            headerRow.addView(
                appBadge,
                LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(6) }
            )
            headerRow.addView(appNameText)

            val title = TextView(context).apply {
                text = "Why are you here?"
                setTextColor(COLOR_INK)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(12), 0, dp(6))
            }

            val subtitle = TextView(context).apply {
                text = "Take a 3-second breath before opening the feed."
                setTextColor(COLOR_MUTED)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(0, 0, 0, dp(16))
            }

            val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 1000
                this.progress = 0
                progressDrawable = createCoralProgressDrawable()
            }

            val dmBtn = makeEditorialButton(
                label = "Reply to DM / Search",
                fillColor = COLOR_BLUSH_SURFACE,
                strokeColor = COLOR_BTN_BORDER,
                textColor = COLOR_INK
            ) {
                hideIntentionalityPrompt()
                onDmOrSearch()
            }

            val studyBtn = makeEditorialButton(
                label = "Watch Lecture / Study",
                fillColor = COLOR_BLUSH_SURFACE,
                strokeColor = COLOR_BTN_BORDER,
                textColor = COLOR_INK
            ) {
                hideIntentionalityPrompt()
                onStudyOrLecture()
            }

            val boredBtn = makeEditorialButton(
                label = "Just Bored (Leave App)",
                fillColor = COLOR_CORAL,
                strokeColor = Color.TRANSPARENT,
                textColor = Color.WHITE
            ) {
                hideIntentionalityPrompt()
                onJustBored()
            }

            card.addView(headerRow)
            card.addView(title)
            card.addView(subtitle)
            card.addView(
                progress,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(6)
                ).apply { bottomMargin = dp(20) }
            )
            card.addView(dmBtn, buttonParams())
            card.addView(studyBtn, buttonParams())
            card.addView(boredBtn, buttonParams(bottomMargin = 0))

            backdrop.addView(
                card,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )

            try {
                windowManager.addView(backdrop, params)
                promptView = backdrop

                dmBtn.isEnabled = false
                studyBtn.isEnabled = false
                dmBtn.alpha = 0.55f
                studyBtn.alpha = 0.55f

                promptAnimator = ValueAnimator.ofInt(0, 1000).apply {
                    duration = 3000L
                    interpolator = LinearInterpolator()
                    addUpdateListener { anim ->
                        progress.progress = anim.animatedValue as Int
                    }
                    start()
                }

                mainHandler.postDelayed({
                    if (promptView === backdrop) {
                        dmBtn.isEnabled = true
                        studyBtn.isEnabled = true
                        dmBtn.alpha = 1.0f
                        studyBtn.alpha = 1.0f
                        subtitle.text = "Choose your intent to continue, or step away."
                    }
                }, 3000L)
            } catch (_: Exception) {
                promptView = null
            }
        }
    }

    fun hideIntentionalityPrompt() {
        mainHandler.post {
            promptAnimator?.cancel()
            promptAnimator = null
            val view = promptView ?: return@post
            try {
                windowManager.removeViewImmediate(view)
            } catch (_: Exception) {
            } finally {
                promptView = null
            }
        }
    }

    fun showCooldownOverlay(
        isDailyLocked: Boolean,
        cooldownRemainingSeconds: Int,
        reelsBlockedToday: Int,
        timeSavedSeconds: Int,
        replacementAppName: String,
        onLaunchReplacement: () -> Unit,
        onGoHome: () -> Unit
    ) {
        mainHandler.post {
            if (!canDraw() || cooldownView != null) return@post
            hideIntentionalityPrompt()

            val backdrop = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.argb(232, 251, 246, 245))
                setPadding(dp(22), dp(32), dp(22), dp(32))
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(24), dp(24), dp(24), dp(24))
                elevation = dp(14).toFloat()
                background = roundedBox(COLOR_CARD_BG, COLOR_CARD_BORDER, dp(26))
            }

            val badge = TextView(context).apply {
                text = if (isDailyLocked) "DAILY BUDGET COMPLETE" else "SESSION COOLDOWN ACTIVE"
                setTextColor(if (isDailyLocked) COLOR_CORAL else COLOR_AMBER)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.05f
            }

            val title = TextView(context).apply {
                text = if (isDailyLocked) {
                    "Short-video feeds are resting until midnight."
                } else {
                    val mins = (cooldownRemainingSeconds / 60).coerceAtLeast(1)
                    "Time to unloop ($mins min break)"
                }
                setTextColor(COLOR_INK)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(10), 0, dp(8))
            }

            val savedText = formatDuration(timeSavedSeconds)
            val stats = TextView(context).apply {
                text = "Reels blocked today: $reelsBlockedToday\nTime reclaimed today: $savedText"
                setTextColor(COLOR_INK)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                fontFeatureSettings = "tnum"
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = roundedBox(COLOR_BLUSH_SURFACE, COLOR_CARD_BORDER, dp(16))
            }

            val primaryLabel = if (replacementAppName.isNotBlank()) {
                "Open $replacementAppName"
            } else {
                "Open Unloop & Pick Productive App"
            }

            val replaceBtn = makeEditorialButton(
                label = primaryLabel,
                fillColor = COLOR_MOSS,
                strokeColor = Color.TRANSPARENT,
                textColor = Color.WHITE
            ) {
                hideCooldownOverlay()
                onLaunchReplacement()
            }

            val homeBtn = makeEditorialButton(
                label = "Go Home",
                fillColor = COLOR_BLUSH_SURFACE,
                strokeColor = COLOR_BTN_BORDER,
                textColor = COLOR_INK
            ) {
                hideCooldownOverlay()
                onGoHome()
            }

            card.addView(badge)
            card.addView(title)
            card.addView(
                stats,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(10)
                    bottomMargin = dp(20)
                }
            )
            card.addView(replaceBtn, buttonParams())
            card.addView(homeBtn, buttonParams(bottomMargin = 0))

            backdrop.addView(
                card,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )

            try {
                windowManager.addView(backdrop, params)
                cooldownView = backdrop
            } catch (_: Exception) {
                cooldownView = null
            }
        }
    }

    fun hideCooldownOverlay() {
        mainHandler.post {
            val view = cooldownView ?: return@post
            try {
                windowManager.removeViewImmediate(view)
            } catch (_: Exception) {
            } finally {
                cooldownView = null
            }
        }
    }

    fun hideAllOverlays() {
        hideGreyscaleOverlay()
        hideIntentionalityPrompt()
        hideCooldownOverlay()
    }

    private fun makeMiniAppBadge(appLabel: String): TextView {
        val isYoutube = appLabel.contains("YouTube", ignoreCase = true)
        val isSnapchat = appLabel.contains("Snapchat", ignoreCase = true)
        return TextView(context).apply {
            gravity = Gravity.CENTER
            text = when {
                isYoutube -> "▶"
                isSnapchat -> "S"
                else -> "IG"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isYoutube) 9f else 8f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (isSnapchat) Color.BLACK else Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(5).toFloat()
                when {
                    isYoutube -> setColor(Color.parseColor("#FF0000"))
                    isSnapchat -> setColor(Color.parseColor("#FFFC00"))
                    else -> {
                        orientation = GradientDrawable.Orientation.BL_TR
                        colors = intArrayOf(
                            Color.parseColor("#FEDA75"),
                            Color.parseColor("#D62976"),
                            Color.parseColor("#4F5BD5")
                        )
                    }
                }
            }
        }
    }

    private fun createCoralProgressDrawable(): LayerDrawable {
        val track = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(COLOR_CORAL_SOFT)
        }
        val fill = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(COLOR_CORAL)
        }
        val clip = ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL)
        return LayerDrawable(arrayOf(track, clip)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
    }

    private fun makeEditorialButton(
        label: String,
        fillColor: Int,
        strokeColor: Int,
        textColor: Int,
        onClick: () -> Unit
    ): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            stateListAnimator = null
            background = roundedBox(fillColor, strokeColor, dp(16))
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setOnClickListener { onClick() }
        }
    }

    private fun buttonParams(bottomMargin: Int = dp(10)): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            this.bottomMargin = bottomMargin
        }
    }

    private fun roundedBox(fillColor: Int, strokeColor: Int, radiusPx: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(fillColor)
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(1), strokeColor)
            }
        }
    }

    private fun formatDuration(totalSeconds: Int): String {
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
