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
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class PauseAccessibilityService : AccessibilityService() {
    private var overlay: LinearLayout? = null
    private var timer: CountDownTimer? = null

    // One pause per visit to a selected app. Activity changes inside the same
    // app must not start another countdown.
    private var activeTargetPackage: String? = null
    private var pauseStartedForEntry = false

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val accessibilityEvent = event ?: return
        if (accessibilityEvent.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val pkg = accessibilityEvent.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
        if (isTransientSystemWindow(pkg)) return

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
                // Set the guard before adding the overlay so repeated events
                // cannot create multiple timers.
                pauseStartedForEntry = true
                if (!showPause()) {
                    pauseStartedForEntry = false
                }
            }
        } else {
            // The user left the selected app. Remove the pause screen and
            // cancel its countdown immediately.
            clearCurrentSession()
        }
    }

    private fun isTransientSystemWindow(pkg: String): Boolean {
        if (pkg == "com.android.systemui" || pkg == "android") return true

        // Opening the keyboard is not the same as leaving the selected app.
        val inputMethods = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        return runCatching {
            inputMethods?.enabledInputMethodList?.any { it.packageName == pkg } == true
        }.getOrDefault(false)
    }

    private fun showPause(): Boolean {
        if (overlay != null) return true

        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(30, 48, 30, 48)
            background = GradientDrawable().apply { setColor(Color.rgb(13, 25, 29)) }
        }

        val title = TextView(this).apply {
            text = "Сделай паузу"
            textSize = 30f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val hint = TextView(this).apply {
            text = "Ты действительно хочешь открыть это приложение?"
            textSize = 17f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 28)
        }
        val countdown = TextView(this).apply {
            textSize = 56f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        val back = Button(this).apply {
            text = "Вернуться назад"
            setOnClickListener {
                clearCurrentSession()
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
        val proceed = Button(this).apply {
            text = "Продолжить"
            isEnabled = false
            alpha = .5f
            setOnClickListener { removeOverlay() }
        }

        root.addView(title)
        root.addView(hint)
        root.addView(countdown)
        root.addView(proceed, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 })
        root.addView(back, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12 })

        val params = WindowManager.LayoutParams(
            -1,
            -1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val added = runCatching { wm.addView(root, params) }.isSuccess
        if (!added) return false

        overlay = root
        timer = object : CountDownTimer(5000, 1000) {
            override fun onTick(ms: Long) {
                countdown.text = ((ms + 999) / 1000).toString()
            }

            override fun onFinish() {
                countdown.text = "✓"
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
            runCatching {
                (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(oldOverlay)
            }
        }
    }

    private fun clearCurrentSession() {
        removeOverlay()
        activeTargetPackage = null
        pauseStartedForEntry = false
    }

    override fun onInterrupt() {
        clearCurrentSession()
    }

    override fun onDestroy() {
        clearCurrentSession()
        super.onDestroy()
    }
}
