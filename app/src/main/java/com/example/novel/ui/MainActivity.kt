package com.example.novel.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.example.novel.R
import com.example.novel.data.StoryRepository
import com.example.novel.save.SaveManager
import com.example.novel.utils.IntentKeys
import kotlin.math.abs

/**
 * Головний екран гри.
 * Відображає список доступних історій.
 * Натискання на картку відкриває діалог з деталями та кнопками дій.
 */
class MainActivity : AppCompatActivity() {
    private lateinit var storyRepository: StoryRepository
    private lateinit var storyAdapter: StoryAdapter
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
        storyRepository = StoryRepository(this)
        setupStoriesList()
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