package com.example.novel.data

import android.content.Context
import com.example.novel.utils.AssetUtils
import com.google.gson.Gson

/**
 * Репозиторій для завантаження даних історій.
 * Працює з JSON-файлами в assets.
 */
class StoryRepository(private val context: Context) {
    private val gson = Gson()

    /**
     * Завантажує список доступних історій.
     */
    fun loadStoriesList(): StoriesList? {
        val json = AssetUtils.loadJsonFromAssets(context, "stories_list.json")
        return json?.let { gson.fromJson(it, StoriesList::class.java) }
    }

    /**
     * Завантажує повний вміст конкретної історії.
     */
    fun loadStoryContent(storyId: String): StoryContent? {
        val json = AssetUtils.loadJsonFromAssets(context, "$storyId.json")
        return json?.let { gson.fromJson(it, StoryContent::class.java) }
    }
}