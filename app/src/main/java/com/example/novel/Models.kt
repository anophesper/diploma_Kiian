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

// Варіант вибору в грі
data class Choice(
    val text: String,
    val nextSceneId: String
)

// Одна сцена (екран) гри
data class Scene(
    val id: String,
    val text: String,
    val backgroundImageName: String,
    val choices: List<Choice>
)

// Повна структура однієї історії
data class StoryContent(
    val scenes: List<Scene>
)