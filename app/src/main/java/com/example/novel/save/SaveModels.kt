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
    val relationships: Map<String, Int>,

    /**
     * Знімки стану гравця на початку кожної серії.
     * Ключ: "$seasonId/$episodeId", значення: знімок статів/предметів/стосунків.
     * Використовується для скидання серії або сезону без втрати прогресу попередніх відрізків.
     */
    val episodeSnapshots: Map<String, ProgressSnapshot> = emptyMap()
)

/**
 * Знімок стану гравця на певний момент проходження.
 * Зберігається автоматично перед початком кожної нової серії.
 */
data class ProgressSnapshot(
    val stats: Map<String, Int>,
    val items: List<String>,
    val relationships: Map<String, Int>
)