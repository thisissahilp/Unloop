package com.example.scroll_guard.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.ceil

/**
 * Non-touch-blocking Warm Editorial floating pill that displays the live reel/short
 * counter near the top-center of the screen while browsing monitored short-form feeds.
 */
class FloatingReelPillOverlay(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var showing: Boolean = false

    private var pillContainer: LinearLayout? = null
    private var dotView: View? = null
    private var primaryCountText: TextView? = null
    private var secondaryText: TextView? = null

    private var lastRenderedSession: Int = -1
    private var lastRenderedDaily: Int = -1

    companion object {
        private const val TAG = "UnloopPill"
        private val COLOR_SURFACE = Color.parseColor("#FBF6F5")
        private val COLOR_BORDER_WARM = Color.parseColor("#EFE5E1")
        private val COLOR_INK = Color.parseColor("#221A1A")
        private val COLOR_MUTED = Color.parseColor("#8F8282")
        private val COLOR_MOSS = Color.parseColor("#14B8A6")
        private val COLOR_AMBER = Color.parseColor("#F5A524")
        private val COLOR_CORAL = Color.parseColor("#E85A4F")
    }

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun isShowing(): Boolean = showing

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == mainHandler.looper) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun showOrUpdate(
        sessionCount: Int,
        sessionCap: Int,
        dailyCount: Int,
        dailyCap: Int
    ) {
        runOnMain {
            if (!canDrawOverlays()) {
                Log.w(TAG, "Cannot show pill: SYSTEM_ALERT_WINDOW permission missing")
                hideInternal()
                return@runOnMain
            }

            if (pillContainer == null) {
                createAndAttachPill()
            }

            val container = pillContainer ?: return@runOnMain
            val dot = dotView ?: return@runOnMain
            val primary = primaryCountText ?: return@runOnMain
            val secondary = secondaryText ?: return@runOnMain

            val sessionThreshold80 = ceil(sessionCap * 0.8).toInt()
            val dailyThreshold80 = ceil(dailyCap * 0.8).toInt()
            val isNearOrAtCap = sessionCount >= sessionThreshold80 ||
                dailyCount >= dailyThreshold80 ||
                sessionCount >= sessionCap ||
                dailyCount >= dailyCap
            val isMilestone = dailyCount >= 10

            val accentColor = when {
                isNearOrAtCap -> COLOR_CORAL
                isMilestone -> COLOR_AMBER
                else -> COLOR_MOSS
            }

            (dot.background as? GradientDrawable)?.setColor(accentColor)
            (container.background as? GradientDrawable)?.setStroke(
                dp(1),
                if (isNearOrAtCap) blendWithWarmBorder(COLOR_CORAL) else COLOR_BORDER_WARM
            )

            val paddedSession = sessionCount.toString().padStart(2, '0')
            primary.text = "$paddedSession / $sessionCap"

            when {
                dailyCount >= 20 -> {
                    secondary.text = " · 20+ (${dailyCount}d)"
                    secondary.setTextColor(if (isNearOrAtCap) COLOR_CORAL else COLOR_AMBER)
                }
                dailyCount >= 10 -> {
                    secondary.text = " · 10+ (${dailyCount}d)"
                    secondary.setTextColor(if (isNearOrAtCap) COLOR_CORAL else COLOR_AMBER)
                }
                else -> {
                    secondary.text = " · $dailyCount today"
                    secondary.setTextColor(COLOR_MUTED)
                }
            }

            val countChanged =
                (lastRenderedSession != -1 && sessionCount != lastRenderedSession) ||
                    (lastRenderedDaily != -1 && dailyCount != lastRenderedDaily)
            val firstShow = lastRenderedSession == -1
            lastRenderedSession = sessionCount
            lastRenderedDaily = dailyCount

            if (firstShow || countChanged) {
                Log.d(
                    TAG,
                    "showOrUpdate session=$sessionCount/$sessionCap daily=$dailyCount/$dailyCap nearCap=$isNearOrAtCap"
                )
            }

            if (countChanged) {
                container.animate()
                    .scaleX(1.06f)
                    .scaleY(1.06f)
                    .setDuration(130L)
                    .withEndAction {
                        container.animate()
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .setDuration(150L)
                            .start()
                    }
                    .start()
            }
        }
    }

    fun hide() {
        runOnMain {
            hideInternal()
        }
    }

    private fun hideInternal() {
        val view = pillContainer ?: run {
            showing = false
            return
        }
        Log.d(TAG, "Hiding floating pill")
        try {
            view.animate().cancel()
            windowManager.removeViewImmediate(view)
        } catch (e: Exception) {
            Log.w(TAG, "Error removing floating pill: ${e.message}")
        } finally {
            pillContainer = null
            dotView = null
            primaryCountText = null
            secondaryText = null
            lastRenderedSession = -1
            lastRenderedDaily = -1
            showing = false
        }
    }

    private fun createAndAttachPill() {
        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(COLOR_MOSS)
            }
        }

        val primary = TextView(context).apply {
            setTextColor(COLOR_INK)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            fontFeatureSettings = "tnum"
        }

        val secondary = TextView(context).apply {
            setTextColor(COLOR_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT
            fontFeatureSettings = "tnum"
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
            elevation = dp(6).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(COLOR_SURFACE)
                setStroke(dp(1), COLOR_BORDER_WARM)
            }
            addView(
                dot,
                LinearLayout.LayoutParams(dp(9), dp(9)).apply {
                    marginEnd = dp(8)
                }
            )
            addView(primary)
            addView(secondary)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = getStatusBarHeightPx() + dp(8)
        }

        try {
            windowManager.addView(container, params)
            pillContainer = container
            dotView = dot
            primaryCountText = primary
            secondaryText = secondary
            showing = true
            Log.d(TAG, "Attached floating pill at y=${params.y}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach floating pill: ${e.message}", e)
            pillContainer = null
            dotView = null
            primaryCountText = null
            secondaryText = null
            showing = false
        }
    }

    private fun getStatusBarHeightPx(): Int {
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) {
            context.resources.getDimensionPixelSize(resId)
        } else {
            dp(28)
        }
    }

    private fun blendWithWarmBorder(accent: Int): Int {
        return Color.argb(
            115,
            Color.red(accent),
            Color.green(accent),
            Color.blue(accent)
        )
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
