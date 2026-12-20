package com.timesaver.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.CountDownTimer
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView

class PauseAccessibilityService : AccessibilityService() {
    private var overlay: LinearLayout? = null
    private var timer: CountDownTimer? = null

    // Keep one pause session alive while system permission screens are opened.
    private var activeTargetPackage: String? = null
    private var pauseStartedForEntry = false

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            e.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) return

        val pkg = e.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return

        // Our own accessibility overlay and Android's temporary system surfaces
        // must not be interpreted as leaving the selected application.
        if (isTemporaryWindow(pkg)) return

        val selected = getSharedPreferences("shield", MODE_PRIVATE)
            .getStringSet("apps", emptySet())
            ?.toSet()
            ?: emptySet()

        if (pkg in selected) {
            if (activeTargetPackage != pkg) {
                clearCurrentSession()
                activeTargetPackage = pkg
            }

            if (!pauseStartedForEntry) {
                pauseStartedForEntry = true
                if (!showPause()) pauseStartedForEntry = false
            }
        } else {
            // A real app switch or return to the launcher ends the session.
            clearCurrentSession()
        }
    }

    private fun isTemporaryWindow(pkg: String): Boolean {
        val systemPackages = setOf(
            packageName,
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.samsung.android.permissioncontroller",
            "com.samsung.android.settings"
        )
        if (pkg in systemPackages) return true

        // The keyboard is displayed on top of the selected app, not instead of it.
        val inputMethods = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        return runCatching {
            inputMethods?.enabledInputMethodList?.any { it.packageName == pkg } == true
        }.getOrDefault(false)
    }

    private fun showPause(): Boolean {
        if (overlay != null) return true

        val palette = SeasonTheme.current()
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val root = SeasonalEffectsLinearLayout(this, palette).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(38), dp(28), dp(38))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(palette.background, palette.gradientEnd)
            )
        }

        val brand = TextView(this).apply {
            text = "TIME SAVER"
            textSize = 12f
            letterSpacing = 0.18f
            setTextColor(palette.accent)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val title = TextView(this).apply {
            text = "Сделай паузу"
            textSize = 30f
            setTextColor(palette.primary)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(8))
        }
        val hint = TextView(this).apply {
            text = "Ты открыл выбранное приложение. Остановись на несколько секунд и реши, действительно ли оно тебе сейчас нужно."
            textSize = 15f
            setTextColor(palette.secondary)
            gravity = Gravity.CENTER
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, 0, 0, dp(28))
        }

        val seconds = getSharedPreferences("shield", MODE_PRIVATE)
            .getInt("pause_seconds", 5)
            .coerceIn(3, 10)
        val countdown = TextView(this).apply {
            text = seconds.toString()
            textSize = 54f
            setTextColor(palette.primary)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(palette.panel)
                setStroke(dp(2), palette.accent)
            }
        }
        root.addView(brand)
        root.addView(title)
        root.addView(hint)
        root.addView(countdown, LinearLayout.LayoutParams(dp(142), dp(142)).apply {
            gravity = Gravity.CENTER
        })

        val timerHint = TextView(this).apply {
            text = "Секунд до продолжения"
            textSize = 12f
            setTextColor(palette.secondary)
            gravity = Gravity.CENTER
            setPadding(0, dp(13), 0, dp(25))
        }
        root.addView(timerHint)

        val proceed = TextView(this).apply {
            text = "Продолжить"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.accentText)
            background = rounded(palette.accent, 16)
            isEnabled = false
            alpha = 0.42f
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setOnClickListener { removeOverlay() }
        }
        root.addView(proceed, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8)
        })

        val back = TextView(this).apply {
            text = "Вернуться назад"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.primary)
            background = rounded(palette.soft, 16, palette.border)
            setPadding(dp(16), dp(15), dp(16), dp(15))
            setOnClickListener {
                clearCurrentSession()
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
        root.addView(back, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(10)
        })

        val params = WindowManager.LayoutParams(
            -1,
            -1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        root.alpha = 0f
        root.scaleX = 0.97f
        root.scaleY = 0.97f
        val added = runCatching { wm.addView(root, params) }.isSuccess
        if (!added) return false

        overlay = root
        root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(320L).start()
        timer = object : CountDownTimer(seconds * 1000L, 1000L) {
            override fun onTick(ms: Long) {
                countdown.text = ((ms + 999L) / 1000L).toString()
                countdown.animate().cancel()
                countdown.scaleX = 0.92f
                countdown.scaleY = 0.92f
                countdown.animate().scaleX(1f).scaleY(1f).setDuration(260L).start()
            }

            override fun onFinish() {
                countdown.text = "✓"
                timerHint.text = "Пауза завершена"
                proceed.isEnabled = true
                proceed.alpha = 1f
            }
        }.start()

        return true
    }

    private fun removeOverlay() {
        timer?.cancel()
        timer = null

        val oldOverlay = overlay
        overlay = null
        if (oldOverlay != null) {
            oldOverlay.animate().cancel()
            oldOverlay.animate()
                .alpha(0f)
                .scaleX(0.985f)
                .scaleY(0.985f)
                .setDuration(170L)
                .withEndAction {
                    runCatching {
                        (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(oldOverlay)
                    }
                }
                .start()
        }
    }

    private fun clearCurrentSession() {
        removeOverlay()
        activeTargetPackage = null
        pauseStartedForEntry = false
    }

    private fun rounded(fill: Int, radius: Int, stroke: Int? = null): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onInterrupt() {
        clearCurrentSession()
    }

    override fun onDestroy() {
        clearCurrentSession()
        super.onDestroy()
    }
}
