package com.example.novel.save

/**
 * Дані збереження прогресу гравця.
 * Серіалізується в JSON через Gson та зберігається у SharedPreferences.
 * currentSeasonNumber / currentEpisodeNumber — порядкові номери (з 1),
 * потрібні виключно для відображення у кнопці "Продовжити" у головному меню.
 * Маркер завершення: currentSeasonId == "FINISHED" означає,
 * що гравець пройшов усю історію.
 */
data class SaveData(
    val currentSeasonId: String,
    val currentEpisodeId: String,
    val currentSceneId: String,
    val currentSeasonNumber: Int = 0,
    val currentEpisodeNumber: Int = 0,
    val stats: Map<String, Int>,
    val items: List<String>,
    val relationships: Map<String, Int>
)