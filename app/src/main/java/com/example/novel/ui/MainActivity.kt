package com.example.novel.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.novel.R
import com.example.novel.data.StoryRepository
import com.example.novel.utils.IntentKeys

/**
 * Головний екран гри.
 * Відображає список доступних історій.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var storyRepository: StoryRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        storyRepository = StoryRepository(this)
        setupStoriesList()
    }

    /**
     * Ініціалізує список історій та RecyclerView.
     */
    private fun setupStoriesList() {
        val storiesList = storyRepository.loadStoriesList()

        if (storiesList != null) {
            val recyclerView = findViewById<RecyclerView>(R.id.recyclerViewStories)

            recyclerView.layoutManager = LinearLayoutManager(this)

            recyclerView.adapter =
                StoryAdapter(storiesList.stories) { selectedStory ->
                    val intent = Intent(this, GameActivity::class.java)
                    intent.putExtra(IntentKeys.STORY_ID, selectedStory.id)
                    startActivity(intent)
                }
        } else {
            Toast.makeText(this, "Помилка завантаження історій", Toast.LENGTH_LONG).show()
        }
    }
}