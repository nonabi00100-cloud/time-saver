package com.timesaver.app

import android.graphics.Color
import java.util.Calendar

object SeasonTheme {
    data class Palette(
        val season: String,
        val label: String,
        val icon: String,
        val background: Int,
        val panel: Int,
        val accent: Int,
        val accentText: Int,
        val primary: Int,
        val secondary: Int,
        val border: Int,
        val soft: Int,
        val gradientEnd: Int
    )

    fun current(): Palette {
        return when (Calendar.getInstance().get(Calendar.MONTH)) {
            Calendar.DECEMBER, Calendar.JANUARY, Calendar.FEBRUARY -> Palette(
                season = "winter",
                label = "Зима",
                icon = "❄",
                background = Color.rgb(10, 16, 25),
                panel = Color.rgb(19, 30, 44),
                accent = Color.rgb(143, 198, 245),
                accentText = Color.rgb(13, 27, 42),
                primary = Color.rgb(241, 247, 253),
                secondary = Color.rgb(157, 177, 198),
                border = Color.rgb(42, 59, 78),
                soft = Color.rgb(25, 43, 62),
                gradientEnd = Color.rgb(21, 39, 59)
            )
            Calendar.MARCH, Calendar.APRIL, Calendar.MAY -> Palette(
                season = "spring",
                label = "Весна",
                icon = "✿",
                background = Color.rgb(9, 19, 16),
                panel = Color.rgb(17, 34, 27),
                accent = Color.rgb(133, 225, 173),
                accentText = Color.rgb(10, 36, 24),
                primary = Color.rgb(241, 250, 244),
                secondary = Color.rgb(159, 188, 169),
                border = Color.rgb(42, 68, 51),
                soft = Color.rgb(25, 48, 35),
                gradientEnd = Color.rgb(20, 48, 35)
            )
            Calendar.JUNE, Calendar.JULY, Calendar.AUGUST -> Palette(
                season = "summer",
                label = "Лето",
                icon = "☀",
                background = Color.rgb(19, 19, 12),
                panel = Color.rgb(35, 35, 20),
                accent = Color.rgb(244, 211, 121),
                accentText = Color.rgb(44, 34, 9),
                primary = Color.rgb(252, 249, 235),
                secondary = Color.rgb(194, 187, 145),
                border = Color.rgb(72, 67, 39),
                soft = Color.rgb(50, 48, 27),
                gradientEnd = Color.rgb(48, 43, 22)
            )
            else -> Palette(
                season = "autumn",
                label = "Осень",
                icon = "🍂",
                background = Color.rgb(23, 15, 13),
                panel = Color.rgb(39, 25, 21),
                accent = Color.rgb(244, 163, 111),
                accentText = Color.rgb(46, 22, 10),
                primary = Color.rgb(255, 245, 238),
                secondary = Color.rgb(197, 165, 149),
                border = Color.rgb(77, 49, 39),
                soft = Color.rgb(55, 34, 27),
                gradientEnd = Color.rgb(55, 31, 23)
            )
        }
    }
}
