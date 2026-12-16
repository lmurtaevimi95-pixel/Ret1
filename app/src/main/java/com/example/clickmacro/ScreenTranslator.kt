package com.example.clickmacro

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

// Переводчик экрана: область -> снимок -> распознавание -> перевод -> окно с переводом поверх экрана
class ScreenTranslator(private val service: ClickService) {

    private val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    private var translator: Translator? = null
    private var running = false
    private var paused = false
    private var selecting = false
    private var collapsed = false
    private var token = 0

    private var lastText = ""
    private var lastTranslation = ""
    private var hasText = false

    private var screenW = 0
    private var screenH = 0

    private var resultRoot: FrameLayout? = null
    private var resultText: TextView? = null
    private var panel: LinearLayout? = null
    private var panelLp: WindowManager.LayoutParams? = null
    private var pauseButton: TextView? = null
    private var panelX = 0
    private var panelY = 0
    private var selectionRoot: View? = null

    fun isRunning(): Boolean = running

    private fun dp(v: Int): Int = (v * service.resources.displayMetrics.density).toInt()

    private fun toast(msg: String) {
        Toast.makeText(service, msg, Toast.LENGTH_SHORT).show()
    }

    private fun realSize(): DisplayMetrics {
        val dm = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(dm)
        return dm
    }

