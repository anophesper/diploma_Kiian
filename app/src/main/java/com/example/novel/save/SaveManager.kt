package com.example.novel.save

import android.content.Context
import com.google.gson.Gson

/**
 * Менеджер збереження та завантаження прогресу гри.
 */
class SaveManager(context: Context) {

    private val sharedPreferences =
        context.getSharedPreferences("game_saves", Context.MODE_PRIVATE)

    private val gson = Gson()

    /**
     * Зберігає прогрес конкретної історії.
     */
    fun saveGame(storyId: String, saveData: SaveData) {
        val json = gson.toJson(saveData)

        sharedPreferences.edit()
            .putString("save_$storyId", json)
            .apply()
    }

    /**
     * Завантажує прогрес історії.
     */
    fun loadGame(storyId: String): SaveData? {
        val json = sharedPreferences.getString("save_$storyId", null)
            ?: return null

        return gson.fromJson(json, SaveData::class.java)
    }

    /**
     * Видаляє збереження історії.
     */
    fun clearSave(storyId: String) {
        sharedPreferences.edit()
            .remove("save_$storyId")
            .apply()
    }

    /**
     * Перевіряє чи існує збереження.
     */
    fun hasSave(storyId: String): Boolean {
        return sharedPreferences.contains("save_$storyId")
    }
}