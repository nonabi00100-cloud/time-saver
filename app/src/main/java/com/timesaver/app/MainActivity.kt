package com.timesaver.app

import android.app.Activity
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.content.pm.PackageManager
import android.net.Uri
import android.view.animation.DecelerateInterpolator
import java.util.Calendar

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("shield", Context.MODE_PRIVATE) }
    private val selectedApps = mutableSetOf<String>()
    private val appEntries = mutableListOf<AppEntry>()

    private lateinit var serviceState: TextView
    private lateinit var serviceDot: View
    private lateinit var serviceButton: TextView
    private lateinit var selectedCount: TextView
    private lateinit var appList: LinearLayout
    private lateinit var searchField: EditText
    private lateinit var dailyStats: TextView
    private lateinit var dailyGoalStatus: TextView
    private lateinit var dailyProgress: ProgressBar
    private lateinit var scheduleSummary: TextView

    private lateinit var seasonPalette: SeasonTheme.Palette
    private var showingPermissionGate = false

    private data class AppEntry(
        val packageName: String,
        val label: String,
        val icon: android.graphics.drawable.Drawable
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        seasonPalette = SeasonTheme.current()
        window.statusBarColor = seasonPalette.background
        window.navigationBarColor = seasonPalette.background
        window.decorView.systemUiVisibility = 0

        selectedApps.addAll(prefs.getStringSet("apps", emptySet())?.toSet() ?: emptySet())
        showingPermissionGate = !isPauseServiceEnabled()
        if (showingPermissionGate) {
            buildPermissionScreen()
        } else {
            loadApps()
            buildScreen()
        }
    }

    override fun onResume() {
        super.onResume()
        val nextTheme = SeasonTheme.current()
        val seasonChanged = !::seasonPalette.isInitialized || seasonPalette.season != nextTheme.season
        seasonPalette = nextTheme
        window.statusBarColor = seasonPalette.background
        window.navigationBarColor = seasonPalette.background

        val needsPermission = !isPauseServiceEnabled()
        if (needsPermission != showingPermissionGate || seasonChanged) {
            showingPermissionGate = needsPermission
            if (showingPermissionGate) {
                buildPermissionScreen()
            } else {
                loadApps()
                buildScreen()
            }
        } else if (!showingPermissionGate && ::serviceState.isInitialized) {
            refreshServiceStatus()
            refreshDailyStats()
            refreshScheduleSummary()
        }
    }

    private fun loadApps() {
        val pm = packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val blockedPackages = setOf(
            packageName,
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.samsung.android.permissioncontroller"
        )
        val found = pm.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { resolve ->
                val info = resolve.activityInfo ?: return@mapNotNull null
                val pkg = info.packageName
                if (pkg in blockedPackages) return@mapNotNull null
                runCatching {
                    AppEntry(pkg, resolve.loadLabel(pm).toString(), pm.getApplicationIcon(pkg))
                }.getOrNull()
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }

        appEntries.clear()
        appEntries.addAll(found)
    }

    private fun buildPermissionScreen() {
        val scroll = SeasonalEffectsScrollView(this, seasonPalette).apply {
            isFillViewport = true
            clipToPadding = false
            clipChildren = false
            setPadding(dp(20), dp(24), dp(20), dp(30))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(content, ViewGroup.LayoutParams(-1, -2))

        content.addView(buildBrandHeader())
        content.addView(space(34))
        content.addView(makeText("Сначала включим доступ", 29f, seasonPalette.primary, true))
        content.addView(space(10))
        content.addView(makeText(
            "Time Saver должен получить разрешение специальных возможностей. После этого откроются выбор приложений и настройки паузы.",
            15f,
            seasonPalette.secondary
        ))
        content.addView(space(28))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(20))
            background = rounded(seasonPalette.panel, 22, seasonPalette.border)
        }
        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dot = View(this).apply {
            background = rounded(Color.rgb(245, 184, 91), 30)
        }
        statusRow.addView(dot, LinearLayout.LayoutParams(dp(11), dp(11)))
        statusRow.addView(makeText("Доступ пока не включён", 17f, seasonPalette.primary, true).apply {
            setPadding(dp(12), 0, 0, 0)
        })
        card.addView(statusRow)
        card.addView(makeText(
            "Служба отслеживает переходы между приложениями, чтобы вовремя показать экран паузы. Она не запрашивает содержимое окон.",
            13f,
            seasonPalette.secondary
        ).apply {
            setPadding(0, dp(12), 0, dp(20))
        })

        val openAccess = makeActionButton("Открыть специальные возможности", seasonPalette.accent, seasonPalette.accentText)
        openAccess.setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .onFailure {
                    Toast.makeText(this, "Не удалось открыть настройки. Найди Time Saver в специальных возможностях Android.", Toast.LENGTH_LONG).show()
                }
        }
        card.addView(openAccess)
        content.addView(card)
        content.addView(space(18))

        val helpCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(16))
            background = rounded(seasonPalette.soft, 18, seasonPalette.border)
        }
        helpCard.addView(makeText("Если Android запрещает доступ", 15f, seasonPalette.primary, true))
        helpCard.addView(makeText(
            "Открой информацию о Time Saver → нажми меню ⋮ → «Разрешить ограниченные настройки». Затем вернись в специальные возможности и включи службу.",
            13f,
            seasonPalette.secondary
        ).apply { setPadding(0, dp(8), 0, dp(14)) })
        val appInfo = makeActionButton("Открыть информацию о приложении", seasonPalette.panel, seasonPalette.primary)
        appInfo.background = rounded(seasonPalette.panel, 14, seasonPalette.border)
        appInfo.setOnClickListener {
            runCatching {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        }
        helpCard.addView(appInfo)
        content.addView(helpCard)
        content.addView(space(20))
        content.addView(makeText(
            "После включения службы этот экран исчезнет. Все настройки Time Saver станут доступны.",
            12f,
            seasonPalette.secondary
        ))

        setContentView(scroll)
        animateEntrance(content)
    }

    private fun makeActionButton(label: String, fill: Int, textColor: Int): TextView {
        return TextView(this).apply {
            text = label
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(textColor)
            background = rounded(fill, 15)
            setPadding(dp(16), dp(17), dp(16), dp(17))
            isClickable = true
            isFocusable = true
            animate().setInterpolator(DecelerateInterpolator())
        }
    }

    private fun animateEntrance(container: ViewGroup) {
        container.post {
            for (index in 0 until container.childCount) {
                val child = container.getChildAt(index)
                child.alpha = 0f
                child.translationY = dp(13).toFloat()
                child.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay((index * 45L).coerceAtMost(360L))
                    .setDuration(360L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }
    }

    private fun buildScreen() {
        val scroll = SeasonalEffectsScrollView(this, seasonPalette).apply {
            isFillViewport = true
            clipToPadding = false
            clipChildren = false
            setPadding(dp(18), dp(18), dp(18), dp(30))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(content, ViewGroup.LayoutParams(-1, -2))

        content.addView(buildBrandHeader())
        content.addView(space(24))
        content.addView(makeText("Сделай паузу перед тем, как открыть приложение.", 27f, seasonPalette.primary, true))
        content.addView(space(8))
        content.addView(makeText("Выбери приложения. Time Saver напомнит остановиться на несколько секунд перед входом.", 14f, seasonPalette.secondary))
        content.addView(space(22))
        content.addView(buildServiceCard())
        content.addView(space(26))
        content.addView(buildSectionHeader("Защита приложений"))
        content.addView(space(10))
        content.addView(buildSearchField())
        content.addView(space(14))
        content.addView(buildDurationCard())
        content.addView(space(14))
        content.addView(buildFeaturesCard())
        content.addView(space(16))

        appList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(appList)
        renderAppList("")

        content.addView(space(18))
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = rounded(seasonPalette.panel, 16, seasonPalette.border)
        }
        val infoIcon = makeText("i", 16f, seasonPalette.accent, true).apply {
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(27, 55, 55), 30)
        }
        footer.addView(infoIcon, LinearLayout.LayoutParams(dp(28), dp(28)))
        footer.addView(makeText("Пауза появляется при входе в выбранное приложение. Если выйти из него, экран паузы закроется.", 12f, seasonPalette.secondary).apply {
            setPadding(dp(10), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(footer)

        setContentView(scroll)
        animateEntrance(content)
    }

    private fun buildBrandHeader(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = TextView(this).apply {
            text = "TS"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(9, 25, 24))
            background = rounded(seasonPalette.accent, 13)
        }
        row.addView(mark, LinearLayout.LayoutParams(dp(46), dp(46)))
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        labels.addView(makeText("TIME SAVER", 17f, seasonPalette.primary, true))
        labels.addView(makeText("Осознанное использование телефона", 11f, seasonPalette.secondary))
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(makeText("${seasonPalette.icon}  ${seasonPalette.label}", 11f, seasonPalette.accent, true))
        return row
    }

    private fun buildServiceCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(seasonPalette.panel, 20, seasonPalette.border)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        serviceDot = View(this).apply {
            background = rounded(Color.rgb(255, 190, 92), 30)
        }
        top.addView(serviceDot, LinearLayout.LayoutParams(dp(10), dp(10)))
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
        }
        serviceState = makeText("Проверяем службу…", 15f, seasonPalette.primary, true)
        labels.addView(serviceState)
        labels.addView(makeText("Нужен доступ к специальным возможностям Android", 11f, seasonPalette.secondary))
        top.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(top)

        serviceButton = TextView(this).apply {
            text = "Открыть настройки службы"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(9, 25, 24))
            background = rounded(seasonPalette.accent, 14)
            setPadding(dp(14), dp(15), dp(14), dp(15))
            isClickable = true
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        val buttonParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) }
        card.addView(serviceButton, buttonParams)
        return card
    }

    private fun refreshServiceStatus() {
        val enabled = isPauseServiceEnabled()
        serviceState.text = if (enabled) "Служба включена" else "Служба не включена"
        serviceDot.background = rounded(
            if (enabled) seasonPalette.accent else Color.rgb(255, 190, 92),
            30
        )
        serviceButton.text = if (enabled) "Управлять настройками службы" else "Включить Time Saver"
    }

    private fun isPauseServiceEnabled(): Boolean {
        val raw = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return raw.split(':').any { entry ->
            val component = ComponentName.unflattenFromString(entry)
            component?.packageName == packageName &&
                component.className == PauseAccessibilityService::class.java.name
        }
    }

    private fun buildSectionHeader(title: String): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(makeText(title, 19f, seasonPalette.primary, true), LinearLayout.LayoutParams(0, -2, 1f))
        selectedCount = makeText("0 выбрано", 12f, seasonPalette.accent, true)
        row.addView(selectedCount)
        updateSelectedCount()
        return row
    }

    private fun buildSearchField(): View {
        searchField = EditText(this).apply {
            hint = "Поиск приложения"
            setHintTextColor(Color.rgb(112, 137, 145))
            setTextColor(seasonPalette.primary)
            textSize = 14f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(15), dp(13), dp(15), dp(13))
            background = rounded(seasonPalette.panel, 14, seasonPalette.border)
        }
        searchField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderAppList(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        return searchField
    }

    private fun buildDurationCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            background = rounded(seasonPalette.panel, 18, seasonPalette.border)
        }
        card.addView(makeText("Длительность паузы", 14f, seasonPalette.primary, true))
        val current = prefs.getInt("pause_seconds", 5).coerceIn(1, 60)
        val value = makeText("$current сек", 22f, seasonPalette.accent, true)
        value.setPadding(0, dp(7), 0, dp(4))
        card.addView(value)
        card.addView(makeText("Перед продолжением приложение подождёт выбранное время.", 11f, seasonPalette.secondary))
            .apply { setPadding(0, 0, 0, dp(7)) }
        val seek = SeekBar(this).apply {
            max = 59
            progress = current - 1
            progressTintList = ColorStateList.valueOf(seasonPalette.accent)
            thumbTintList = ColorStateList.valueOf(seasonPalette.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val seconds = progress + 1
                    value.text = "$seconds сек"
                    if (fromUser) prefs.edit().putInt("pause_seconds", seconds).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        card.addView(seek, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(2)
        })
        val scale = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(makeText("1 сек", 10f, seasonPalette.secondary), LinearLayout.LayoutParams(0, -2, 1f))
            addView(makeText("60 сек", 10f, seasonPalette.secondary).apply {
                gravity = Gravity.END
            })
        }
        card.addView(scale)
        return card
    }

    private fun buildFeaturesCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(15), dp(15), dp(15))
            background = rounded(seasonPalette.panel, 18, seasonPalette.border)
        }
        card.addView(makeText("Дополнительные функции", 16f, seasonPalette.primary, true))
        card.addView(makeText("Настрой Time Saver под себя.", 11f, seasonPalette.secondary).apply {
            setPadding(0, dp(4), 0, dp(12))
        })

        addToggleSetting(
            card,
            "Сезонные эффекты на рабочем столе",
            "Снег, лепестки, солнечная пыль или листья поверх домашнего экрана.",
            "desktop_effects_enabled",
            true
        )
        card.addView(space(7))

        card.addView(makeText("Статистика за сегодня", 13f, seasonPalette.primary, true))
        dailyStats = makeText("", 12f, seasonPalette.secondary)
        dailyStats.setPadding(0, dp(5), 0, dp(7))
        card.addView(dailyStats)

        dailyGoalStatus = makeText("", 11f, seasonPalette.accent, true)
        card.addView(dailyGoalStatus)
        dailyProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(seasonPalette.accent)
            progressBackgroundTintList = ColorStateList.valueOf(seasonPalette.border)
        }
        card.addView(dailyProgress, LinearLayout.LayoutParams(-1, dp(7)).apply {
            topMargin = dp(6)
            bottomMargin = dp(9)
        })

        val goalLabel = makeText("", 12f, seasonPalette.secondary, true)
        card.addView(goalLabel)
        val goalSeek = SeekBar(this).apply {
            max = 29
            progress = (prefs.getInt("daily_goal", 10).coerceIn(1, 30) - 1)
            progressTintList = ColorStateList.valueOf(seasonPalette.accent)
            thumbTintList = ColorStateList.valueOf(seasonPalette.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val goal = progress + 1
                    goalLabel.text = "Цель: $goal пауз в день"
                    if (fromUser) {
                        prefs.edit().putInt("daily_goal", goal).apply()
                        refreshDailyStats()
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        goalLabel.text = "Цель: ${prefs.getInt("daily_goal", 10).coerceIn(1, 30)} пауз в день"
        card.addView(goalSeek)
        refreshDailyStats()

        card.addView(space(8))
        addToggleSetting(
            card,
            "Расписание защиты",
            "Пауза срабатывает только в выбранный промежуток времени.",
            "schedule_enabled",
            false
        )
        scheduleSummary = makeText("", 12f, seasonPalette.secondary)
        scheduleSummary.setPadding(0, dp(5), 0, dp(8))
        card.addView(scheduleSummary)
        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val startButton = makeActionButton("Начало", seasonPalette.soft, seasonPalette.primary).apply {
            background = rounded(seasonPalette.soft, 12, seasonPalette.border)
            setOnClickListener {
                showTimePicker("schedule_start_minute", 8 * 60)
            }
        }
        val endButton = makeActionButton("Конец", seasonPalette.soft, seasonPalette.primary).apply {
            background = rounded(seasonPalette.soft, 12, seasonPalette.border)
            setOnClickListener {
                showTimePicker("schedule_end_minute", 22 * 60)
            }
        }
        timeRow.addView(startButton, LinearLayout.LayoutParams(0, -2, 1f))
        timeRow.addView(endButton, LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginStart = dp(8)
        })
        card.addView(timeRow)
        refreshScheduleSummary()

        card.addView(space(8))
        addToggleSetting(
            card,
            "Вибрация после паузы",
            "Короткий сигнал, когда отсчёт закончится.",
            "vibration_enabled",
            true
        )

        return card
    }

    private fun addToggleSetting(
        parent: LinearLayout,
        title: String,
        description: String,
        key: String,
        defaultValue: Boolean
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        textCol.addView(makeText(title, 13f, seasonPalette.primary, true))
        textCol.addView(makeText(description, 10f, seasonPalette.secondary).apply {
            setPadding(0, dp(3), dp(7), 0)
        })
        row.addView(textCol, LinearLayout.LayoutParams(0, -2, 1f))
        val toggle = Switch(this).apply {
            isChecked = prefs.getBoolean(key, defaultValue)
            thumbTintList = ColorStateList.valueOf(if (isChecked) seasonPalette.accent else seasonPalette.secondary)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
                thumbTintList = ColorStateList.valueOf(if (checked) seasonPalette.accent else seasonPalette.secondary)
            }
        }
        row.addView(toggle)
        parent.addView(row)
    }

    private fun showTimePicker(key: String, defaultMinute: Int) {
        val minute = prefs.getInt(key, defaultMinute).coerceIn(0, 1439)
        TimePickerDialog(
            this,
            { _, hour, minuteOfHour ->
                prefs.edit().putInt(key, hour * 60 + minuteOfHour).apply()
                refreshScheduleSummary()
            },
            minute / 60,
            minute % 60,
            true
        ).show()
    }

    private fun refreshScheduleSummary() {
        if (!::scheduleSummary.isInitialized) return
        val start = prefs.getInt("schedule_start_minute", 8 * 60).coerceIn(0, 1439)
        val end = prefs.getInt("schedule_end_minute", 22 * 60).coerceIn(0, 1439)
        scheduleSummary.text = "Активно с ${formatTime(start)} до ${formatTime(end)}"
    }

    private fun refreshDailyStats() {
        if (!::dailyStats.isInitialized || !::dailyProgress.isInitialized) return
        val count = todayPauseCount()
        val goal = prefs.getInt("daily_goal", 10).coerceIn(1, 30)
        dailyStats.text = "Показано пауз: $count"
        dailyGoalStatus.text = if (count >= goal) "Дневная цель выполнена" else "До цели осталось: ${goal - count}"
        dailyProgress.progress = (count * 100 / goal).coerceIn(0, 100)
    }

    private fun todayPauseCount(): Int {
        val today = Calendar.getInstance().get(Calendar.YEAR) * 1000 +
            Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val storedDay = prefs.getInt("pause_count_day", -1)
        if (storedDay != today) {
            prefs.edit().putInt("pause_count_day", today).putInt("pause_count", 0).apply()
            return 0
        }
        return prefs.getInt("pause_count", 0)
    }

    private fun formatTime(totalMinutes: Int): String =
        String.format("%02d:%02d", totalMinutes / 60, totalMinutes % 60)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = rounded(seasonPalette.panel, 16, seasonPalette.border)
        }
        card.addView(makeText("Длительность паузы", 13f, seasonPalette.primary, true))
        card.addView(makeText("После отсчёта появится кнопка продолжения", 11f, seasonPalette.secondary).apply {
            setPadding(0, dp(3), 0, dp(10))
        })
        durationChoices = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        card.addView(durationChoices)
        renderDurationChoices()
        return card
    }

    private fun renderDurationChoices() {
        if (!::durationChoices.isInitialized) return
        durationChoices.removeAllViews()
        val current = prefs.getInt("pause_seconds", 5)
        listOf(3, 5, 10).forEach { seconds ->
            val active = current == seconds
            val chip = TextView(this).apply {
                text = seconds.toString() + " сек"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) Color.rgb(9, 25, 24) else seasonPalette.secondary)
                background = rounded(
                    if (active) seasonPalette.accent else Color.rgb(24, 39, 46),
                    12,
                    if (active) seasonPalette.accent else seasonPalette.border
                )
                isClickable = true
                setPadding(dp(18), dp(11), dp(18), dp(11))
                setOnClickListener {
                    prefs.edit().putInt("pause_seconds", seconds).apply()
                    renderDurationChoices()
                }
            }
            val params = LinearLayout.LayoutParams(0, -2, 1f)
            if (seconds != 3) params.marginStart = dp(8)
            durationChoices.addView(chip, params)
        }
    }

    private fun renderAppList(query: String) {
        if (!::appList.isInitialized) return
        appList.removeAllViews()
        val needle = query.trim().lowercase()
        val visible = appEntries.filter { it.label.lowercase().contains(needle) }
        if (visible.isEmpty()) {
            val empty = makeText(
                if (needle.isEmpty()) "На устройстве не найдено приложений с ярлыками." else "Ничего не найдено.",
                13f,
                seasonPalette.secondary
            )
            empty.gravity = Gravity.CENTER
            empty.setPadding(dp(12), dp(26), dp(12), dp(26))
            appList.addView(empty)
            return
        }

        visible.forEachIndexed { index, entry ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = rounded(seasonPalette.panel, 16, seasonPalette.border)
                isClickable = true
            }
            val icon = ImageView(this).apply {
                setImageDrawable(entry.icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            row.addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)))

            val labels = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(11), 0, dp(8), 0)
            }
            labels.addView(makeText(entry.label, 14f, seasonPalette.primary, true).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            val detail = makeText(
                if (entry.packageName in selectedApps) "Пауза включена" else "Без паузы",
                11f,
                if (entry.packageName in selectedApps) seasonPalette.accent else seasonPalette.secondary
            )
            labels.addView(detail)
            row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))

            val check = CheckBox(this).apply {
                isChecked = entry.packageName in selectedApps
                buttonTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(seasonPalette.accent, Color.rgb(91, 115, 123))
                )
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selectedApps.add(entry.packageName)
                    else selectedApps.remove(entry.packageName)
                    prefs.edit().putStringSet("apps", selectedApps.toSet()).apply()
                    detail.text = if (checked) "Пауза включена" else "Без паузы"
                    detail.setTextColor(if (checked) seasonPalette.accent else seasonPalette.secondary)
                    updateSelectedCount()
                }
            }
            row.addView(check, LinearLayout.LayoutParams(dp(42), dp(48)))
            row.setOnClickListener { check.isChecked = !check.isChecked }

            val params = LinearLayout.LayoutParams(-1, -2)
            if (index > 0) params.topMargin = dp(8)
            appList.addView(row, params)
            row.alpha = 0f
            row.translationY = dp(8).toFloat()
            row.animate().alpha(1f).translationY(0f).setStartDelay((index * 24L).coerceAtMost(180L)).setDuration(240L).setInterpolator(DecelerateInterpolator()).start()
        }
    }

    private fun updateSelectedCount() {
        if (::selectedCount.isInitialized) {
            selectedCount.text = selectedApps.size.toString() + " выбрано"
        }
    }

    private fun makeText(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }
    }

    private fun space(height: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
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
}
