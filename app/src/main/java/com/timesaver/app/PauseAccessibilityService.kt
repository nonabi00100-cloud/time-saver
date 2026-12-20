package com.timesaver.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.CountDownTimer
import android.os.VibrationEffect
import android.os.Vibrator
import java.util.Calendar
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView

class PauseAccessibilityService : AccessibilityService() {
    private var overlay: LinearLayout? = null
    private var desktopEffectsOverlay: SeasonalParticlesView? = null
    private var timer: CountDownTimer? = null

    // Keep one pause session alive while system permission screens are opened.
    private var activeTargetPackage: String? = null
    private var pauseStartedForEntry = false
    private var pendingLaunchPackage: String? = null
    // Keep an app authorized for the whole foreground session, not one event only.
    private var unpausedPackage: String? = null
    // Prevent a cancelled launch from immediately reopening the pause screen.
    private var ignoredPackageUntilExit: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            e.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) return

        val pkg = e.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return

        val prefs = getSharedPreferences("shield", MODE_PRIVATE)

        // Draw seasonal particles over the launcher itself. This is a transparent,
        // non-touchable accessibility layer, so wallpaper and icon taps still work.
        if (isHomeLauncher(pkg)) {
            // Returning to Home ends the authorization/cancellation window.
            unpausedPackage = null
            ignoredPackageUntilExit = null

            // While confirmation is pending, keep the timer visible over Home.
            if (pendingLaunchPackage != null) {
                removeDesktopEffects()
                return
            }
            clearCurrentSession()
            if (prefs.getBoolean("desktop_effects_enabled", true)) showDesktopEffects()
            else removeDesktopEffects()
            return
        }

        removeDesktopEffects()

        // Ignore system dialogs, keyboards and our own overlay without ending
        // the foreground app session.
        if (isTemporaryWindow(pkg)) return

        // Stay unpaused for every event from the authorized app until the user
        // really switches away. Android sends several window events per launch.
        if (pkg == unpausedPackage || pkg == ignoredPackageUntilExit) return
        if (unpausedPackage != null) unpausedPackage = null
        if (ignoredPackageUntilExit != null) ignoredPackageUntilExit = null

        val selected = prefs.getStringSet("apps", emptySet())
            ?.toSet()
            ?: emptySet()

        if (pkg in selected) {
            if (!isWithinSchedule(prefs)) {
                if (activeTargetPackage != null) clearCurrentSession()
                return
            }

            if (activeTargetPackage != pkg) {
                clearCurrentSession()
                activeTargetPackage = pkg
                pendingLaunchPackage = pkg
            }

            if (!pauseStartedForEntry) {
                pauseStartedForEntry = true

                // Cover the target app immediately, then move to the launcher.
                // The user never sees or interacts with the target while waiting.
                if (!showPause()) {
                    pendingLaunchPackage = null
                    pauseStartedForEntry = false
                    activeTargetPackage = null
                } else {
                    recordPause(prefs)
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
            }
        } else {
            // A real app switch ends a pending launch unless this is the launcher.
            clearCurrentSession()
        }
    }

    private fun isHomeLauncher(pkg: String): Boolean {
        return runCatching {
            val homeIntent = android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_HOME)
            val homePackage = packageManager.resolveActivity(
                homeIntent,
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY
            )?.activityInfo?.packageName
            homePackage == pkg
        }.getOrDefault(false)
    }

    private fun showDesktopEffects() {
        if (desktopEffectsOverlay != null) return
        val view = SeasonalParticlesView(this, SeasonTheme.current())
        val params = WindowManager.LayoutParams(
            -1,
            -1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = 1f
        }
        view.alpha = 0f
        val added = runCatching {
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(view, params)
        }.isSuccess
        if (!added) return
        desktopEffectsOverlay = view
        view.animate().alpha(1f).setDuration(450L).start()
    }

    private fun removeDesktopEffects() {
        val old = desktopEffectsOverlay ?: return
        desktopEffectsOverlay = null
        old.animate().cancel()
        old.animate().alpha(0f).setDuration(180L).withEndAction {
            runCatching {
                (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(old)
            }
        }.start()
    }

    private fun isWithinSchedule(prefs: android.content.SharedPreferences): Boolean {
        if (!prefs.getBoolean("schedule_enabled", false)) return true
        val now = Calendar.getInstance()
        val currentMinute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val start = prefs.getInt("schedule_start_minute", 8 * 60).coerceIn(0, 1439)
        val end = prefs.getInt("schedule_end_minute", 22 * 60).coerceIn(0, 1439)
        if (start == end) return true
        return if (start < end) {
            currentMinute in start until end
        } else {
            currentMinute >= start || currentMinute < end
        }
    }

    private fun recordPause(prefs: android.content.SharedPreferences) {
        val today = Calendar.getInstance().get(Calendar.YEAR) * 1000 +
            Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val oldDay = prefs.getInt("pause_count_day", -1)
        val oldCount = if (oldDay == today) prefs.getInt("pause_count", 0) else 0
        prefs.edit()
            .putInt("pause_count_day", today)
            .putInt("pause_count", oldCount + 1)
            .apply()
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
            val tips = listOf(
                "Тебе действительно нужно открыть это приложение прямо сейчас?",
                "Сделай вдох. Выбери, на что хочешь потратить внимание.",
                "Проверь цель, с которой ты открыл телефон.",
                "Несколько секунд паузы помогут принять осознанное решение.",
                "Ты управляешь своим временем. Реши, что важно сейчас."
            )
            val prefs = getSharedPreferences("shield", MODE_PRIVATE)
            val today = Calendar.getInstance().get(Calendar.YEAR) * 1000 + Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
            val count = if (prefs.getInt("pause_count_day", -1) == today) prefs.getInt("pause_count", 0) else 0
            val goal = prefs.getInt("daily_goal", 10).coerceIn(1, 30)
            text = tips[count % tips.size] + "\n\nСегодня: $count из $goal пауз"
            textSize = 15f
            setTextColor(palette.secondary)
            gravity = Gravity.CENTER
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, 0, 0, dp(28))
        }

        val seconds = getSharedPreferences("shield", MODE_PRIVATE)
            .getInt("pause_seconds", 5)
            .coerceIn(1, 60)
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
            setOnClickListener { launchPendingTarget() }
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
                val cancelledPackage = pendingLaunchPackage
                clearCurrentSession()
                // If Android reports another event from the app before Home
                // finishes opening, do not start the same pause again.
                ignoredPackageUntilExit = cancelledPackage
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
                if (getSharedPreferences("shield", MODE_PRIVATE).getBoolean("vibration_enabled", true)) {
                    runCatching {
                        val vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
                        if (vibrator.hasVibrator()) {
                            vibrator.vibrate(VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE))
                        }
                    }
                }
            }
        }.start()

        return true
    }

    private fun launchPendingTarget() {
        val targetPackage = pendingLaunchPackage ?: run {
            removeOverlay()
            return
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(targetPackage)
        if (launchIntent == null) {
            android.widget.Toast.makeText(
                this,
                "Не удалось открыть приложение",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }

        // Authorize this package before starting it. Keep the authorization
        // until Home or another real app becomes foreground.
        unpausedPackage = targetPackage
        launchIntent.addFlags(
            android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                android.content.Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        )
        runCatching {
            startActivity(launchIntent)
            pendingLaunchPackage = null
            activeTargetPackage = null
            pauseStartedForEntry = false
            removeOverlay()
        }.onFailure {
            unpausedPackage = null
            android.widget.Toast.makeText(
                this,
                "Не удалось открыть приложение. Попробуй нажать ещё раз.",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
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
        pendingLaunchPackage = null
        unpausedPackage = null
        ignoredPackageUntilExit = null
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
        removeDesktopEffects()
    }

    override fun onDestroy() {
        clearCurrentSession()
        removeDesktopEffects()
        super.onDestroy()
    }
}
