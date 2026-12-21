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
    private val socialApps = mutableSetOf<String>()
    private val appEntries = mutableListOf<AppEntry>()
    private val weeklyBars = mutableListOf<ProgressBar>()
    private val weeklyDayLabels = mutableListOf<TextView>()
    private val weeklyTimeLabels = mutableListOf<TextView>()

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
    private lateinit var usageAccessStatus: TextView
    private lateinit var totalScreenTimeText: TextView
    private lateinit var socialScreenTimeText: TextView
    private lateinit var smartRecommendationText: TextView
    private lateinit var weeklyReportSummary: TextView
    private lateinit var socialAppsInfo: TextView
    private lateinit var socialLimitValue: TextView
    private lateinit var socialPauseValue: TextView
    private lateinit var breakIntervalValue: TextView
    private lateinit var socialLimitToggle: Switch
    private lateinit var socialPauseToggle: Switch
    private lateinit var breakReminderToggle: Switch
    private lateinit var socialLimitSeek: SeekBar
    private lateinit var socialPauseSeek: SeekBar
    private lateinit var breakIntervalSeek: SeekBar
    private lateinit var usageAccessButton: TextView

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
            refreshUsageStats()
            refreshWeeklyReport()
            refreshSocialAppsInfo()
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
                    AppEntry(
                        pkg,
                        resolve.loadLabel(pm).toString(),
                        runCatching { resolve.loadIcon(pm) }.getOrElse { pm.getApplicationIcon(pkg) }
                    )
                }.getOrNull()
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }

        appEntries.clear()
        appEntries.addAll(found)

        val availablePackages = found.map { it.packageName }.toSet()
        selectedApps.retainAll(availablePackages)
        prefs.edit().putStringSet("apps", selectedApps.toSet()).apply()

        val savedSocialApps = prefs.getStringSet("social_apps", null)
        socialApps.clear()
        if (savedSocialApps != null) {
            socialApps.addAll(savedSocialApps.intersect(availablePackages))
        } else {
            val knownSocialPackages = setOf(
                "com.vkontakte.android",
                "com.instagram.android",
                "com.facebook.katana",
                "com.zhiliaoapp.musically",
                "com.ss.android.ugc.trill",
                "com.twitter.android",
                "com.snapchat.android",
                "com.reddit.frontpage",
                "com.discord",
                "org.telegram.messenger",
                "com.whatsapp",
                "com.facebook.orca",
                "com.threads.android"
            )
            found.forEach { entry ->
                val systemCategory = runCatching {
                    packageManager.getApplicationInfo(entry.packageName, 0).category
                }.getOrDefault(android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED)
                if (entry.packageName in knownSocialPackages ||
                    systemCategory == android.content.pm.ApplicationInfo.CATEGORY_SOCIAL
                ) socialApps.add(entry.packageName)
            }
            prefs.edit().putStringSet("social_apps", socialApps.toSet()).apply()
        }
    }

    private fun buildPermissionScreen() {
        val scroll = ScrollView(this).apply {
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
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setTextColor(textColor)
            background = rounded(fill, 14)
            minHeight = dp(48)
            setPadding(dp(16), dp(14), dp(16), dp(14))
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
                    .setStartDelay((index * 24L).coerceAtMost(180L))
                    .setDuration(250L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }
    }

    private fun buildScreen() {
        val scroll = SeasonalEffectsScrollView(this, seasonPalette).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setPadding(dp(20), dp(18), dp(20), dp(34))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(content, ViewGroup.LayoutParams(-1, -2))

        content.addView(buildBrandHeader())
        content.addView(space(30))
        content.addView(makeText("Пауза перед запуском", 29f, seasonPalette.primary, true))
        content.addView(space(7))
        content.addView(makeText(
            "Выбери приложения и задай время остановки перед входом.",
            14f,
            seasonPalette.secondary
        ))
        content.addView(space(22))
        content.addView(buildServiceCard())

        content.addView(space(26))
        content.addView(makeText("СТАТИСТИКА", 11f, seasonPalette.accent, true))
        content.addView(space(10))
        content.addView(buildUsageCard())
        content.addView(space(10))
        content.addView(buildWeeklyReportCard())

        content.addView(space(26))
        content.addView(makeText("ОГРАНИЧЕНИЯ", 11f, seasonPalette.accent, true))
        content.addView(space(10))
        content.addView(buildSocialLimitsCard())
        content.addView(space(10))
        content.addView(buildBreakReminderCard())

        content.addView(space(26))
        content.addView(makeText("НАСТРОЙКИ", 11f, seasonPalette.accent, true))
        content.addView(space(10))
        content.addView(buildDurationCard())
        content.addView(space(10))
        content.addView(buildFeaturesCard())

        content.addView(space(26))
        content.addView(buildSectionHeader("Приложения"))
        content.addView(space(10))
        content.addView(makeText(
            "Включи паузу для нужных приложений. Отметка «Соц.» добавляет их в общий лимит.",
            12f,
            seasonPalette.secondary
        ))
        content.addView(space(10))
        content.addView(buildSearchField())
        content.addView(space(12))

        appList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(appList)
        renderAppList("")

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
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setTextColor(seasonPalette.accentText)
            background = rounded(seasonPalette.accent, 12)
        }
        row.addView(mark, LinearLayout.LayoutParams(dp(42), dp(42)))

        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
        }
        labels.addView(makeText("TIME SAVER", 15f, seasonPalette.primary, true))
        labels.addView(makeText("ФОКУС И ПРИЛОЖЕНИЯ", 9f, seasonPalette.secondary, true))
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))

        val season = makeText(seasonPalette.label.uppercase(), 10f, seasonPalette.accent, true).apply {
            background = rounded(seasonPalette.soft, 10)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            gravity = Gravity.CENTER
        }
        row.addView(season)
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
            setTextColor(seasonPalette.accentText)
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

    private fun buildUsageCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(seasonPalette.panel, 20, seasonPalette.border)
        }
        card.addView(makeText("Экранное время", 17f, seasonPalette.primary, true))
        card.addView(makeText(
            "Статистика берётся из системного счётчика Android. Содержимое приложений не читается.",
            11f,
            seasonPalette.secondary
        ).apply { setPadding(0, dp(5), 0, dp(12)) })

        usageAccessStatus = makeText("", 12f, seasonPalette.secondary)
        card.addView(usageAccessStatus)
        totalScreenTimeText = makeText("Сегодня всего: --", 15f, seasonPalette.primary, true)
        totalScreenTimeText.setPadding(0, dp(10), 0, dp(4))
        card.addView(totalScreenTimeText)
        socialScreenTimeText = makeText("Социальные приложения: --", 13f, seasonPalette.accent, true)
        socialScreenTimeText.setPadding(0, 0, 0, dp(10))
        card.addView(socialScreenTimeText)
        smartRecommendationText = makeText("", 12f, seasonPalette.secondary)
        smartRecommendationText.setPadding(0, 0, 0, dp(12))
        card.addView(smartRecommendationText)

        usageAccessButton = makeActionButton(
            "Открыть доступ к статистике",
            seasonPalette.soft,
            seasonPalette.primary
        ).apply {
            background = rounded(seasonPalette.soft, 14, seasonPalette.border)
            setOnClickListener {
                if (UsageTimeTracker.hasUsageAccess(this@MainActivity)) {
                    refreshUsageStats()
                    refreshWeeklyReport()
                } else {
                    runCatching { startActivity(UsageTimeTracker.usageSettingsIntent()) }
                        .onFailure {
                            Toast.makeText(this@MainActivity, "Открой настройки Android и найди «Доступ к статистике использования».", Toast.LENGTH_LONG).show()
                        }
                }
            }
        }
        card.addView(usageAccessButton)

        val applySmart = makeActionButton(
            "Применить расчёт",
            seasonPalette.accent,
            seasonPalette.accentText
        )
        applySmart.setOnClickListener { applySmartSettings() }
        card.addView(applySmart, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(9)
        })
        refreshUsageStats()
        return card
    }

    private fun buildSocialLimitsCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(seasonPalette.panel, 20, seasonPalette.border)
        }
        card.addView(makeText("Лимит социальных сетей", 17f, seasonPalette.primary, true))
        card.addView(makeText(
            "Общий дневной лимит для всех приложений, отмеченных как «Соц.» в списке ниже.",
            11f,
            seasonPalette.secondary
        ).apply { setPadding(0, dp(5), 0, dp(12)) })

        val limitRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        limitRow.addView(makeText("Ограничивать соцсети", 13f, seasonPalette.primary, true), LinearLayout.LayoutParams(0, -2, 1f))
        socialLimitToggle = Switch(this).apply {
            isChecked = prefs.getBoolean("social_limit_enabled", false)
            thumbTintList = ColorStateList.valueOf(if (isChecked) seasonPalette.accent else seasonPalette.secondary)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("social_limit_enabled", checked).apply()
                thumbTintList = ColorStateList.valueOf(if (checked) seasonPalette.accent else seasonPalette.secondary)
            }
        }
        limitRow.addView(socialLimitToggle)
        card.addView(limitRow)

        val minutes = prefs.getInt("social_limit_minutes", 90).coerceIn(15, 240)
        socialLimitValue = makeText("$minutes минут в день", 21f, seasonPalette.accent, true)
        socialLimitValue.setPadding(0, dp(8), 0, dp(2))
        card.addView(socialLimitValue)
        socialLimitSeek = SeekBar(this).apply {
            max = 45
            progress = (minutes - 15) / 5
            progressTintList = ColorStateList.valueOf(seasonPalette.accent)
            thumbTintList = ColorStateList.valueOf(seasonPalette.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = 15 + progress * 5
                    socialLimitValue.text = "$value минут в день"
                    if (fromUser) prefs.edit().putInt("social_limit_minutes", value).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        card.addView(socialLimitSeek)

        socialAppsInfo = makeText("", 11f, seasonPalette.secondary)
        socialAppsInfo.setPadding(0, dp(5), 0, dp(12))
        card.addView(socialAppsInfo)

        val pauseRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val pauseLabels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pauseLabels.addView(makeText("Пауза перед входом в соцсеть", 13f, seasonPalette.primary, true))
        pauseLabels.addView(makeText("Срабатывает один раз перед каждым новым входом.", 10f, seasonPalette.secondary))
        pauseRow.addView(pauseLabels, LinearLayout.LayoutParams(0, -2, 1f))
        socialPauseToggle = Switch(this).apply {
            isChecked = prefs.getBoolean("social_pause_enabled", true)
            thumbTintList = ColorStateList.valueOf(if (isChecked) seasonPalette.accent else seasonPalette.secondary)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("social_pause_enabled", checked).apply()
                thumbTintList = ColorStateList.valueOf(if (checked) seasonPalette.accent else seasonPalette.secondary)
            }
        }
        pauseRow.addView(socialPauseToggle)
        card.addView(pauseRow)

        val pauseSeconds = prefs.getInt("social_pause_seconds", 5).coerceIn(1, 60)
        socialPauseValue = makeText("$pauseSeconds сек", 20f, seasonPalette.accent, true)
        socialPauseValue.setPadding(0, dp(7), 0, dp(2))
        card.addView(socialPauseValue)
        socialPauseSeek = SeekBar(this).apply {
            max = 59
            progress = pauseSeconds - 1
            progressTintList = ColorStateList.valueOf(seasonPalette.accent)
            thumbTintList = ColorStateList.valueOf(seasonPalette.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = progress + 1
                    socialPauseValue.text = "$value сек"
                    if (fromUser) prefs.edit().putInt("social_pause_seconds", value).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        card.addView(socialPauseSeek)
        card.addView(makeText("Отметь нужные приложения переключателем «Соц.» в списке приложений.", 10f, seasonPalette.secondary).apply {
            setPadding(0, dp(5), 0, 0)
        })
        refreshSocialAppsInfo()
        return card
    }

    private fun buildBreakReminderCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(seasonPalette.panel, 20, seasonPalette.border)
        }
        card.addView(makeText("Напоминания о перерыве", 16f, seasonPalette.primary, true))
        card.addView(makeText(
            "Напоминание появится после длительного непрерывного использования телефона. Отсчёт сбрасывается, когда экран выключен.",
            11f,
            seasonPalette.secondary
        ).apply { setPadding(0, dp(5), 0, dp(10)) })

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(makeText("Включить напоминания", 13f, seasonPalette.primary, true), LinearLayout.LayoutParams(0, -2, 1f))
        breakReminderToggle = Switch(this).apply {
            isChecked = prefs.getBoolean("break_reminders_enabled", true)
            thumbTintList = ColorStateList.valueOf(if (isChecked) seasonPalette.accent else seasonPalette.secondary)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("break_reminders_enabled", checked).apply()
                thumbTintList = ColorStateList.valueOf(if (checked) seasonPalette.accent else seasonPalette.secondary)
            }
        }
        row.addView(breakReminderToggle)
        card.addView(row)

        val intervals = listOf(20, 30, 45, 60)
        val current = prefs.getInt("break_interval_minutes", 45).coerceIn(20, 60)
        val selected = intervals.minByOrNull { kotlin.math.abs(it - current) } ?: 45
        breakIntervalValue = makeText("Через $selected минут", 18f, seasonPalette.accent, true)
        breakIntervalValue.setPadding(0, dp(7), 0, 0)
        card.addView(breakIntervalValue)
        breakIntervalSeek = SeekBar(this).apply {
            max = 3
            progress = intervals.indexOf(selected).coerceAtLeast(0)
            progressTintList = ColorStateList.valueOf(seasonPalette.accent)
            thumbTintList = ColorStateList.valueOf(seasonPalette.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = intervals[progress.coerceIn(0, 3)]
                    breakIntervalValue.text = "Через $value минут"
                    if (fromUser) prefs.edit().putInt("break_interval_minutes", value).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        card.addView(breakIntervalSeek)
        return card
    }

    private fun buildWeeklyReportCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(seasonPalette.panel, 20, seasonPalette.border)
        }
        card.addView(makeText("Отчёт за 7 дней", 16f, seasonPalette.primary, true))
        weeklyReportSummary = makeText("Загрузка статистики…", 12f, seasonPalette.secondary)
        weeklyReportSummary.setPadding(0, dp(5), 0, dp(12))
        card.addView(weeklyReportSummary)

        weeklyBars.clear()
        weeklyDayLabels.clear()
        weeklyTimeLabels.clear()
        repeat(7) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val day = makeText("", 10f, seasonPalette.secondary)
            row.addView(day, LinearLayout.LayoutParams(dp(30), -2))
            val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progressTintList = ColorStateList.valueOf(seasonPalette.accent)
                progressBackgroundTintList = ColorStateList.valueOf(seasonPalette.border)
            }
            row.addView(bar, LinearLayout.LayoutParams(0, dp(6), 1f).apply {
                marginStart = dp(7)
                marginEnd = dp(8)
            })
            val amount = makeText("--", 10f, seasonPalette.primary, true).apply { gravity = Gravity.END }
            row.addView(amount, LinearLayout.LayoutParams(dp(58), -2))
            card.addView(row)
            weeklyBars.add(bar)
            weeklyDayLabels.add(day)
            weeklyTimeLabels.add(amount)
        }
        refreshWeeklyReport()
        return card
    }

    private fun formatDuration(milliseconds: Long): String {
        val totalMinutes = (milliseconds.coerceAtLeast(0L) / 60_000L).toInt()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 -> "$hours ч $minutes мин"
            totalMinutes > 0 -> "$totalMinutes мин"
            else -> "меньше минуты"
        }
    }

    private fun refreshUsageStats() {
        if (!::usageAccessStatus.isInitialized) return
        if (!UsageTimeTracker.hasUsageAccess(this)) {
            usageAccessStatus.text = "Доступ к статистике не включён. Нажми кнопку ниже и разреши Time Saver доступ в настройках Android."
            totalScreenTimeText.text = "Сегодня всего: недоступно"
            socialScreenTimeText.text = "Соцсети: недоступно"
            smartRecommendationText.text = "После включения доступа появится расчёт настроек по экранному времени."
            usageAccessButton.text = "Открыть доступ к статистике"
            if (::weeklyReportSummary.isInitialized) weeklyReportSummary.text = "Включи доступ к статистике, чтобы увидеть отчёт."
            return
        }

        val tracked = appEntries.map { it.packageName }.toSet()
        val today = UsageTimeTracker.getToday(this, tracked, socialApps)
        usageAccessStatus.text = "Системная статистика доступна"
        usageAccessButton.text = "Обновить статистику"
        totalScreenTimeText.text = "Сегодня всего: " + formatDuration(today.totalMillis)
        socialScreenTimeText.text = "Соцсети: " + formatDuration(today.socialMillis)

        val totalMinutes = (today.totalMillis / 60_000L).toInt()
        val socialMinutes = (today.socialMillis / 60_000L).toInt()
        val recommendation = smartSettingsFor(totalMinutes, socialMinutes)
        smartRecommendationText.text =
            "По экранному времени: лимит соцсетей " + recommendation.first +
            " мин, пауза перед входом " + recommendation.second + " сек."
    }

    private fun smartSettingsFor(totalMinutes: Int, socialMinutes: Int): Pair<Int, Int> {
        return when {
            socialMinutes >= 180 || totalMinutes >= 360 -> 60 to 15
            socialMinutes >= 120 || totalMinutes >= 300 -> 90 to 10
            else -> 120 to 5
        }
    }

    private fun applySmartSettings() {
        if (!UsageTimeTracker.hasUsageAccess(this)) {
            Toast.makeText(this, "Сначала включи доступ к статистике использования Android.", Toast.LENGTH_LONG).show()
            runCatching { startActivity(UsageTimeTracker.usageSettingsIntent()) }
            return
        }
        val today = UsageTimeTracker.getToday(this, appEntries.map { it.packageName }.toSet(), socialApps)
        val totalMinutes = (today.totalMillis / 60_000L).toInt()
        val socialMinutes = (today.socialMillis / 60_000L).toInt()
        val settings = smartSettingsFor(totalMinutes, socialMinutes)
        prefs.edit()
            .putInt("social_limit_minutes", settings.first)
            .putInt("social_pause_seconds", settings.second)
            .putBoolean("social_limit_enabled", true)
            .putBoolean("social_pause_enabled", true)
            .apply()

        if (::socialLimitToggle.isInitialized) socialLimitToggle.isChecked = true
        if (::socialPauseToggle.isInitialized) socialPauseToggle.isChecked = true
        if (::socialLimitSeek.isInitialized) socialLimitSeek.progress = (settings.first - 15) / 5
        if (::socialPauseSeek.isInitialized) socialPauseSeek.progress = settings.second - 1
        if (::socialLimitValue.isInitialized) socialLimitValue.text = settings.first.toString() + " минут в день"
        if (::socialPauseValue.isInitialized) socialPauseValue.text = settings.second.toString() + " сек"
        refreshUsageStats()
        Toast.makeText(this, "Режим настроен по сегодняшнему экранному времени.", Toast.LENGTH_SHORT).show()
    }

    private fun refreshSocialAppsInfo() {
        if (!::socialAppsInfo.isInitialized) return
        val names = appEntries.filter { it.packageName in socialApps }.map { it.label }
        socialAppsInfo.text = if (names.isEmpty()) {
            "Социальные приложения не отмечены. Включи отметку «Соц.» в списке ниже."
        } else {
            "Учитываются " + names.size + ": " + names.take(5).joinToString(", ") +
                if (names.size > 5) " и ещё " + (names.size - 5) else "."
        }
    }

    private fun refreshWeeklyReport() {
        if (!::weeklyReportSummary.isInitialized) return
        if (!UsageTimeTracker.hasUsageAccess(this)) {
            weeklyReportSummary.text = "Включи доступ к статистике использования Android, чтобы увидеть отчёт за 7 дней."
            weeklyBars.forEach { it.progress = 0 }
            weeklyDayLabels.forEach { it.text = "" }
            weeklyTimeLabels.forEach { it.text = "--" }
            return
        }

        val days = UsageTimeTracker.getLastSevenDays(
            this,
            appEntries.map { it.packageName }.toSet(),
            socialApps
        )
        if (days.isEmpty()) return
        val averageTotal = days.sumOf { it.totalMillis } / days.size
        val averageSocial = days.sumOf { it.socialMillis } / days.size
        val busiest = days.maxByOrNull { it.totalMillis }
        val busiestLabel = busiest?.let {
            java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault())
                .format(java.util.Date(it.dayStartMillis))
        } ?: "—"
        weeklyReportSummary.text =
            "Среднее за день: " + formatDuration(averageTotal) +
            ". Соцсети: " + formatDuration(averageSocial) +
            " в день. Самый загруженный день: " + busiestLabel + "."

        val maxTime = days.maxOfOrNull { it.totalMillis }?.coerceAtLeast(1L) ?: 1L
        days.forEachIndexed { index, day ->
            if (index < weeklyBars.size) {
                val percent = (day.totalMillis * 100L / maxTime).toInt().coerceIn(0, 100)
                weeklyBars[index].progress = percent
                weeklyDayLabels[index].text = java.text.SimpleDateFormat("EE", java.util.Locale.getDefault())
                    .format(java.util.Date(day.dayStartMillis))
                weeklyTimeLabels[index].text = formatDurationShort(day.totalMillis)
            }
        }
    }

    private fun formatDurationShort(milliseconds: Long): String {
        val minutes = (milliseconds.coerceAtLeast(0L) / 60_000L).toInt()
        return if (minutes >= 60) (minutes / 60).toString() + "ч" + (minutes % 60) + "м" else minutes.toString() + "м"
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
        val hintText = makeText("Перед продолжением приложение подождёт выбранное время.", 11f, seasonPalette.secondary)
        hintText.setPadding(0, 0, 0, dp(7))
        card.addView(hintText)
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
        card.addView(makeText("Параметры приложения", 16f, seasonPalette.primary, true))
        card.addView(makeText("Сезонные эффекты, расписание и сигналы.", 11f, seasonPalette.secondary).apply {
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
            val detail = makeText("", 10f, seasonPalette.secondary)
            val updateDetail = {
                val isSelected = entry.packageName in selectedApps
                val isSocial = entry.packageName in socialApps
                detail.text = when {
                    isSelected && isSocial -> "Пауза включена · Соцсеть"
                    isSelected -> "Пауза включена"
                    isSocial -> "Соцсеть"
                    else -> "Без ограничений"
                }
                detail.setTextColor(if (isSelected || isSocial) seasonPalette.accent else seasonPalette.secondary)
                row.background = rounded(
                    if (isSelected) seasonPalette.soft else seasonPalette.panel,
                    14,
                    seasonPalette.border
                )
            }
            updateDetail()
            labels.addView(detail)
            row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))

            val controls = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tint = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(seasonPalette.accent, Color.rgb(91, 115, 123))
            )
            val pauseCheck = CheckBox(this).apply {
                text = "Пауза"
                textSize = 10f
                minWidth = 0
                setPadding(0, 0, 0, 0)
                isChecked = entry.packageName in selectedApps
                buttonTintList = tint
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selectedApps.add(entry.packageName) else selectedApps.remove(entry.packageName)
                    prefs.edit().putStringSet("apps", selectedApps.toSet()).apply()
                    updateSelectedCount()
                    updateDetail()
                }
            }
            val socialCheck = CheckBox(this).apply {
                text = "Соц."
                textSize = 10f
                minWidth = 0
                setPadding(0, 0, 0, 0)
                isChecked = entry.packageName in socialApps
                buttonTintList = tint
                setOnCheckedChangeListener { _, checked ->
                    if (checked) socialApps.add(entry.packageName) else socialApps.remove(entry.packageName)
                    prefs.edit().putStringSet("social_apps", socialApps.toSet()).apply()
                    updateDetail()
                    refreshSocialAppsInfo()
                    refreshUsageStats()
                    refreshWeeklyReport()
                }
            }
            controls.addView(pauseCheck)
            controls.addView(socialCheck)
            row.addView(controls, LinearLayout.LayoutParams(dp(82), -2))
            row.setOnClickListener { pauseCheck.isChecked = !pauseCheck.isChecked }

            val params = LinearLayout.LayoutParams(-1, -2)
            if (index > 0) params.topMargin = dp(7)
            appList.addView(row, params)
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
            typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.create("sans-serif", Typeface.NORMAL)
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
