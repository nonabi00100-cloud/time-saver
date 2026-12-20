package com.timesaver.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.PI
import kotlin.math.sin

private class SeasonParticleRenderer(
    private val palette: SeasonTheme.Palette,
    private val density: Float
) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val startTime = SystemClock.uptimeMillis()
    private val particles = List(58) { index ->
        Particle(
            x = ((index * 0.61803398875) % 1.0).toFloat(),
            y = ((index * 0.7548776662 + 0.13) % 1.0).toFloat(),
            size = (1.3f + ((index * 17) % 9) * 0.34f) * density,
            speed = 0.65f + ((index * 11) % 13) / 10f,
            phase = index * 1.71f
        )
    }

    private data class Particle(
        val x: Float,
        val y: Float,
        val size: Float,
        val speed: Float,
        val phase: Float
    )

    fun draw(canvas: Canvas, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val time = (SystemClock.uptimeMillis() - startTime) / 1000f
        when (palette.season) {
            "winter" -> drawSnow(canvas, width.toFloat(), height.toFloat(), time)
            "spring" -> drawPetals(canvas, width.toFloat(), height.toFloat(), time)
            "summer" -> drawSunDust(canvas, width.toFloat(), height.toFloat(), time)
            else -> drawLeaves(canvas, width.toFloat(), height.toFloat(), time)
        }
    }

    private fun drawSnow(canvas: Canvas, w: Float, h: Float, time: Float) {
        particles.forEachIndexed { index, item ->
            val y = ((item.y * (h + 24f) + time * (38f + item.speed * 24f) * density) % (h + 24f)) - 12f
            val drift = sin(time * (0.65f + item.speed * 0.13f) + item.phase) * (7f + item.size * 0.9f) * density
            val x = item.x * w + drift
            val alpha = (90 + (sin(time * 1.3f + item.phase) * 35f).toInt()).coerceIn(48, 150)
            paint.color = Color.argb(alpha, 226, 241, 255)
            paint.style = Paint.Style.FILL
            canvas.drawCircle(x, y, item.size * if (index % 7 == 0) 1.35f else 0.72f, paint)
        }
    }

    private fun drawPetals(canvas: Canvas, w: Float, h: Float, time: Float) {
        val colors = intArrayOf(
            Color.rgb(245, 180, 191),
            Color.rgb(238, 210, 165),
            Color.rgb(174, 218, 174)
        )
        particles.forEachIndexed { index, item ->
            val y = ((item.y * (h + 24f) + time * (16f + item.speed * 13f) * density) % (h + 24f)) - 12f
            val x = item.x * w + sin(time * 0.8f + item.phase) * (9f + item.size * 0.7f) * density
            paint.color = colors[index % colors.size]
            paint.alpha = 85 + (index % 5) * 12
            paint.style = Paint.Style.FILL
            canvas.save()
            canvas.rotate(sin(time * 0.9f + item.phase) * 55f, x, y)
            canvas.drawOval(RectF(x - item.size * 1.5f, y - item.size * 0.65f, x + item.size * 1.5f, y + item.size * 0.65f), paint)
            canvas.restore()
        }
    }

    private fun drawSunDust(canvas: Canvas, w: Float, h: Float, time: Float) {
        val sunX = w * 0.88f
        val sunY = h * 0.13f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f
        paint.color = Color.argb(28, 255, 220, 137)
        canvas.drawCircle(sunX, sunY, (24f + sin(time * 0.5f) * 2f) * density, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(20, 255, 220, 137)
        canvas.drawCircle(sunX, sunY, 17f * density, paint)

        particles.forEachIndexed { index, item ->
            val y = ((item.y * (h + 18f) - time * (8f + item.speed * 7f) * density) % (h + 18f) + (h + 18f)) % (h + 18f) - 9f
            val x = item.x * w + sin(time * 0.45f + item.phase) * 8f * density
            val alpha = (50 + (sin(time + item.phase) * 25f).toInt()).coerceIn(20, 85)
            paint.color = Color.argb(alpha, 255, 225, 160)
            canvas.drawCircle(x, y, item.size * 0.65f, paint)
        }
    }

    private fun drawLeaves(canvas: Canvas, w: Float, h: Float, time: Float) {
        val colors = intArrayOf(
            Color.rgb(224, 139, 83),
            Color.rgb(198, 104, 65),
            Color.rgb(225, 177, 91)
        )
        particles.forEachIndexed { index, item ->
            val y = ((item.y * (h + 26f) + time * (20f + item.speed * 13f) * density) % (h + 26f)) - 13f
            val x = item.x * w + sin(time * 0.75f + item.phase) * (10f + item.size * 0.7f) * density
            paint.color = colors[index % colors.size]
            paint.alpha = 78 + (index % 5) * 12
            paint.style = Paint.Style.FILL
            canvas.save()
            canvas.rotate(sin(time * 0.72f + item.phase) * 65f, x, y)
            canvas.drawOval(RectF(x - item.size * 1.45f, y - item.size * 0.8f, x + item.size * 1.45f, y + item.size * 0.8f), paint)
            paint.color = Color.argb(95, 88, 52, 31)
            paint.strokeWidth = 0.8f
            paint.style = Paint.Style.STROKE
            canvas.drawLine(x - item.size, y, x + item.size, y, paint)
            canvas.restore()
        }
    }
}

class SeasonalEffectsScrollView(
    context: Context,
    private val palette: SeasonTheme.Palette
) : ScrollView(context) {
    private val renderer = SeasonParticleRenderer(palette, resources.displayMetrics.density)

    init {
        setWillNotDraw(false)
        background = null
        isVerticalScrollBarEnabled = true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(palette.background)
        renderer.draw(canvas, width, height)
        super.onDraw(canvas)
        postInvalidateDelayed(34L)
    }
}

class SeasonalEffectsLinearLayout(
    context: Context,
    private val palette: SeasonTheme.Palette
) : LinearLayout(context) {
    private val renderer = SeasonParticleRenderer(palette, resources.displayMetrics.density)

    init {
        setWillNotDraw(false)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        renderer.draw(canvas, width, height)
        postInvalidateDelayed(34L)
    }
}


/** Transparent, non-interactive particles layer used above the Android launcher. */
class SeasonalParticlesView(
    context: Context,
    palette: SeasonTheme.Palette
) : View(context) {
    private val renderer = SeasonParticleRenderer(palette, resources.displayMetrics.density)

    init {
        setWillNotDraw(false)
        isClickable = false
        isFocusable = false
        setBackgroundColor(Color.TRANSPARENT)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        renderer.draw(canvas, width, height)
        postInvalidateDelayed(34L)
    }
}
