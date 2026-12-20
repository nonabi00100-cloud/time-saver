package com.timesaver.app

import android.app.Activity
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
import android.widget.TextView
import android.widget.Toast
import android.content.pm.PackageManager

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
    private lateinit var durationChoices: LinearLayout

    private val backgroundColor = Color.rgb(10, 17, 21)
    private val panelColor = Color.rgb(17, 28, 34)
    private val accentColor = Color.rgb(103, 226, 190)
    private val primaryText = Color.rgb(242, 248, 247)
    private val secondaryText = Color.rgb(151, 174, 181)
    private val borderColor = Color.rgb(35, 54, 62)

    private data class AppEntry(
        val packageName: String,
        val label: String,
        val icon: android.graphics.drawable.Drawable
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor
        window.decorView.systemUiVisibility = 0

        selectedApps.addAll(prefs.getStringSet("apps", emptySet())?.toSet() ?: emptySet())
        loadApps()
        buildScreen()
    }

    override fun onResume() {
        super.onResume()
        if (::serviceState.isInitialized) refreshServiceStatus()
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

    private fun buildScreen() {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(18), dp(18), dp(18), dp(30))
            setBackgroundColor(backgroundColor)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(content, ViewGroup.LayoutParams(-1, -2))

        content.addView(buildBrandHeader())
        content.addView(space(24))
        content.addView(makeText("Сделай паузу перед тем, как открыть приложение.", 27f, primaryText, true))
        content.addView(space(8))
        content.addView(makeText("Выбери приложения. Time Saver напомнит остановиться на несколько секунд перед входом.", 14f, secondaryText))
        content.addView(space(22))
        content.addView(buildServiceCard())
        content.addView(space(26))
        content.addView(buildSectionHeader("Защита приложений"))
        content.addView(space(10))
        content.addView(buildSearchField())
        content.addView(space(14))
        content.addView(buildDurationCard())
        content.addView(space(16))

        appList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(appList)
        renderAppList("")

        content.addView(space(18))
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = rounded(panelColor, 16, borderColor)
        }
        val infoIcon = makeText("i", 16f, accentColor, true).apply {
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(27, 55, 55), 30)
        }
        footer.addView(infoIcon, LinearLayout.LayoutParams(dp(28), dp(28)))
        footer.addView(makeText("Пауза появляется при входе в выбранное приложение. Если выйти из него, экран паузы закроется.", 12f, secondaryText).apply {
            setPadding(dp(10), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(footer)

        setContentView(scroll)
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
            background = rounded(accentColor, 13)
        }
        row.addView(mark, LinearLayout.LayoutParams(dp(46), dp(46)))
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        labels.addView(makeText("TIME SAVER", 17f, primaryText, true))
        labels.addView(makeText("Осознанное использование телефона", 11f, secondaryText))
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(makeText("1.1", 11f, secondaryText))
        return row
    }

    private fun buildServiceCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(panelColor, 20, borderColor)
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
        serviceState = makeText("Проверяем службу…", 15f, primaryText, true)
        labels.addView(serviceState)
        labels.addView(makeText("Нужен доступ к специальным возможностям Android", 11f, secondaryText))
        top.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(top)

        serviceButton = TextView(this).apply {
            text = "Открыть настройки службы"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(9, 25, 24))
            background = rounded(accentColor, 14)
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
            if (enabled) accentColor else Color.rgb(255, 190, 92),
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
        row.addView(makeText(title, 19f, primaryText, true), LinearLayout.LayoutParams(0, -2, 1f))
        selectedCount = makeText("0 выбрано", 12f, accentColor, true)
        row.addView(selectedCount)
        updateSelectedCount()
        return row
    }

    private fun buildSearchField(): View {
        searchField = EditText(this).apply {
            hint = "Поиск приложения"
            setHintTextColor(Color.rgb(112, 137, 145))
            setTextColor(primaryText)
            textSize = 14f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(15), dp(13), dp(15), dp(13))
            background = rounded(panelColor, 14, borderColor)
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
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = rounded(panelColor, 16, borderColor)
        }
        card.addView(makeText("Длительность паузы", 13f, primaryText, true))
        card.addView(makeText("После отсчёта появится кнопка продолжения", 11f, secondaryText).apply {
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
                setTextColor(if (active) Color.rgb(9, 25, 24) else secondaryText)
                background = rounded(
                    if (active) accentColor else Color.rgb(24, 39, 46),
                    12,
                    if (active) accentColor else borderColor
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
                secondaryText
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
                background = rounded(panelColor, 16, borderColor)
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
            labels.addView(makeText(entry.label, 14f, primaryText, true).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            val detail = makeText(
                if (entry.packageName in selectedApps) "Пауза включена" else "Без паузы",
                11f,
                if (entry.packageName in selectedApps) accentColor else secondaryText
            )
            labels.addView(detail)
            row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))

            val check = CheckBox(this).apply {
                isChecked = entry.packageName in selectedApps
                buttonTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(accentColor, Color.rgb(91, 115, 123))
                )
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selectedApps.add(entry.packageName)
                    else selectedApps.remove(entry.packageName)
                    prefs.edit().putStringSet("apps", selectedApps.toSet()).apply()
                    detail.text = if (checked) "Пауза включена" else "Без паузы"
                    detail.setTextColor(if (checked) accentColor else secondaryText)
                    updateSelectedCount()
                }
            }
            row.addView(check, LinearLayout.LayoutParams(dp(42), dp(48)))
            row.setOnClickListener { check.isChecked = !check.isChecked }

            val params = LinearLayout.LayoutParams(-1, -2)
            if (index > 0) params.topMargin = dp(8)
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
