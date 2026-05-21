package com.example.novel

data class Story(
    val id: String,
    val title: String,
    val description: String,
    val coverImageName: String
)

// Список історій
data class StoriesList(val stories: List<Story>)

// Опис однієї репліки в грі
data class DialogueLine(val characterName: String, val text: String)

// Клас для зберігання інформації про динамічне розгалуження
data class ConditionalRoute(
    val defaultSceneId: String,
    val balanceSceneId: String?,
    val prefix: String
)

// Варіант вибору в грі
data class Choice(
    val text: String,
    val nextSceneId: String,
    val statChanges: Map<String, Int>? = null,
    val conditionalRoutes: ConditionalRoute? = null // Поле для перевірки статів
)

// Одна сцена (екран) гри
data class Scene(
    val id: String,
    val backgroundImageName: String,
    val dialogue: List<DialogueLine>,
    val choices: List<Choice>
)

data class StorySettings(
    val passingScores: Map<String, Int>,
    val hasBalanceEnding: Boolean // Чи передбачений в історії прихований фінал
)

// поки треба подумати
data class StoryContent(
    val storySettings: StorySettings, // Додали налаштування порогів
    val scenes: List<Scene>
)