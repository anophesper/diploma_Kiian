package com.example.novel.save

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import com.example.novel.R
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

/**
 * Типи скидання прогресу.
 * Використовуються у GameActivity та StoryAdapter для визначення обраної дії.
 *
 * - EPISODE — відкат до початку поточної серії
 * - SEASON  — відкат до початку поточного сезону (перша серія)
 * - ALL     — повне видалення збереження
 */
object ResetBottomSheet {
    enum class ResetType { EPISODE, SEASON, ALL }
}