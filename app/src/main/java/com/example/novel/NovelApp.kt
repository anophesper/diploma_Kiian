package com.example.novel

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.novel.utils.MusicManager

/**
 * Application-клас застосунку.
 *
 * Тут (а не в кожній Activity окремо) запускається фонова музика і
 * прив'язується до життєвого циклу всього процесу через ProcessLifecycleOwner:
 * - onStart (застосунок вийшов на передній план, будь-яка Activity) → play()
 * - onStop  (застосунок повністю пішов у фон) → pause()
 *
 * Завдяки цьому жодну з існуючих Activity (MainActivity, GameActivity і т.д.)
 * не потрібно змінювати — музика "сама" стартує і ставиться на пауз.
 *
 * Не забудь зареєструвати цей клас у AndroidManifest.xml:
 * <application android:name=".NovelApp" ... >
 */
class NovelApp : Application() {

    override fun onCreate() {
        super.onCreate()

        MusicManager.init(this)

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                MusicManager.play()
            }

            override fun onStop(owner: LifecycleOwner) {
                MusicManager.pause()
            }
        })
    }
}