    private fun pill(color: Int, radiusDp: Int): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.cornerRadius = dp(radiusDp).toFloat()
        return d
    }

    private fun overlayParams(
        w: Int,
        h: Int,
        touchable: Boolean,
        fullScreen: Boolean
    ): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (fullScreen) flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val lp = WindowManager.LayoutParams(
            w,
            h,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        return lp
    }

    // ---------- Выбор области ----------

    fun beginSelect() {
        if (Build.VERSION.SDK_INT < 30) {
            toast("Переводчику нужен Android 11 или новее")
            return
        }
        selecting = true
        token++
        resultRoot?.visibility = View.INVISIBLE
        panel?.visibility = View.INVISIBLE
        showSelection()
    }

    private fun showSelection() {
        removeSelection()
        val root = FrameLayout(service)
        val sel = SelectionView(service) { l, t, r, b -> onSelected(l, t, r, b) }
        root.addView(sel, FrameLayout.LayoutParams(MATCH, MATCH))

        val hint = TextView(service)
        hint.text = "Проведите пальцем, чтобы выбрать область перевода"
        hint.setTextColor(Color.WHITE)
        hint.textSize = 15f
        hint.setPadding(dp(12), dp(8), dp(12), dp(8))
        hint.background = pill(Color.argb(200, 31, 45, 82), 16)
        val hp = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        hp.topMargin = dp(48)
        root.addView(hint, hp)

        val cancel = TextView(service)
        cancel.text = "✕ Отмена"
        cancel.setTextColor(Color.WHITE)
        cancel.textSize = 16f
        cancel.setPadding(dp(20), dp(10), dp(20), dp(10))
        cancel.background = pill(Color.parseColor("#D64545"), 24)
        cancel.setOnClickListener { cancelSelect() }
        val cp = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        cp.bottomMargin = dp(48)
        root.addView(cancel, cp)

        val lp = overlayParams(MATCH, MATCH, true, true)
        try {
            windowManager.addView(root, lp)
            selectionRoot = root
        } catch (e: Exception) {
            selecting = false
            toast("Не удалось показать выбор области")
        }
    }

    private fun onSelected(l: Int, t: Int, r: Int, b: Int) {
        val c = TranslatorStore.load(service)
        c.hasArea = true
        c.left = l
        c.top = t
        c.right = r
        c.bottom = b
        TranslatorStore.save(service, c)
        removeSelection()
        selecting = false
        start()
    }

    private fun cancelSelect() {
        removeSelection()
        selecting = false
        if (running) {
            panel?.visibility = View.VISIBLE
            if (!paused) {
                token++
                scheduleNext(token, 200)
            }
        }
    }

    private fun removeSelection() {
        val v = selectionRoot
        if (v != null) {
            try {
                windowManager.removeView(v)
            } catch (e: Exception) {
                // уже убрано
            }
        }
        selectionRoot = null
    }

    // ---------- Запуск и остановка ----------

    fun start() {
        if (Build.VERSION.SDK_INT < 30) {
            toast("Переводчику нужен Android 11 или новее")
            return
        }
        val c = TranslatorStore.load(service)
        if (!c.hasArea) {
            beginSelect()
            return
        }
        if (TranslatorStore.SOURCE_CODES[c.source] == TranslatorStore.TARGET_CODES[c.target]) {
            toast("Язык оригинала и язык перевода совпадают")
            return
        }
        running = true
        paused = false
        selecting = false
        token++
        lastText = ""
        lastTranslation = ""
        hasText = false
        addResult(c)
        addPanel()
        val my = token
        prepareTranslator(c) {
            if (running && my == token) {
                token++
                scheduleNext(token, 200)
            }
        }
    }

    fun stop() {
        running = false
        paused = false
        selecting = false
        token++
        handler.removeCallbacksAndMessages(null)
        removeSelection()
        removeResult()
        removePanel()
        translator?.close()
        translator = null
    }

    private fun prepareTranslator(c: TranslatorConfig, onReady: () -> Unit) {
        translator?.close()
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslatorStore.SOURCE_CODES[c.source])
            .setTargetLanguage(TranslatorStore.TARGET_CODES[c.target])
            .build()
        val t = Translation.getClient(options)
        translator = t
        toast("Готовлю перевод…")
        t.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                if (translator === t && running) onReady()
            }
            .addOnFailureListener {
                if (translator === t) {
                    toast("Не удалось скачать языковую модель. Проверьте интернет")
                    stop()
                }
            }
    }

    // Вызывается из настроек, когда сменили язык
    fun languagesChanged() {
        if (!running) return
        val c = TranslatorStore.load(service)
        if (TranslatorStore.SOURCE_CODES[c.source] == TranslatorStore.TARGET_CODES[c.target]) {
            toast("Язык оригинала и язык перевода совпадают")
            return
        }
        token++
        lastText = ""
        lastTranslation = ""
        hasText = false
        resultRoot?.visibility = View.INVISIBLE
        val my = token
        prepareTranslator(c) {
            if (running && my == token) {
                token++
                scheduleNext(token, 200)
            }
        }
    }

    // Вызывается из настроек: применить размер, цвет и прозрачность текста
    fun applyLook() {
        val tv = resultText ?: return
        styleText(tv, TranslatorStore.load(service))
    }

    // ---------- Цикл: снимок -> текст -> перевод ----------

    private fun intervalMs(): Long = TranslatorStore.load(service).interval * 1000L

    private fun scheduleNext(my: Int, delayMs: Long) {
        handler.postDelayed({ cycle(my) }, delayMs)
    }

    private fun cycle(my: Int) {
        if (!running || paused || selecting || my != token) return
        val c = TranslatorStore.load(service)
        val dm = realSize()
        if (dm.widthPixels != screenW || dm.heightPixels != screenH) {
            removeResult()
            addResult(c)
        }
        // прячем перевод (и панель, если она лежит в области), чтобы они не попали в снимок
        resultRoot?.visibility = View.INVISIBLE
        if (panelOverlapsArea(c)) panel?.visibility = View.INVISIBLE
        handler.postDelayed({ capture(my) }, 90)
    }

    private fun restoreWindows() {
        if (selecting) return
        resultRoot?.visibility = if (hasText) View.VISIBLE else View.INVISIBLE
        panel?.visibility = View.VISIBLE
    }

    private fun capture(my: Int) {
        if (!running || paused || selecting || my != token) {
            restoreWindows()
            return
        }
        try {
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        onShot(screenshot, my)
                    }

                    override fun onFailure(errorCode: Int) {
                        restoreWindows()
                        scheduleNext(my, 1500)
                    }
                }
            )
        } catch (e: Exception) {
            restoreWindows()
            scheduleNext(my, 2000)
        }
    }

    private fun onShot(screenshot: AccessibilityService.ScreenshotResult, my: Int) {
        var shot: Bitmap? = null
        try {
            val buffer = screenshot.hardwareBuffer
            val hw = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
            shot = hw?.copy(Bitmap.Config.ARGB_8888, false)
            hw?.recycle()
            buffer.close()
        } catch (e: Exception) {
            shot = null
        }
        restoreWindows()
        if (shot == null || !running || paused || selecting || my != token) {
            shot?.recycle()
            if (my == token) scheduleNext(my, intervalMs())
            return
        }

        val c = TranslatorStore.load(service)
        val w = shot.width
        val h = shot.height
        val x = (w * c.left / 1000).coerceIn(0, w - 2)
        val y = (h * c.top / 1000).coerceIn(0, h - 2)
        val cw = (w * (c.right - c.left) / 1000).coerceIn(2, w - x)
        val ch = (h * (c.bottom - c.top) / 1000).coerceIn(2, h - y)
        val crop = try {
            Bitmap.createBitmap(shot, x, y, cw, ch)
        } catch (e: Exception) {
            null
        }
        shot.recycle()
        if (crop == null) {
            scheduleNext(my, intervalMs())
            return
        }
        recognize(crop, my)
    }

    private fun recognize(crop: Bitmap, my: Int) {
        try {
            recognizer.process(InputImage.fromBitmap(crop, 0))
                .addOnSuccessListener { r ->
                    crop.recycle()
                    onText(r.text.trim(), my)
                }
                .addOnFailureListener {
                    crop.recycle()
                    scheduleNext(my, intervalMs())
                }
        } catch (e: Exception) {
            crop.recycle()
            scheduleNext(my, intervalMs())
        }
    }

    private fun onText(text: String, my: Int) {
        if (!running || paused || selecting || my != token) return
        if (text.isEmpty()) {
            lastText = ""
            lastTranslation = ""
            showText("")
            scheduleNext(my, intervalMs())
            return
        }
        if (text == lastText) {
            // оригинал тот же: перевод уже есть
            showText(lastTranslation)
            scheduleNext(my, intervalMs())
            return
        }
        val t = translator
        if (t == null) {
            scheduleNext(my, intervalMs())
            return
        }
        t.translate(text)
            .addOnSuccessListener { out ->
                if (running && !paused && !selecting && my == token) {
                    lastText = text
                    lastTranslation = out
                    showText(out)
                }
                scheduleNext(my, intervalMs())
            }
            .addOnFailureListener {
                scheduleNext(my, intervalMs())
            }
    }

    private fun showText(t: String) {
        hasText = t.isNotBlank()
        resultText?.text = t
        resultRoot?.visibility = if (hasText) View.VISIBLE else View.INVISIBLE
    }
        // ---------- Окно с переводом ----------

    private fun styleText(tv: TextView, c: TranslatorConfig) {
        val bg = GradientDrawable()
        bg.setColor(Color.argb(c.bgAlpha * 255 / 100, 0, 0, 0))
        bg.cornerRadius = dp(6).toFloat()
        tv.background = bg
        val base = TranslatorStore.COLORS[c.textColor]
        tv.setTextColor(
            Color.argb(
                c.textAlpha * 255 / 100,
                Color.red(base),
                Color.green(base),
                Color.blue(base)
            )
        )
        if (Build.VERSION.SDK_INT >= 26) {
            tv.setAutoSizeTextTypeUniformWithConfiguration(8, c.textSize, 1, TypedValue.COMPLEX_UNIT_SP)
        } else {
            tv.textSize = c.textSize.toFloat()
        }
    }

    private fun addResult(c: TranslatorConfig) {
        removeResult()
        val dm = realSize()
        screenW = dm.widthPixels
        screenH = dm.heightPixels
        val left = screenW * c.left / 1000
        val top = screenH * c.top / 1000
        val width = (screenW * (c.right - c.left) / 1000).coerceAtLeast(dp(40))
        val height = (screenH * (c.bottom - c.top) / 1000).coerceAtLeast(dp(24))

        val root = FrameLayout(service)
        val tv = TextView(service)
        tv.gravity = Gravity.CENTER_VERTICAL
        tv.setPadding(dp(6), dp(3), dp(6), dp(3))
        styleText(tv, c)
        root.addView(tv, FrameLayout.LayoutParams(MATCH, MATCH))
        root.visibility = View.INVISIBLE

        val lp = overlayParams(width, height, false, true)
        lp.x = left
        lp.y = top
        try {
            windowManager.addView(root, lp)
            resultRoot = root
            resultText = tv
        } catch (e: Exception) {
            toast("Не удалось показать перевод")
        }
    }

    private fun removeResult() {
        val v = resultRoot
        if (v != null) {
            try {
                windowManager.removeView(v)
            } catch (e: Exception) {
                // уже убрано
            }
        }
        resultRoot = null
        resultText = null
    }

    // ---------- Плавающая панель: ▲ свернуть, ⏸ пауза, ✎ область, ■ стоп ----------

    private fun chip(text: String): TextView {
        val t = TextView(service)
        t.text = text
        t.setTextColor(Color.WHITE)
        t.textSize = 18f
        t.gravity = Gravity.CENTER
        t.setPadding(dp(12), dp(8), dp(12), dp(8))
        return t
    }

    private fun addPanel() {
        removePanel()
        val row = LinearLayout(service)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.background = pill(Color.argb(215, 31, 45, 82), 22)

        val toggle = chip("▲")
        val pause = chip("⏸")
        val edit = chip("✎")
        val stopButton = chip("■")
        row.addView(toggle)
        row.addView(pause)
        row.addView(edit)
        row.addView(stopButton)
        pauseButton = pause
        collapsed = false

        if (panelY == 0) {
            panelX = dp(8)
            panelY = dp(90)
        }
        val lp = overlayParams(WRAP, WRAP, true, false)
        lp.x = panelX
        lp.y = panelY

        val slop = 8 * service.resources.displayMetrics.density
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        row.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    touchX = e.rawX
                    touchY = e.rawY
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - touchX
                    val dy = e.rawY - touchY
                    if (!moved && (Math.abs(dx) > slop || Math.abs(dy) > slop)) moved = true
                    if (moved) {
                        lp.x = startX + dx.toInt()
                        lp.y = startY + dy.toInt()
                        panelX = lp.x
                        panelY = lp.y
                        try {
                            windowManager.updateViewLayout(row, lp)
                        } catch (ex: Exception) {
                            // окно уже убрано
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val x = e.x
                        if (x < toggle.right) {
                            toggleCollapsed(toggle, pause, edit, stopButton, row, lp)
                        } else if (!collapsed) {
                            if (x < pause.right) {
                                togglePause()
                            } else if (x < edit.right) {
                                beginSelect()
                            } else {
                                stop()
                                toast("Перевод остановлен")
                            }
                        }
                    }
                }
            }
            true
        }

        try {
            windowManager.addView(row, lp)
            panel = row
            panelLp = lp
        } catch (e: Exception) {
            toast("Не удалось показать панель переводчика")
        }
    }

    private fun toggleCollapsed(
        toggle: TextView,
        a: View,
        b: View,
        c: View,
        row: View,
        lp: WindowManager.LayoutParams
    ) {
        collapsed = !collapsed
        val vis = if (collapsed) View.GONE else View.VISIBLE
        a.visibility = vis
        b.visibility = vis
        c.visibility = vis
        toggle.text = if (collapsed) "▼" else "▲"
        try {
            windowManager.updateViewLayout(row, lp)
        } catch (e: Exception) {
            // окно уже убрано
        }
    }

    private fun togglePause() {
        paused = !paused
        token++
        pauseButton?.text = if (paused) "▶" else "⏸"
        if (paused) {
            hasText = false
            resultRoot?.visibility = View.INVISIBLE
        } else {
            scheduleNext(token, 100)
        }
    }

    private fun panelOverlapsArea(c: TranslatorConfig): Boolean {
        val p = panel ?: return false
        val lp = panelLp ?: return false
        val area = Rect(
            screenW * c.left / 1000,
            screenH * c.top / 1000,
            screenW * c.right / 1000,
            screenH * c.bottom / 1000
        )
        val pr = Rect(lp.x, lp.y, lp.x + p.width, lp.y + p.height)
        return Rect.intersects(pr, area)
    }

    private fun removePanel() {
        val v = panel
        if (v != null) {
            try {
                windowManager.removeView(v)
            } catch (e: Exception) {
                // уже убрана
            }
        }
        panel = null
        panelLp = null
        pauseButton = null
    }
}
