package com.example.clickmacro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View

// Во весь экран: палец проводит прямоугольник, это область перевода.
// onDone получает границы в долях экрана (0–1000): слева, сверху, справа, снизу.
class SelectionView(
    context: Context,
    private val onDone: (Int, Int, Int, Int) -> Unit
) : View(context) {

    private val dimPaint = Paint()
    private val fillPaint = Paint()
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = context.resources.displayMetrics.density
    private var x0 = 0f
    private var y0 = 0f
    private var x1 = 0f
    private var y1 = 0f
    private var dragging = false

    init {
        dimPaint.color = Color.argb(110, 0, 0, 0)
        fillPaint.color = Color.argb(60, 110, 168, 255)
        borderPaint.color = Color.rgb(110, 168, 255)
        borderPaint.style = Paint.Style.STROKE
        borderPaint.strokeWidth = 3f * density
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
        if (dragging) {
            val l = minOf(x0, x1)
            val t = minOf(y0, y1)
            val r = maxOf(x0, x1)
            val b = maxOf(y0, y1)
            canvas.drawRect(l, t, r, b, fillPaint)
            canvas.drawRect(l, t, r, b, borderPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = event.x
                y0 = event.y
                x1 = x0
                y1 = y0
                dragging = true
            }
            MotionEvent.ACTION_MOVE -> {
                x1 = event.x
                y1 = event.y
            }
            MotionEvent.ACTION_UP -> {
                x1 = event.x
                y1 = event.y
                dragging = false
                val l = minOf(x0, x1)
                val t = minOf(y0, y1)
                val r = maxOf(x0, x1)
                val b = maxOf(y0, y1)
                // слишком маленькую область не принимаем, можно попробовать ещё раз
                if (r - l >= 40f * density && b - t >= 24f * density && width > 0 && height > 0) {
                    onDone(
                        (l / width * 1000).toInt().coerceIn(0, 1000),
                        (t / height * 1000).toInt().coerceIn(0, 1000),
                        (r / width * 1000).toInt().coerceIn(0, 1000),
                        (b / height * 1000).toInt().coerceIn(0, 1000)
                    )
                }
            }
            MotionEvent.ACTION_CANCEL -> dragging = false
        }
        invalidate()
        return true
    }
}
