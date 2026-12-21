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

    private fun palette(
        season: String,
        label: String,
        icon: String,
        accent: Int,
        accentText: Int,
        gradientEnd: Int
    ) = Palette(
        season = season,
        label = label,
        icon = icon,
        background = Color.rgb(10, 15, 19),
        panel = Color.rgb(19, 27, 32),
        accent = accent,
        accentText = accentText,
        primary = Color.rgb(239, 244, 244),
        secondary = Color.rgb(151, 165, 169),
        border = Color.rgb(39, 52, 57),
        soft = Color.rgb(25, 37, 42),
        gradientEnd = gradientEnd
    )

    fun current(): Palette {
        return when (Calendar.getInstance().get(Calendar.MONTH)) {
            Calendar.DECEMBER, Calendar.JANUARY, Calendar.FEBRUARY -> palette(
                "winter", "Зима", "❄",
                Color.rgb(177, 205, 222), Color.rgb(10, 24, 32),
                Color.rgb(14, 24, 31)
            )
            Calendar.MARCH, Calendar.APRIL, Calendar.MAY -> palette(
                "spring", "Весна", "✿",
                Color.rgb(160, 201, 174), Color.rgb(13, 30, 21),
                Color.rgb(16, 29, 24)
            )
            Calendar.JUNE, Calendar.JULY, Calendar.AUGUST -> palette(
                "summer", "Лето", "☀",
                Color.rgb(215, 190, 133), Color.rgb(35, 29, 15),
                Color.rgb(29, 27, 20)
            )
            else -> palette(
                "autumn", "Осень", "🍂",
                Color.rgb(207, 151, 119), Color.rgb(35, 21, 14),
                Color.rgb(30, 22, 19)
            )
        }
    }
}
