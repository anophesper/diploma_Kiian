package com.example.novel.utils

import android.content.Context
import java.io.IOException

/**
 * Утиліта для читання файлів з папки assets.
 */
object AssetUtils {
    /**
     * Відкриває файл з assets та повертає його вміст як рядок.
     *      * Повертає null і виводить стек помилки якщо файл не знайдено.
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