package com.example.novel.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.example.novel.R
import com.example.novel.data.StoryRepository
import com.example.novel.save.SaveManager
import com.example.novel.utils.IntentKeys
import com.example.novel.utils.SettingsManager

/**
 * Головний екран гри.
 * Відображає список доступних історій.
 * Натискання на картку відкриває діалог з деталями та кнопками дій.
 */
class MainActivity : AppCompatActivity() {
    private lateinit var storyRepository: StoryRepository
    private lateinit var storyAdapter: StoryAdapter
    private lateinit var settingsManager: SettingsManager
    private var storyIdToShow: String? = null

    private val gameLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val returnedStoryId = result.data?.getStringExtra(IntentKeys.STORY_ID)
            if (returnedStoryId != null) { storyIdToShow = returnedStoryId }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        settingsManager = SettingsManager(this)
        storyRepository = StoryRepository(this)
        setupStoriesList()
        setupSettingsButton()
    }

    /**
     * Ініціалізує RecyclerView і завантажує список доступних історій.
     */
    private fun setupStoriesList() {
        val storiesList = storyRepository.loadStoriesList() ?: run {
            Toast.makeText(this, "Помилка завантаження історій", Toast.LENGTH_LONG).show()
            return
        }

        val viewPager = findViewById<ViewPager2>(R.id.viewPagerStories)
        viewPager.orientation = ViewPager2.ORIENTATION_VERTICAL

        storyAdapter = StoryAdapter(
            stories = storiesList.stories,
            saveManager = SaveManager(this),
            settingsManager = settingsManager,
            onStoryClick = { selectedStory ->
                val intent = Intent(this, GameActivity::class.java).apply {
                    putExtra(IntentKeys.STORY_ID, selectedStory.id)
                }
                gameLauncher.launch(intent)
            }
        )

        viewPager.adapter = storyAdapter
        viewPager.offscreenPageLimit = 2

        val recyclerView = viewPager.getChildAt(0) as RecyclerView
        recyclerView.clipToPadding = false
        recyclerView.clipChildren = false
        recyclerView.overScrollMode = RecyclerView.OVER_SCROLL_NEVER

        viewPager.setPageTransformer { page, position ->
            val cardView = page as? androidx.cardview.widget.CardView ?: page
            val absPos = Math.abs(position)
            val scale = 1f - absPos * 0.08f
            page.scaleX = scale
            page.scaleY = scale
            page.alpha = 1f - absPos * 0.4f
            val baseTranslationY = -page.height * 0.9f * position

            if (position < 0) {
                val topGap = 25f * page.context.resources.displayMetrics.density
                page.translationY = baseTranslationY + (topGap * absPos)
                cardView.elevation = (1f - absPos) * 4f
            } else if (position > 0) {
                val bottomGap = 25f * page.context.resources.displayMetrics.density
                page.translationY = baseTranslationY - (bottomGap * absPos)
                cardView.elevation = (1f - absPos) * 4f
            } else {
                page.translationY = 0f
                cardView.elevation = 12f
            }
        }
    }

    /**
     * Підключає кнопку ⚙ до відкриття діалогу налаштувань.
     */
    private fun setupSettingsButton() {
        findViewById<Button>(R.id.buttonSettings).setOnClickListener {
            showSettingsDialog()
        }
    }

    /**
     * Діалог налаштувань.
     * - Розмір тексту (RadioGroup): SMALL / MEDIUM / LARGE
     * - Підказки статів на виборах (Switch): показує зміни статів/стосунків на кнопках вибору
     *
     * Зміни буферизуються — зберігаються лише при натисканні "Зберегти".
     * Тап за межами діалогу закриває без збереження.
     */
    @SuppressLint("NotifyDataSetChanged")
    private fun showSettingsDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_settings, null)
        val dialog = AlertDialog.Builder(this).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.setCanceledOnTouchOutside(true)

        // Відображаємо сам діалог у поточному розмірі тексту (три рівні)
        val ts = settingsManager.textSize
        dialogView.findViewById<TextView>(R.id.textViewSettingsTitle).textSize    = ts.spTitle
        dialogView.findViewById<TextView>(R.id.textViewTextSizeLabel).textSize    = ts.spSecondary
        dialogView.findViewById<TextView>(R.id.textViewStatHintsLabel).textSize   = ts.sp
        dialogView.findViewById<TextView>(R.id.textViewHintsExplanation).textSize = ts.spSecondary
        dialogView.findViewById<Button>(R.id.buttonCloseSettings).textSize        = ts.sp
        listOf(R.id.radioTextSmall, R.id.radioTextMedium, R.id.radioTextLarge).forEach {
            dialogView.findViewById<RadioButton>(it).textSize = ts.sp
        }

        // Буферизуємо зміни — до settingsManager не пишемо поки не натиснуто "Зберегти"
        var pendingTextSize      = settingsManager.textSize
        var pendingShowStatHints = settingsManager.showStatHints

        val radioGroup = dialogView.findViewById<RadioGroup>(R.id.radioGroupTextSize)
        radioGroup.check(
            when (settingsManager.textSize) {
                SettingsManager.TextSize.SMALL  -> R.id.radioTextSmall
                SettingsManager.TextSize.MEDIUM -> R.id.radioTextMedium
                SettingsManager.TextSize.LARGE  -> R.id.radioTextLarge
            }
        )
        radioGroup.setOnCheckedChangeListener { _, checkedId ->
            pendingTextSize = when (checkedId) {
                R.id.radioTextSmall -> SettingsManager.TextSize.SMALL
                R.id.radioTextLarge -> SettingsManager.TextSize.LARGE
                else                -> SettingsManager.TextSize.MEDIUM
            }
        }

        dialogView.findViewById<SwitchCompat>(R.id.switchShowStatHints).apply {
            isChecked = settingsManager.showStatHints
            setOnCheckedChangeListener { _, checked -> pendingShowStatHints = checked }
        }

        // "Зберегти" — фіксуємо зміни і оновлюємо список
        dialogView.findViewById<Button>(R.id.buttonCloseSettings).setOnClickListener {
            settingsManager.textSize      = pendingTextSize
            settingsManager.showStatHints = pendingShowStatHints
            if (::storyAdapter.isInitialized) storyAdapter.notifyDataSetChanged()
            dialog.dismiss()
        }

        dialog.show()
    }

    /**
     * Оновлює список після повернення з GameActivity,
     * щоб відобразити актуальний стан кнопки (Читати / Продовжити / Завершено).
     */
    @SuppressLint("NotifyDataSetChanged")
    override fun onResume() {
        super.onResume()
        if (::storyAdapter.isInitialized) {
            storyAdapter.notifyDataSetChanged()
            val storyId = storyIdToShow
            if (storyId != null) {
                storyIdToShow = null
                val targetStory = storyRepository.loadStoriesList()?.stories?.find { it.id == storyId }
                if (targetStory != null) storyAdapter.showStoryDetailDialog(this, targetStory)
            } else {
                storyAdapter.dismissOpenDialog()
            }
        }
    }
}