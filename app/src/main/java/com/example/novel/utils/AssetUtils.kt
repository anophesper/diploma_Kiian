package com.example.novel.utils

import android.content.Context
import java.io.IOException

/**
 * Допоміжний об'єкт для роботи з файлами в папці assets.
 * Використовується для зчитування JSON-файлів історій.
 */
object AssetUtils {
    /**
     * Завантажує текстовий файл з assets та повертає його вміст.
     *
     * @param context Контекст додатка
     * @param fileName Назва файлу в assets
     *
     * @return Текст файлу або null у випадку помилки
     */
    fun loadJsonFromAssets(context: Context, fileName: String): String? {
        return try {
            context.assets.open(fileName).bufferedReader().use {
                it.readText()
            }
        } catch (e: IOException) {
            e.printStackTrace()
            null
        }
    }
}