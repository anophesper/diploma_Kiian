package com.example.novel.save

/**
 * Дані збереження поточного проходження серії.
 * Використовується для автозбереження прогресу.
 */
data class SaveData(
    /** ID поточної сцени */
    val currentSceneId: String,

    /** Поточні значення статів */
    val stats: Map<String, Int>,

    /** Поточні предмети */
    val items: List<String>,

    /** Поточні стосунки */
    val relationships: Map<String, Int>
)