package com.example.novel.data

/**
 * Опис базової інформації про історію для відображення у головному меню
 */
data class Story(
    val id: String,
    val title: String,
    val description: String,
    val coverImageName: String
)

data class Season(
    val id: String,
    val title: String,
    val episodes: List<Episode>
)

data class Episode(
    val id: String,
    val title: String,
    val scenes: List<Scene>
)

/**
 * Кореневий контейнер для списку історій, що завантажується з головного файлу конфігурації
 */
data class StoriesList(val stories: List<Story>)

/** Типи персонажів у грі */
enum class CharacterType {
    MC,
    COMPANION,
    NPC
}

/** Опис персонажа для конкретної історії */
data class StoryCharacter(
    val id: String,
    val name: String,
    val type: CharacterType,
    val imageName: String
)

/**
 * Представляє один рядок тексту в діалозі гри
 */
data class DialogueLine( val characterId: String?, val characterName: String?, val text: String)

/**
 * Контейнер для налаштувань розгалуження сюжету залежно від накопичених статів.
 * Використовується на кнопках з динамічною перевіркою
 */
data class ConditionalRoute(
    val defaultSceneId: String,
    val balanceSceneId: String?,
    val prefix: String,
    val checkOnly: String? = null
)

/**
 * Представляє кнопку вибору всередині сцени з усіма її механіками:
 * зміна статів, перевірка умов та маніпуляції з предметами
 */
data class Choice(
    val text: String,
    val nextSceneId: String,
    val statChanges: Map<String, Int>? = null,
    val relationshipChanges: Map<String, Int>? = null,
    val conditionalRoutes: ConditionalRoute? = null,

    val requiredStatName: String? = null,
    val requiredStatValue: Int? = null,
    val awardItem: String? = null,
    val requiredItem: String? = null
)

/**
 * Модель сюжетної сцени, яка містить медіа-дані, чергу реплік та варіанти дій
 */
data class Scene(
    val id: String,
    val backgroundImageName: String,
    val dialogue: List<DialogueLine>,
    val choices: List<Choice>
)

/**
 * Глобальні налаштування поточної історії, що задають прохідні пороги для фіналів та проміжних перевірок
 */
data class StorySettings(
    val passingScores: Map<String, Int>,
    val hasBalanceEnding: Boolean,
    val characters: List<StoryCharacter>
)

/**
 * Повний вміст JSON-файлу конкретної історії
 */
data class StoryContent(
    val storySettings: StorySettings,
    val seasons: List<Season>
)

/**
 * Один запис у логу діалогу поточної серії.
 * Містить або репліку персонажа, або зроблений гравцем вибір.
 */
sealed class DialogLogEntry {
    data class Line(val characterName: String, val text: String) : DialogLogEntry()
    data class PlayerChoice(val text: String) : DialogLogEntry()
}