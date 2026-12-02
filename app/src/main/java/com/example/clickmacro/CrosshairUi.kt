package com.example.clickmacro

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

// Раздел «Прицел»: вид, цвет, размер, толщина, видимость, положение. Изменения видны сразу.
class CrosshairUi(private val activity: Activity) {

    private val accent = Color.parseColor("#6EA8FF")
    private val muted = Color.parseColor("#8E9BB8")

    private fun dp(v: Int): Int = (v * activity.resources.displayMetrics.density).toInt()

    private fun toast(msg: String) {
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
    }

    private fun save(c: CrosshairConfig) {
        CrosshairStore.save(activity, c)
        ClickService.instance?.refreshCrosshair()
    }

    private fun box(fill: Int, border: Int, radiusDp: Int, borderDp: Int): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(fill)
        d.cornerRadius = dp(radiusDp).toFloat()
        if (borderDp > 0) d.setStroke(dp(borderDp), border)
        return d
    }

    private fun oval(fill: Int, borderDp: Int): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(fill)
        if (borderDp > 0) d.setStroke(dp(borderDp), Color.WHITE)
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

    // Ползунок с подписью. Возвращает функцию, которой можно выставить значение из кода.
    private fun addSlider(
        col: LinearLayout,
        title: String,
        min: Int,
        max: Int,
        value: Int,
        format: (Int) -> String,
        onChange: (Int) -> Unit
    ): (Int) -> Unit {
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

        return { v ->
            bar.progress = v - min
            label.text = "$title: ${format(v)}"
        }
    }

    fun build(): View {
        val c = CrosshairStore.load(activity)

        val col = LinearLayout(activity)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(24))

        val title = TextView(activity)
        title.text = "🎯 Прицел"
        title.setTextColor(Color.WHITE)
        title.textSize = 22f
        title.typeface = Typeface.DEFAULT_BOLD
        col.addView(title)

        val enable = CheckBox(activity)
        enable.text = "Показывать прицел на экране"
        enable.setTextColor(Color.WHITE)
        enable.isChecked = c.enabled
        enable.setOnCheckedChangeListener { _, checked ->
            c.enabled = checked
            if (checked && ClickService.instance == null) {
                toast("Сначала включите сервис MBmacro в специальных возможностях")
            }
            save(c)
        }
        col.addView(enable)

        // ----- Вид -----
        col.addView(heading("Вид прицела"))
        val names = CrosshairStore.STYLE_NAMES
        val frames = ArrayList<FrameLayout>()
        val previews = ArrayList<CrosshairView>()
        val paintPreviews = {
            for (i in previews.indices) {
                previews[i].setLook(i, dp(2).toFloat(), CrosshairStore.COLORS[c.color])
                frames[i].background =
                    box(Color.parseColor("#0F1830"), accent, 14, if (i == c.style) 2 else 0)
            }
        }

        val styleRow = LinearLayout(activity)
        styleRow.orientation = LinearLayout.HORIZONTAL
        for (i in names.indices) {
            val cell = LinearLayout(activity)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER_HORIZONTAL

            val frame = FrameLayout(activity)
            val pv = CrosshairView(activity)
            frame.addView(pv, FrameLayout.LayoutParams(dp(64), dp(64)))
            frame.setOnClickListener {
                c.style = i
                paintPreviews()
                save(c)
            }
            frames.add(frame)
            previews.add(pv)
            cell.addView(frame, LinearLayout.LayoutParams(dp(64), dp(64)))

            val label = TextView(activity)
            label.text = names[i]
            label.setTextColor(muted)
            label.textSize = 10f
            label.gravity = Gravity.CENTER
            label.maxLines = 2
            cell.addView(label, LinearLayout.LayoutParams(dp(72), WRAP))

            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.setMargins(dp(4), dp(8), dp(4), 0)
            styleRow.addView(cell, lp)
        }
        val styleScroll = HorizontalScrollView(activity)
        styleScroll.addView(styleRow)
        col.addView(styleScroll)

        // ----- Цвет -----
        col.addView(heading("Цвет"))
        val dots = ArrayList<View>()
        val paintDots = {
            for (i in dots.indices) {
                dots[i].background = oval(CrosshairStore.COLORS[i], if (i == c.color) 3 else 0)
            }
        }
        val colorRow = LinearLayout(activity)
        colorRow.orientation = LinearLayout.HORIZONTAL
        for (i in CrosshairStore.COLORS.indices) {
            val dot = View(activity)
            dot.setOnClickListener {
                c.color = i
                paintDots()
                paintPreviews()
                save(c)
            }
            dots.add(dot)
            val p = LinearLayout.LayoutParams(dp(36), dp(36))
            p.setMargins(dp(4), dp(8), dp(8), 0)
            colorRow.addView(dot, p)
        }
        col.addView(colorRow)

        paintPreviews()
        paintDots()

        // ----- Размер, толщина, видимость -----
        col.addView(heading("Внешний вид"))
        addSlider(col, "Размер", 16, 160, c.size, { "$it dp" }) { v ->
            c.size = v
            save(c)
        }
        addSlider(col, "Толщина линий", 1, 8, c.thickness, { "$it dp" }) { v ->
            c.thickness = v
            save(c)
        }
        addSlider(col, "Видимость", 10, 100, c.alpha, { "$it%" }) { v ->
            c.alpha = v
            save(c)
        }

        // ----- Положение -----
        col.addView(heading("Положение центра прицела"))
        val setX = addSlider(col, "По горизонтали", 0, 1000, c.posX, { "${it / 10.0}%" }) { v ->
            c.posX = v
            save(c)
        }
        val setY = addSlider(col, "По вертикали", 0, 1000, c.posY, { "${it / 10.0}%" }) { v ->
            c.posY = v
            save(c)
        }

        val nudgeLabel = TextView(activity)
        nudgeLabel.text = "Точная подстройка (шаг 0.1%):"
        nudgeLabel.setTextColor(muted)
        nudgeLabel.setPadding(0, dp(12), 0, 0)
        col.addView(nudgeLabel)

        fun nudgeButton(text: String, onClick: () -> Unit): Button {
            val b = Button(activity)
            b.text = text
            b.setOnClickListener { onClick() }
            return b
        }

        val nudge = LinearLayout(activity)
        nudge.orientation = LinearLayout.HORIZONTAL
        val nudgeParams = { LinearLayout.LayoutParams(0, WRAP, 1f) }
        nudge.addView(nudgeButton("◀") {
            c.posX = (c.posX - 1).coerceIn(0, 1000)
            setX(c.posX)
            save(c)
        }, nudgeParams())
        nudge.addView(nudgeButton("▶") {
            c.posX = (c.posX + 1).coerceIn(0, 1000)
            setX(c.posX)
            save(c)
        }, nudgeParams())
        nudge.addView(nudgeButton("▲") {
            c.posY = (c.posY - 1).coerceIn(0, 1000)
            setY(c.posY)
            save(c)
        }, nudgeParams())
        nudge.addView(nudgeButton("▼") {
            c.posY = (c.posY + 1).coerceIn(0, 1000)
            setY(c.posY)
            save(c)
        }, nudgeParams())
        nudge.addView(nudgeButton("●") {
            c.posX = 500
            c.posY = 500
            setX(500)
            setY(500)
            save(c)
        }, nudgeParams())
        col.addView(nudge)

        val hint = TextView(activity)
        hint.text = "Прицел рисуется поверх любых приложений и не перехватывает касания: " +
            "нажимать можно сквозь него. «●» ставит прицел в центр экрана."
        hint.setTextColor(muted)
        hint.textSize = 13f
        hint.setPadding(0, dp(16), 0, 0)
        col.addView(hint)

        val sv = ScrollView(activity)
        sv.addView(col)
        return sv
    }
}
