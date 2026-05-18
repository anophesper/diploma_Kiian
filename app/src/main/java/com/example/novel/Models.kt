package com.example.novel

data class Story(
    val id: String,
    val title: String,
    val description: String,
    val coverImageName: String
)

// Список історій
data class StoriesList(
    val stories: List<Story>
)

// Опис однієї репліки в грі
data class DialogueLine(
    val characterName: String,
    val text: String
)

// Варіант вибору в грі
data class Choice(
    val text: String,
    val nextSceneId: String,
    val statChanges: Map<String, Int>? = null
)

// Одна сцена (екран) гри
data class Scene(
    val id: String,
    val text: String,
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