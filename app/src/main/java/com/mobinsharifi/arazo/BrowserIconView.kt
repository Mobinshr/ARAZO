package com.mobinsharifi.arazo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

internal class BrowserIconView(
    context: Context,
    private val iconName: String,
    initialTint: Int,
    private val iconSizeDp: Float = 22f
) : View(context) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 1.9f
    }
    private var tint: Int = initialTint
    private var filled: Boolean = false

    fun setTint(value: Int) {
        tint = value
        invalidate()
    }

    fun setFilled(value: Boolean) {
        filled = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        if (width <= 0 || height <= 0) {
            canvas.restore()
            return
        }
        val density = resources.displayMetrics.density
        val requestedSizePx = iconSizeDp * density
        val availableSizePx = minOf(width, height) * 0.82f
        val scale = minOf(requestedSizePx, availableSizePx) / 24f
        canvas.scale(scale, scale)
        brush.color = tint
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 1.9f
        val path = Path()
        when (iconName) {
            "back" -> {
                path.moveTo(5f, -8f); path.lineTo(-3f, 0f); path.lineTo(5f, 8f)
                canvas.drawPath(path, brush)
                canvas.drawLine(-3f, 0f, 9f, 0f, brush)
            }
            "forward", "chevron" -> {
                path.moveTo(-5f, -8f); path.lineTo(3f, 0f); path.lineTo(-5f, 8f)
                canvas.drawPath(path, brush)
            }
            "home" -> {
                path.moveTo(-10f, -1f); path.lineTo(0f, -10f); path.lineTo(10f, -1f)
                path.moveTo(-7f, -3f); path.lineTo(-7f, 9f); path.lineTo(7f, 9f)
                path.lineTo(7f, -3f)
                canvas.drawPath(path, brush)
                canvas.drawRect(RectF(-2.5f, 3f, 2.5f, 9f), brush)
            }
            "bookmark" -> {
                path.moveTo(-6.5f, -9f); path.lineTo(6.5f, -9f)
                path.lineTo(6.5f, 9f); path.lineTo(0f, 4f)
                path.lineTo(-6.5f, 9f); path.close()
                if (filled) {
                    brush.style = Paint.Style.FILL
                    canvas.drawPath(path, brush)
                } else canvas.drawPath(path, brush)
            }
            "tabs" -> {
                canvas.drawRoundRect(RectF(-8f, -9f, 8f, 9f), 3f, 3f, brush)
                canvas.drawLine(-4f, -5f, 4f, -5f, brush)
                canvas.drawLine(-4f, -1f, 4f, -1f, brush)
            }
            "update", "refresh" -> {
                canvas.drawArc(RectF(-8.5f, -8.5f, 8.5f, 8.5f), -48f, 285f, false, brush)
                path.moveTo(4f, -10f); path.lineTo(9f, -8f); path.lineTo(8f, -3f)
                canvas.drawPath(path, brush)
            }
            "search" -> {
                canvas.drawCircle(-2f, -2f, 6.5f, brush)
                canvas.drawLine(3f, 3f, 9f, 9f, brush)
            }
            "more" -> {
                brush.style = Paint.Style.FILL
                canvas.drawCircle(-4.5f, -4.5f, 2.2f, brush)
                canvas.drawCircle(4.5f, -4.5f, 2.2f, brush)
                canvas.drawCircle(-4.5f, 4.5f, 2.2f, brush)
                canvas.drawCircle(4.5f, 4.5f, 2.2f, brush)
            }
            "plus" -> {
                canvas.drawLine(0f, -8f, 0f, 8f, brush)
                canvas.drawLine(-8f, 0f, 8f, 0f, brush)
            }
            "history" -> {
                canvas.drawCircle(0f, 0f, 8.5f, brush)
                canvas.drawLine(0f, 0f, 0f, -5f, brush)
                canvas.drawLine(0f, 0f, 5f, 3f, brush)
                path.moveTo(-9f, -8f); path.lineTo(-9f, -3f); path.lineTo(-4f, -3f)
                canvas.drawPath(path, brush)
            }
            "desktop" -> {
                canvas.drawRoundRect(RectF(-10f, -8f, 10f, 5f), 2f, 2f, brush)
                canvas.drawLine(0f, 5f, 0f, 9f, brush)
                canvas.drawLine(-5f, 9f, 5f, 9f, brush)
            }
            "clear" -> {
                canvas.drawRoundRect(RectF(-6f, -5f, 6f, 9f), 1.5f, 1.5f, brush)
                canvas.drawLine(-9f, -8f, 9f, -8f, brush)
                canvas.drawLine(-3f, -10f, 3f, -10f, brush)
                canvas.drawLine(-2f, -2f, -2f, 5f, brush)
                canvas.drawLine(2f, -2f, 2f, 5f, brush)
            }
            "info" -> {
                canvas.drawCircle(0f, 0f, 9f, brush)
                canvas.drawCircle(0f, -4.5f, 1f, brush)
                canvas.drawLine(0f, -0.5f, 0f, 5f, brush)
            }
            "download" -> {
                canvas.drawLine(0f, -9f, 0f, 4f, brush)
                path.moveTo(-5f, -1f); path.lineTo(0f, 4f); path.lineTo(5f, -1f)
                canvas.drawPath(path, brush)
                canvas.drawLine(-8f, 9f, 8f, 9f, brush)
            }
            "settings" -> {
                canvas.drawCircle(0f, 0f, 7f, brush)
                canvas.drawCircle(0f, 0f, 2.5f, brush)
                for (angle in 0..7) {
                    val radians = Math.toRadians(angle * 45.0)
                    val x1 = kotlin.math.cos(radians).toFloat() * 8f
                    val y1 = kotlin.math.sin(radians).toFloat() * 8f
                    val x2 = kotlin.math.cos(radians).toFloat() * 10f
                    val y2 = kotlin.math.sin(radians).toFloat() * 10f
                    canvas.drawLine(x1, y1, x2, y2, brush)
                }
            }
            "close" -> {
                canvas.drawLine(-7f, -7f, 7f, 7f, brush)
                canvas.drawLine(7f, -7f, -7f, 7f, brush)
            }
            else -> canvas.drawCircle(0f, 0f, 8f, brush)
        }
        canvas.restore()
    }
}
