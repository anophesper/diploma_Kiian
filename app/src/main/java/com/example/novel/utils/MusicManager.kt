package com.example.novel.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.example.novel.R

/**
 * Синглтон, що керує одним екземпляром MediaPlayer для фонової музики
 * на весь застосунок. Викликається з NovelApp (Application), тож жодна
 * з Activity не повинна напряму звертатись до MediaPlayer.
 *
 * Файл музики має лежати в res/raw/background_music.mp3 (або .ogg) —
 * назва ресурсу (без розширення) підставляється в R.raw.background_music.
 */
object MusicManager {

    private var mediaPlayer: MediaPlayer? = null

    /** Створює і готує плеєр. Безпечно викликати повторно — нічого не зробить, якщо вже ініціалізовано. */
    fun init(context: Context) {
        if (mediaPlayer != null) return

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                val afd = context.resources.openRawResourceFd(R.raw.background_music)
                setDataSource(afd)
                afd.close()
                isLooping = true
                setVolume(0.4f, 0.4f) // комфортна фонова гучність, можна підлаштувати
                prepare()
            }
        } catch (_: Exception) {
            // У тестовому середовищі (Robolectric) MediaPlayer не підтримує реальні ресурси —
            // ігноруємо помилку, щоб тести могли запускатись без фонової музики.
            mediaPlayer = null
        }
    }

    /** Починає або продовжує відтворення (якщо вже грає — нічого не робить). */
    fun play() {
        try {
            mediaPlayer?.let { if (!it.isPlaying) it.start() }
        } catch (_: IllegalStateException) {
            // плеєр міг звільнитись/не підготуватись — ігноруємо, музика не критична для гри
        }
    }

    /** Призупиняє відтворення (позицію зберігає, продовжить з того ж місця). */
    fun pause() {
        try {
            mediaPlayer?.let { if (it.isPlaying) it.pause() }
        } catch (_: IllegalStateException) {
        }
    }

    /** Повністю звільняє ресурси плеєра. Викликати лише при остаточному закритті застосунку, якщо потрібно. */
    fun release() {
        mediaPlayer?.release()
        mediaPlayer = null
    }
}