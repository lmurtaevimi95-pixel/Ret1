package com.example.clickmacro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

// Рисует один из классических прицелов в квадрате
class CrosshairView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var style = 1
    private var thickPx = 4f
    private var color = 0xFFFF2D2D.toInt()

    fun setLook(style: Int, thickPx: Float, color: Int) {
        this.style = style
        this.thickPx = thickPx
        this.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - thickPx
        if (r <= 0f) return
        val gap = r * 0.3f
        val dotR = maxOf(thickPx * 1.2f, r * 0.1f)

        paint.color = color
        paint.strokeWidth = thickPx
        paint.strokeCap = Paint.Cap.BUTT

        when (style) {
            0 -> dot(canvas, cx, cy, dotR)
            1 -> arms(canvas, cx, cy, 0f, r, true, true, true, true)
            2 -> arms(canvas, cx, cy, gap, r, true, true, true, true)
            3 -> ring(canvas, cx, cy, r)
            4 -> {
                ring(canvas, cx, cy, r)
                dot(canvas, cx, cy, dotR)
            }
            5 -> {
                ring(canvas, cx, cy, r)
                arms(canvas, cx, cy, gap, r, true, true, true, true)
            }
            else -> arms(canvas, cx, cy, gap, r, false, true, true, true)
        }
    }

    private fun dot(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        paint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, radius, paint)
        paint.style = Paint.Style.STROKE
    }

    private fun ring(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        paint.style = Paint.Style.STROKE
        canvas.drawCircle(cx, cy, radius, paint)
    }

    // Четыре луча от расстояния from до to; ненужные можно отключить
    private fun arms(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        from: Float,
        to: Float,
        up: Boolean,
        down: Boolean,
        left: Boolean,
        right: Boolean
    ) {
        paint.style = Paint.Style.STROKE
        if (up) canvas.drawLine(cx, cy - from, cx, cy - to, paint)
        if (down) canvas.drawLine(cx, cy + from, cx, cy + to, paint)
        if (left) canvas.drawLine(cx - from, cy, cx - to, cy, paint)
        if (right) canvas.drawLine(cx + from, cy, cx + to, cy, paint)
    }
}
