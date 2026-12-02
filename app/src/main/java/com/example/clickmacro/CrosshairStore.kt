package com.example.clickmacro

import android.content.Context

// Настройки прицела
// size: dp (16–160), alpha: % (10–100), thickness: dp (1–8)
// posX, posY: положение центра в долях экрана, от 0 до 1000 (шаг 0.1%)
data class CrosshairConfig(
    var enabled: Boolean = false,
    var style: Int = 1,
    var size: Int = 48,
    var alpha: Int = 90,
    var thickness: Int = 2,
    var color: Int = 0,
    var posX: Int = 500,
    var posY: Int = 500
)

object CrosshairStore {
    private const val PREFS = "crosshair"

    val STYLE_NAMES = arrayOf(
        "Точка",
        "Крест",
        "Крест с зазором",
        "Круг",
        "Круг с точкой",
        "Круг с крестом",
        "Т-образный"
    )

    val COLORS = intArrayOf(
        0xFFFF2D2D.toInt(), // красный
        0xFF39E75F.toInt(), // зелёный
        0xFFFFFFFF.toInt(), // белый
        0xFFFFE74C.toInt(), // жёлтый
        0xFF4CE0FF.toInt(), // голубой
        0xFFFF5CF1.toInt()  // розовый
    )

    fun load(ctx: Context): CrosshairConfig {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return CrosshairConfig(
            p.getBoolean("enabled", false),
            p.getInt("style", 1).coerceIn(0, STYLE_NAMES.size - 1),
            p.getInt("size", 48).coerceIn(16, 160),
            p.getInt("alpha", 90).coerceIn(10, 100),
            p.getInt("thickness", 2).coerceIn(1, 8),
            p.getInt("color", 0).coerceIn(0, COLORS.size - 1),
            p.getInt("posX", 500).coerceIn(0, 1000),
            p.getInt("posY", 500).coerceIn(0, 1000)
        )
    }

    fun save(ctx: Context, c: CrosshairConfig) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("enabled", c.enabled)
            .putInt("style", c.style)
            .putInt("size", c.size)
            .putInt("alpha", c.alpha)
            .putInt("thickness", c.thickness)
            .putInt("color", c.color)
            .putInt("posX", c.posX)
            .putInt("posY", c.posY)
            .apply()
    }
}
