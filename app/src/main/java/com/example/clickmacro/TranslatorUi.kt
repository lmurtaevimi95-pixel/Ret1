package com.example.clickmacro

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

// Раздел «Перевод»: запуск, область, языки, размер и прозрачность текста
class TranslatorUi(private val activity: Activity) {

    private val muted = Color.parseColor("#8E9BB8")

    private fun dp(v: Int): Int = (v * activity.resources.displayMetrics.density).toInt()

    private fun toast(msg: String) {
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
    }

    private fun save(c: TranslatorConfig) {
        TranslatorStore.save(activity, c)
        ClickService.instance?.translator?.applyLook()
    }

    private fun oval(fill: Int, borderDp: Int): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(fill)
        d.setStroke(dp(if (borderDp > 0) borderDp else 1), if (borderDp > 0) Color.WHITE else Color.GRAY)
        return d
    }

    private fun heading(text: String): TextView {
        val t = TextView(activity)
        t.text = text
        t.setTextColor(Color.WHITE)
        t.textSize = 16f
        t.typeface = Typeface.DEFAULT_BOLD
        t.setPadding(0, dp(18), 0, 0)
        return t
    }

    private fun addSlider(
        col: LinearLayout,
        title: String,
        min: Int,
        max: Int,
        value: Int,
        format: (Int) -> String,
        onChange: (Int) -> Unit
    ) {
        val label = TextView(activity)
        label.setTextColor(muted)
        label.text = "$title: ${format(value)}"
        label.setPadding(0, dp(12), 0, 0)
        col.addView(label)

        val bar = SeekBar(activity)
        bar.max = max - min
        bar.progress = value - min
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(b: SeekBar?, progress: Int, fromUser: Boolean) {
                val v = progress + min
                label.text = "$title: ${format(v)}"
                if (fromUser) onChange(v)
            }

            override fun onStartTrackingTouch(b: SeekBar?) {}

            override fun onStopTrackingTouch(b: SeekBar?) {}
        })
        col.addView(bar)
    }

    // Скачать языковые модели заранее (нужен интернет, около 30 МБ на язык)
    private fun downloadModels(c: TranslatorConfig) {
        if (TranslatorStore.SOURCE_CODES[c.source] == TranslatorStore.TARGET_CODES[c.target]) {
            toast("Язык оригинала и язык перевода совпадают")
            return
        }
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslatorStore.SOURCE_CODES[c.source])
            .setTargetLanguage(TranslatorStore.TARGET_CODES[c.target])
            .build()
        val t = Translation.getClient(options)
        toast("Скачиваю языковые модели…")
        t.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                toast("Языковые модели готовы")
                t.close()
            }
            .addOnFailureListener {
                toast("Не удалось скачать. Проверьте интернет")
                t.close()
            }
    }

    fun build(): View {
        val c = TranslatorStore.load(activity)

        val col = LinearLayout(activity)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(24))

        val title = TextView(activity)
        title.text = "🌐 Переводчик экрана"
        title.setTextColor(Color.WHITE)
        title.textSize = 22f
        title.typeface = Typeface.DEFAULT_BOLD
        col.addView(title)

        val status = TextView(activity)
        status.textSize = 14f
        status.setPadding(0, dp(6), 0, 0)
        col.addView(status)

        fun refreshStatus() {
            val on = ClickService.instance?.translator?.isRunning() == true
            status.text = if (on) "● Работает" else "○ Не запущен"
            status.setTextColor(if (on) Color.parseColor("#4CAF50") else muted)
        }
        refreshStatus()

        val info = TextView(activity)
        info.text = "Выберите область экрана: текст в ней переводится и показывается поверх экрана. " +
            "Касания окно перевода не перехватывает. Нужен Android 11 или новее."
        info.setTextColor(muted)
        info.textSize = 13f
        info.setPadding(0, dp(8), 0, dp(4))
        col.addView(info)

        // ----- Запуск -----
        val selectButton = Button(activity)
        selectButton.text = "📐 Выбрать область и запустить"
        selectButton.setOnClickListener {
            val tr = ClickService.instance?.translator
            if (tr == null) {
                toast("Сначала включите сервис MBmacro в специальных возможностях")
            } else if (Build.VERSION.SDK_INT < 30) {
                toast("Нужен Android 11 или новее")
            } else {
                tr.beginSelect()
                activity.moveTaskToBack(true)
            }
        }
        col.addView(selectButton)

        val startButton = Button(activity)
        startButton.text = "▶ Запустить с прежней областью"
        startButton.setOnClickListener {
            val tr = ClickService.instance?.translator
            if (tr == null) {
                toast("Сначала включите сервис MBmacro в специальных возможностях")
            } else if (!TranslatorStore.load(activity).hasArea) {
                toast("Сначала выберите область")
            } else {
                tr.start()
                activity.moveTaskToBack(true)
            }
        }
        col.addView(startButton)

        val stopButton = Button(activity)
        stopButton.text = "■ Остановить перевод"
        stopButton.setOnClickListener {
            ClickService.instance?.translator?.stop()
            refreshStatus()
        }
        col.addView(stopButton)

        // ----- Языки -----
        col.addView(heading("Языки"))
        val sourceButton = Button(activity)
        val targetButton = Button(activity)
        sourceButton.text = "Язык оригинала: ${TranslatorStore.SOURCE_NAMES[c.source]}"
        targetButton.text = "Переводить на: ${TranslatorStore.TARGET_NAMES[c.target]}"
        sourceButton.setOnClickListener {
            AlertDialog.Builder(activity)
                .setTitle("Язык оригинала")
                .setSingleChoiceItems(TranslatorStore.SOURCE_NAMES, c.source) { d, which ->
                    d.dismiss()
                    c.source = which
                    sourceButton.text = "Язык оригинала: ${TranslatorStore.SOURCE_NAMES[which]}"
                    save(c)
                    ClickService.instance?.translator?.languagesChanged()
                }
                .setNegativeButton("Отмена", null)
                .show()
        }
        targetButton.setOnClickListener {
            AlertDialog.Builder(activity)
                .setTitle("Переводить на")
                .setSingleChoiceItems(TranslatorStore.TARGET_NAMES, c.target) { d, which ->
                    d.dismiss()
                    c.target = which
                    targetButton.text = "Переводить на: ${TranslatorStore.TARGET_NAMES[which]}"
                    save(c)
                    ClickService.instance?.translator?.languagesChanged()
                }
                .setNegativeButton("Отмена", null)
                .show()
        }
        col.addView(sourceButton)
        col.addView(targetButton)

        val downloadButton = Button(activity)
        downloadButton.text = "⬇ Скачать языковые модели"
        downloadButton.setOnClickListener { downloadModels(c) }
        col.addView(downloadButton)

        // ----- Вид перевода -----
        col.addView(heading("Вид перевода"))
        addSlider(col, "Размер текста (максимум)", 10, 40, c.textSize, { "$it sp" }) { v ->
            c.textSize = v
            save(c)
        }
        addSlider(col, "Непрозрачность фона", 0, 100, c.bgAlpha, { "$it%" }) { v ->
            c.bgAlpha = v
            save(c)
        }
        addSlider(col, "Непрозрачность текста", 20, 100, c.textAlpha, { "$it%" }) { v ->
            c.textAlpha = v
            save(c)
        }
        addSlider(col, "Обновлять каждые", 1, 10, c.interval, { "$it с" }) { v ->
            c.interval = v
            save(c)
        }

        col.addView(heading("Цвет текста"))
        val dots = ArrayList<View>()
        val paintDots = {
            for (i in dots.indices) {
                dots[i].background = oval(TranslatorStore.COLORS[i], if (i == c.textColor) 3 else 0)
            }
        }
        val colorRow = LinearLayout(activity)
        colorRow.orientation = LinearLayout.HORIZONTAL
        for (i in TranslatorStore.COLORS.indices) {
            val dot = View(activity)
            dot.setOnClickListener {
                c.textColor = i
                paintDots()
                save(c)
            }
            dots.add(dot)
            val p = LinearLayout.LayoutParams(dp(36), dp(36))
            p.setMargins(dp(4), dp(8), dp(8), 0)
            colorRow.addView(dot, p)
        }
        col.addView(colorRow)
        paintDots()

        val hint = TextView(activity)
        hint.text = "Панель поверх экрана: ▲ сворачивает её в одну кнопку (нажмите ещё раз, чтобы развернуть), " +
            "⏸ пауза, ✎ выбрать другую область, ■ остановить. Панель можно перетаскивать. " +
            "Текст распознаётся только на латинице. Чёрный снимок дают защищённые приложения."
        hint.setTextColor(muted)
        hint.textSize = 13f
        hint.setPadding(0, dp(16), 0, 0)
        col.addView(hint)

        val sv = ScrollView(activity)
        sv.addView(col)
        return sv
    }
}
