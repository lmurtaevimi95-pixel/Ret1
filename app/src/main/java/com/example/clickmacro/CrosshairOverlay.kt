package com.example.clickmacro

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowManager

// Прицел поверх всех приложений. Касания он не перехватывает.
class CrosshairOverlay(private val service: ClickService) {

    private val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: CrosshairView? = null
    private var params: WindowManager.LayoutParams? = null

    // Показать, обновить или убрать прицел в зависимости от настроек
    fun refresh() {
        val c = CrosshairStore.load(service)
        if (!c.enabled) {
            remove()
            return
        }
        val density = service.resources.displayMetrics.density
        val size = (c.size * density).toInt()
        val dm = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(dm)
        val x = (dm.widthPixels * c.posX / 1000f).toInt() - size / 2
        val y = (dm.heightPixels * c.posY / 1000f).toInt() - size / 2

        var v = view
        var lp = params
        if (v == null || lp == null) {
            v = CrosshairView(service)
            lp = WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= 28) {
                lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            lp.x = x
            lp.y = y
            applyLook(v, c)
            try {
                windowManager.addView(v, lp)
            } catch (e: Exception) {
                return
            }
            view = v
            params = lp
            return
        }

        lp.width = size
        lp.height = size
        lp.x = x
        lp.y = y
        applyLook(v, c)
        try {
            windowManager.updateViewLayout(v, lp)
        } catch (e: Exception) {
            // окно уже убрано
        }
    }

    fun remove() {
        val v = view
        if (v != null) {
            try {
                windowManager.removeView(v)
            } catch (e: Exception) {
                // уже убран
            }
        }
        view = null
        params = null
    }

    private fun applyLook(v: CrosshairView, c: CrosshairConfig) {
        val density = service.resources.displayMetrics.density
        v.setLook(c.style, c.thickness * density, CrosshairStore.COLORS[c.color])
        v.alpha = c.alpha / 100f
    }
}
