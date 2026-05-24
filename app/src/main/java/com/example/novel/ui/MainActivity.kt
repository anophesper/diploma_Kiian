package com.example.novel.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.novel.R
import com.example.novel.data.StoryRepository
import com.example.novel.save.SaveManager
import com.example.novel.utils.IntentKeys

/**
 * Головний екран гри.
 * Відображає список доступних історій.
 * Натискання на картку відкриває діалог з деталями та кнопками дій.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var storyRepository: StoryRepository
    private lateinit var storyAdapter: StoryAdapter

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
        val storiesList = storyRepository.loadStoriesList()

        if (storiesList != null) {
            val recyclerView = findViewById<RecyclerView>(R.id.recyclerViewStories)
            recyclerView.layoutManager = LinearLayoutManager(this)
            val saveManager = SaveManager(this)

            storyAdapter = StoryAdapter(
                stories = storiesList.stories,
                saveManager = saveManager,
                onStoryClick = { selectedStory ->
                    val intent = Intent(this, GameActivity::class.java)
                    intent.putExtra(IntentKeys.STORY_ID, selectedStory.id)
                    startActivity(intent)
                }
            )

            recyclerView.adapter = storyAdapter
        } else {
            Toast.makeText(this, "Помилка завантаження історій", Toast.LENGTH_LONG).show()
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
        }
    }
}