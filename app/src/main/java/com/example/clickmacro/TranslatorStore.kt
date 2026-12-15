package com.example.clickmacro

import android.content.Context

// Настройки переводчика
// left/top/right/bottom: область в долях экрана, от 0 до 1000
// textSize: максимум в sp (текст сам уменьшается, чтобы влезть)
// bgAlpha: непрозрачность фона 0–100, textAlpha: непрозрачность текста 20–100
// interval: пауза между обновлениями в секундах
data class TranslatorConfig(
    var hasArea: Boolean = false,
    var left: Int = 0,
    var top: Int = 0,
    var right: Int = 0,
    var bottom: Int = 0,
    var textSize: Int = 18,
    var textColor: Int = 0,
    var bgAlpha: Int = 80,
    var textAlpha: Int = 100,
    var interval: Int = 2,
    var source: Int = 0,
    var target: Int = 0
)

object TranslatorStore {
    private const val PREFS = "translator"

    val SOURCE_NAMES = arrayOf(
        "Английский", "Испанский", "Французский", "Немецкий", "Итальянский",
        "Португальский", "Турецкий", "Индонезийский", "Польский"
    )
    val SOURCE_CODES = arrayOf("en", "es", "fr", "de", "it", "pt", "tr", "id", "pl")

    val TARGET_NAMES = arrayOf("Русский", "Украинский", "Английский")
    val TARGET_CODES = arrayOf("ru", "uk", "en")

    val COLORS = intArrayOf(
        0xFFFFFFFF.toInt(), // белый
        0xFFFFE74C.toInt(), // жёлтый
        0xFF39E75F.toInt(), // зелёный
        0xFF4CE0FF.toInt(), // голубой
        0xFFFFA24C.toInt(), // оранжевый
        0xFF000000.toInt()  // чёрный
    )

    fun load(ctx: Context): TranslatorConfig {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return TranslatorConfig(
            p.getBoolean("hasArea", false),
            p.getInt("left", 0).coerceIn(0, 1000),
            p.getInt("top", 0).coerceIn(0, 1000),
            p.getInt("right", 0).coerceIn(0, 1000),
            p.getInt("bottom", 0).coerceIn(0, 1000),
            p.getInt("textSize", 18).coerceIn(10, 40),
            p.getInt("textColor", 0).coerceIn(0, COLORS.size - 1),
            p.getInt("bgAlpha", 80).coerceIn(0, 100),
            p.getInt("textAlpha", 100).coerceIn(20, 100),
            p.getInt("interval", 2).coerceIn(1, 10),
            p.getInt("source", 0).coerceIn(0, SOURCE_CODES.size - 1),
            p.getInt("target", 0).coerceIn(0, TARGET_CODES.size - 1)
        )
    }

    fun save(ctx: Context, c: TranslatorConfig) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("hasArea", c.hasArea)
            .putInt("left", c.left)
            .putInt("top", c.top)
            .putInt("right", c.right)
            .putInt("bottom", c.bottom)
            .putInt("textSize", c.textSize)
            .putInt("textColor", c.textColor)
            .putInt("bgAlpha", c.bgAlpha)
            .putInt("textAlpha", c.textAlpha)
            .putInt("interval", c.interval)
            .putInt("source", c.source)
            .putInt("target", c.target)
            .apply()
    }
}
