package com.example.novel

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import java.io.IOException

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val jsonString = loadJsonFromAssets("stories_list.json")

        if (jsonString != null) {
            val gson = Gson()
            val storiesList = gson.fromJson(jsonString, StoriesList::class.java)

            val recyclerView = findViewById<RecyclerView>(R.id.recyclerViewStories)
            recyclerView.layoutManager = LinearLayoutManager(this)

            recyclerView.adapter = StoryAdapter(storiesList.stories) { selectedStory ->
                val intent = Intent(this, GameActivity::class.java)
                intent.putExtra("STORY_ID", selectedStory.id)
                startActivity(intent)
            }
        } else {
            Toast.makeText(this, "Помилка завантаження списку історій", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadJsonFromAssets(fileName: String): String? {
        return try {
            val inputStream = assets.open(fileName)
            val size = inputStream.available()
            val buffer = ByteArray(size)
            inputStream.read(buffer)
            inputStream.close()
            String(buffer, Charsets.UTF_8)
        } catch (ex: IOException) {
            ex.printStackTrace()
            null
        }
    }
}