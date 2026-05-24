package com.example.novel.save

/**
 * Дані збереження поточного проходження серії.
 * Використовується для автозбереження прогресу.
 */
data class SaveData(
    val currentSeasonId: String,
    val currentEpisodeId: String,
    val currentSceneId: String,
    val stats: Map<String, Int>,
    val items: List<String>,
    val relationships: Map<String, Int>
)