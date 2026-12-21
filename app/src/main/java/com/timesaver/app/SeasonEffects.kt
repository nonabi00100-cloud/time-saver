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
    private val particles = List(34) { index ->
        Particle(
            x = ((index * 0.61803398875) % 1.0).toFloat(),
            y = ((index * 0.7548776662 + 0.13) % 1.0).toFloat(),
            size = (0.9f + ((index * 17) % 7) * 0.22f) * density,
            speed = 0.45f + ((index * 11) % 11) / 12f,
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

    fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        decorateDesktop: Boolean = false
    ) {
        if (width <= 0 || height <= 0) return
        val time = (SystemClock.uptimeMillis() - startTime) / 1000f
        when (palette.season) {
            "winter" -> {
                drawSnow(canvas, width.toFloat(), height.toFloat(), time)
                if (decorateDesktop) drawWinterDecorations(canvas, width.toFloat(), height.toFloat(), time)
            }
            "spring" -> drawPetals(canvas, width.toFloat(), height.toFloat(), time)
            "summer" -> drawSunDust(canvas, width.toFloat(), height.toFloat(), time)
            else -> drawLeaves(canvas, width.toFloat(), height.toFloat(), time)
        }
    }

    private fun drawSnow(canvas: Canvas, w: Float, h: Float, time: Float) {
        particles.forEachIndexed { index, item ->
            val y = ((item.y * (h + 20f) + time * (28f + item.speed * 16f) * density) % (h + 20f)) - 10f
            val drift = sin(time * (0.48f + item.speed * 0.10f) + item.phase) * (4f + item.size * 0.7f) * density
            val x = item.x * w + drift
            val alpha = (42 + (sin(time * 0.9f + item.phase) * 17f).toInt()).coerceIn(24, 64)
            paint.color = Color.argb(alpha, 231, 242, 250)
            paint.style = Paint.Style.FILL
            canvas.drawCircle(x, y, item.size * if (index % 9 == 0) 1.08f else 0.58f, paint)
        }
    }

    private fun drawWinterDecorations(canvas: Canvas, w: Float, h: Float, time: Float) {
        drawGarland(canvas, w, time)
        drawFlyingSleigh(canvas, w, h, time)
        drawSnowdrifts(canvas, w, h, time)
    }

    private fun drawGarland(canvas: Canvas, w: Float, time: Float) {
        val d = density
        val cord = android.graphics.Path().apply {
            moveTo(0f, 16f * d)
            cubicTo(w * 0.24f, 46f * d, w * 0.76f, 46f * d, w, 16f * d)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.25f * d
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = Color.argb(150, 66, 91, 82)
        canvas.drawPath(cord, paint)

        val bulbs = intArrayOf(
            Color.rgb(214, 118, 112),
            Color.rgb(222, 190, 122),
            Color.rgb(128, 183, 151),
            Color.rgb(133, 170, 197)
        )
        for (index in 0..10) {
            val t = index / 10f
            val x = w * t
            val y = (16f + sin(t * PI).toFloat() * 22f) * d
            val color = bulbs[index % bulbs.size]
            val glow = 0.72f + 0.28f * ((sin(time * 1.15f + index * 1.8f).toFloat() + 1f) / 2f)
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((20 * glow).toInt(), Color.red(color), Color.green(color), Color.blue(color))
            canvas.drawCircle(x, y + 4f * d, 4f * d, paint)
            paint.color = Color.argb((155 * glow).toInt(), Color.red(color), Color.green(color), Color.blue(color))
            canvas.drawCircle(x, y + 4f * d, 1.45f * d, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun drawSnowdrifts(canvas: Canvas, w: Float, h: Float, time: Float) {
        val depth = (4f + sin(time * 0.22f) * 1.5f) * density
        val back = android.graphics.Path().apply {
            moveTo(0f, h - depth * 0.62f)
            cubicTo(w * 0.18f, h - depth * 1.15f, w * 0.36f, h - depth * 0.48f, w * 0.54f, h - depth * 0.88f)
            cubicTo(w * 0.74f, h - depth * 1.18f, w * 0.88f, h - depth * 0.56f, w, h - depth * 0.82f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(22, 225, 238, 249)
        canvas.drawPath(back, paint)

        val front = android.graphics.Path().apply {
            moveTo(0f, h - depth * 0.22f)
            cubicTo(w * 0.20f, h - depth * 0.62f, w * 0.42f, h - depth * 0.24f, w * 0.61f, h - depth * 0.48f)
            cubicTo(w * 0.78f, h - depth * 0.72f, w * 0.90f, h - depth * 0.28f, w, h - depth * 0.42f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        paint.color = Color.argb(32, 242, 248, 253)
        canvas.drawPath(front, paint)
    }

    private fun drawFlyingSleigh(canvas: Canvas, w: Float, h: Float, time: Float) {
        val cycle = 150f
        val duration = 7.5f
        val phase = time % cycle
        if (phase > duration) return
        val progress = phase / duration
        val d = density
        val x = -166f * d + (w + 332f * d) * progress
        val y = h * 0.16f + sin(progress * PI.toFloat() * 2f) * 5f * d

        canvas.save()
        canvas.translate(x, y)
        canvas.scale(d * 0.72f, d * 0.72f)

        val rope = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 190, 133)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(-78f, 18f, -55f, 14f, rope)
        canvas.drawLine(-55f, 14f, -29f, 18f, rope)

        drawReindeer(canvas, -58f, 0f, false)
        drawReindeer(canvas, -29f, -1.5f, false)
        drawReindeer(canvas, 0f, 0f, true)

        val sleighPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        sleighPaint.color = Color.rgb(166, 48, 53)
        val body = android.graphics.Path().apply {
            moveTo(-111f, 13f)
            lineTo(-81f, 13f)
            lineTo(-84f, 23f)
            cubicTo(-89f, 28f, -102f, 28f, -109f, 22f)
            close()
        }
        canvas.drawPath(body, sleighPaint)

        sleighPaint.color = Color.rgb(232, 194, 119)
        sleighPaint.style = Paint.Style.STROKE
        sleighPaint.strokeWidth = 2f
        val runner = android.graphics.Path().apply {
            moveTo(-113f, 25f)
            cubicTo(-106f, 31f, -87f, 31f, -78f, 24f)
            cubicTo(-75f, 20f, -78f, 18f, -81f, 20f)
        }
        canvas.drawPath(runner, sleighPaint)

        sleighPaint.style = Paint.Style.FILL
        sleighPaint.color = Color.rgb(237, 202, 166)
        canvas.drawCircle(-96f, 8f, 4f, sleighPaint)
        sleighPaint.color = Color.rgb(176, 54, 48)
        val hat = android.graphics.Path().apply {
            moveTo(-100f, 6f)
            lineTo(-94f, -1f)
            lineTo(-91f, 7f)
            close()
        }
        canvas.drawPath(hat, sleighPaint)
        sleighPaint.color = Color.rgb(250, 235, 213)
        canvas.drawCircle(-101f, 18f, 4f, sleighPaint)
        canvas.restore()
    }

    private fun drawReindeer(canvas: Canvas, x: Float, y: Float, redNose: Boolean) {
        paint.color = Color.rgb(185, 143, 91)
        paint.style = Paint.Style.FILL
        canvas.drawOval(RectF(x, y + 7f, x + 22f, y + 15f), paint)

        val neck = android.graphics.Path().apply {
            moveTo(x + 15f, y + 10f)
            lineTo(x + 20f, y + 3f)
            lineTo(x + 24f, y + 4f)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawPath(neck, paint)
        paint.style = Paint.Style.FILL
        canvas.drawOval(RectF(x + 20f, y + 1f, x + 28f, y + 7f), paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.7f
        canvas.drawLine(x + 4f, y + 13f, x + 3f, y + 22f, paint)
        canvas.drawLine(x + 9f, y + 14f, x + 10f, y + 22f, paint)
        canvas.drawLine(x + 17f, y + 13f, x + 18f, y + 22f, paint)
        canvas.drawLine(x + 21f, y + 12f, x + 23f, y + 21f, paint)
        canvas.drawLine(x + 1f, y + 9f, x - 3f, y + 6f, paint)

        val antlers = android.graphics.Path().apply {
            moveTo(x + 23f, y + 2f)
            lineTo(x + 22f, y - 4f)
            lineTo(x + 18f, y - 7f)
            moveTo(x + 22f, y - 4f)
            lineTo(x + 25f, y - 8f)
            moveTo(x + 22f, y - 3f)
            lineTo(x + 27f, y - 4f)
        }
        paint.color = Color.rgb(228, 205, 164)
        paint.strokeWidth = 1.5f
        canvas.drawPath(antlers, paint)

        if (redNose) {
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(231, 66, 66)
            canvas.drawCircle(x + 28f, y + 4f, 1.6f, paint)
        }
        paint.style = Paint.Style.FILL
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
            paint.alpha = 46 + (index % 5) * 7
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
        paint.color = Color.argb(18, 255, 220, 137)
        canvas.drawCircle(sunX, sunY, (24f + sin(time * 0.5f) * 2f) * density, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(12, 255, 220, 137)
        canvas.drawCircle(sunX, sunY, 17f * density, paint)

        particles.forEachIndexed { index, item ->
            val y = ((item.y * (h + 18f) - time * (8f + item.speed * 7f) * density) % (h + 18f) + (h + 18f)) % (h + 18f) - 9f
            val x = item.x * w + sin(time * 0.45f + item.phase) * 8f * density
            val alpha = (34 + (sin(time + item.phase) * 14f).toInt()).coerceIn(18, 54)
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
            paint.alpha = 44 + (index % 5) * 7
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
        if (windowVisibility == View.VISIBLE) postInvalidateDelayed(50L)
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
        if (windowVisibility == View.VISIBLE) postInvalidateDelayed(50L)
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
        renderer.draw(canvas, width, height, decorateDesktop = true)
        if (windowVisibility == View.VISIBLE) postInvalidateDelayed(50L)
    }
}
