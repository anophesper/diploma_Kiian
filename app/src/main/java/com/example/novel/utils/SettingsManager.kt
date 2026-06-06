package com.example.novel.utils

import android.content.Context

/**
 * Керує налаштуваннями застосунку, що зберігаються між сесіями (SharedPreferences).
 */
class SettingsManager(context: Context) {

    private val prefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    /** Розмір тексту діалогів у грі */
    var textSize: TextSize
        get() = TextSize.values()
            .find { it.name == prefs.getString("text_size", TextSize.MEDIUM.name) }
            ?: TextSize.MEDIUM
        set(value) { prefs.edit().putString("text_size", value.name).apply() }

    /**
     * Показувати зміни статів та стосунків прямо на кнопках вибору.
     * Наприклад: "+1 Техніка  ♥ +2 Аліса" — другий рядок на кнопці.
     */
    var showStatHints: Boolean
        get() = prefs.getBoolean("show_stat_hints", true)
        set(value) { prefs.edit().putBoolean("show_stat_hints", value).apply() }

    enum class TextSize(val sp: Float, val label: String) {
        SMALL(15f, "Малий"),
        MEDIUM(17f, "Середній"),
        LARGE(19f, "Великий");

        /** Заголовки вікон та назви історій — трохи більші за основний текст */
        val spTitle: Float get() = sp + 2.5f

        /** Другорядний текст: пояснення, прогрес, підказки на кнопках */
        val spSecondary: Float get() = (sp - 2.5f).coerceAtLeast(11f)
    }
}