package com.timesaver.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("shield", Context.MODE_PRIVATE) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(0xFF101D22.toInt())
        }
        root.addView(TextView(this).apply {
            text = "Time Saver"
            textSize = 30f
            setTextColor(0xFFFFFFFF.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Выбери приложения, перед которыми появится пауза."
            textSize = 15f
            setTextColor(0xFFB7C7CC.toInt())
            setPadding(0, 8, 0, 18)
        })
        val settings = Button(this).apply {
            text = "Включить системную службу"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        root.addView(settings)
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val pm = packageManager
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launch, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }.filter { it.first != packageName }
            .sortedBy { it.second.lowercase() }
        val selected = prefs.getStringSet("apps", emptySet())?.toMutableSet() ?: mutableSetOf()
        apps.forEach { (pkg, label) ->
            val check = CheckBox(this).apply {
                text = label
                tag = pkg
                textSize = 16f
                setTextColor(0xFFFFFFFF.toInt())
                isChecked = selected.contains(pkg)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selected.add(pkg) else selected.remove(pkg)
                    prefs.edit().putStringSet("apps", selected.toSet()).apply()
                }
            }
            list.addView(check)
        }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "Пауза появляется после переключения в выбранное приложение. Android не даёт этому приложению отменить запуск заранее."
            textSize = 13f
            setTextColor(0xFFB7C7CC.toInt())
            setPadding(0, 12, 0, 0)
        })
        setContentView(root)
    }
}