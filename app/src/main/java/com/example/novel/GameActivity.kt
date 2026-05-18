package com.example.novel

import android.os.Bundle
import android.view.LayoutInflater
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.gson.Gson
import java.io.IOException

class GameActivity : AppCompatActivity() {

    private lateinit var backgroundImageView: ImageView
    private lateinit var storyTextView: TextView
    private lateinit var choicesContainer: LinearLayout

    private lateinit var storyContent: StoryContent
    private var currentScene: Scene? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)

        backgroundImageView = findViewById(R.id.imageViewBackground)
        storyTextView = findViewById(R.id.textViewStoryText)
        choicesContainer = findViewById(R.id.choicesContainer)

        val storyId = intent.getStringExtra("STORY_ID")

        if (storyId != null) {
            val jsonFileName = "${storyId}.json"
            val jsonString = loadJsonFromAssets(jsonFileName)

            if (jsonString != null) {
                val gson = Gson()
                storyContent = gson.fromJson(jsonString, StoryContent::class.java)

                if (storyContent.scenes.isNotEmpty()) {
                    displayScene(storyContent.scenes[0])
                }
            } else {
                Toast.makeText(this, "Файл історії не знайдено!", Toast.LENGTH_LONG).show()
                finish()
            }
        } else {
            finish()
        }
    }

    private fun displayScene(scene: Scene) {
        currentScene = scene
        storyTextView.text = scene.text

        // Зміна фону
        val imageId = resources.getIdentifier(scene.backgroundImageName, "drawable", packageName)
        if (imageId != 0) {
            backgroundImageView.setImageResource(imageId)
        } else {
            backgroundImageView.setImageResource(android.R.color.background_dark)
        }

        choicesContainer.removeAllViews()

        if (scene.choices.isEmpty()) {
            val backButton = Button(this).apply {
                text = "Повернутися до бібліотеки"
                setOnClickListener { finish() }
            }
            choicesContainer.addView(backButton)
            return
        }

        for (choice in scene.choices) {
            val button = Button(this).apply {
                text = choice.text
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 8, 0, 8)
                }

                setOnClickListener {
                    navigateToScene(choice.nextSceneId)
                }
            }
            choicesContainer.addView(button)
        }
    }

    // Пошук наступної сцени за її ID
    private fun navigateToScene(sceneId: String) {
        val nextScene = storyContent.scenes.find { it.id == sceneId }
        if (nextScene != null) {
            displayScene(nextScene)
        } else {
            Toast.makeText(this, "Помилка: сцену $sceneId не знайдено", Toast.LENGTH_SHORT).show()
        }
    }

    // Функція для читання з assets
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