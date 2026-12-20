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
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class PauseAccessibilityService : AccessibilityService() {
    private var overlay: LinearLayout? = null
    private var timer: CountDownTimer? = null
    private var lastPackage = ""
    private var lastShown = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui") return
        val selected = getSharedPreferences("shield", MODE_PRIVATE).getStringSet("apps", emptySet()) ?: emptySet()
        if (pkg !in selected) return
        val now = System.currentTimeMillis()
        if (pkg == lastPackage && now - lastShown < 1800) return
        lastPackage = pkg
        lastShown = now
        showPause()
    }

    private fun showPause() {
        if (overlay != null) return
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
            setOnClickListener { removeOverlay(); performGlobalAction(GLOBAL_ACTION_HOME) }
        }
        val proceed = Button(this).apply {
            text = "Продолжить"
            isEnabled = false
            alpha = .5f
            setOnClickListener { removeOverlay() }
        }
        root.addView(title); root.addView(hint); root.addView(countdown)
        root.addView(proceed, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 })
        root.addView(back, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12 })
        val params = WindowManager.LayoutParams(-1, -1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START }
        runCatching { wm.addView(root, params) }.onFailure { return }
        overlay = root
        timer = object : CountDownTimer(5000, 1000) {
            override fun onTick(ms: Long) { countdown.text = ((ms + 999) / 1000).toString() }
            override fun onFinish() { countdown.text = "✓"; proceed.isEnabled = true; proceed.alpha = 1f }
        }.start()
    }

    private fun removeOverlay() {
        timer?.cancel()
        timer = null
        overlay?.let { runCatching { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } }
        overlay = null
    }
    override fun onInterrupt() { removeOverlay() }
    override fun onDestroy() { removeOverlay(); super.onDestroy() }
}