package com.example.novel

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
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
    private lateinit var characterNameTextView: TextView
    private lateinit var storyTextView: TextView
    private lateinit var choicesContainer: LinearLayout
    private lateinit var viewTapTarget: View

    private lateinit var storyContent: StoryContent
    private var currentScene: Scene? = null
    private var lastChangedStat: String? = null// Змінна для відстеження статусу, який змінився ОСТАННІМ у грі
    private var currentLineIndex = 0// Індекс поточної репліки всередині сцени
    private val playerStats = mutableMapOf<String, Int>()// Система статів (зберігаємо назву стату та кількість балів)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)

        backgroundImageView = findViewById(R.id.imageViewBackground)
        characterNameTextView = findViewById(R.id.textViewCharacterName)
        storyTextView = findViewById(R.id.textViewStoryText)
        choicesContainer = findViewById(R.id.choicesContainer)
        viewTapTarget = findViewById(R.id.viewTapTarget)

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

        viewTapTarget.setOnClickListener {
            advanceDialogue()
        }
        storyTextView.setOnClickListener {
            advanceDialogue()
        }
    }

    private fun displayScene(scene: Scene) {
        currentScene = scene
        currentLineIndex = 0
        choicesContainer.removeAllViews()

        // Зміна фону
        val imageId = resources.getIdentifier(scene.backgroundImageName, "drawable", packageName)
        if (imageId != 0) {
            backgroundImageView.setImageResource(imageId)
        } else {
            backgroundImageView.setImageResource(android.R.color.background_dark)
        }

        if (scene.dialogue.size <= 1 && scene.choices.isNotEmpty()) {
            updateDialogueUI()
            showChoices(scene)
        } else {
            updateDialogueUI()
        }
    }

    // Функція прокручування діалогу всередині однієї сцени
    private fun advanceDialogue() {
        val scene = currentScene ?: return

        // Якщо на екрані ВЖЕ показані кнопки вибору, кліки по екрану не повинні нічого робити
        if (choicesContainer.childCount > 0) return

        if (currentLineIndex < scene.dialogue.size - 1) {
            currentLineIndex++
            if (currentLineIndex == scene.dialogue.size - 1 && scene.choices.isNotEmpty()) {
                updateDialogueUI()
                showChoices(scene)
            } else {
                updateDialogueUI()
            }
        } else {
            // Про всяк випадок, якщо кнопок не було, а текст закінчився (наприклад, фінал)
            if (scene.choices.isEmpty() && choicesContainer.childCount == 0) {
                showChoices(scene)
            }
        }
    }

    // Оновлення тексту та імені на екрані
    private fun updateDialogueUI() {
        val scene = currentScene ?: return
        if (scene.dialogue.isNotEmpty() && currentLineIndex < scene.dialogue.size) {
            val currentLine = scene.dialogue[currentLineIndex]
            characterNameTextView.text = currentLine.characterName
            storyTextView.text = currentLine.text
        }
    }

    // Виведення кнопок вибору на екран
    private fun showChoices(scene: Scene) {
        choicesContainer.removeAllViews()

        // Фінал історії (немає виборів у JSON)
        if (scene.choices.isEmpty()) {
            val backButton = Button(this).apply {
                text = "Повернутися до бібліотеки"
                setOnClickListener { finish() }
            }
            choicesContainer.addView(backButton)
            return
        }

        // Створення динамічних кнопок вибору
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
                    // Нараховуємо стати
                    choice.statChanges?.forEach { (statName, valChange) ->
                        val currentVal = playerStats[statName] ?: 0
                        playerStats[statName] = currentVal + valChange

                        // ЗАПАМ'ЯТОВУЄМО ОСТАННІЙ ЗМІНЕНИЙ СТАТ
                        if (valChange != 0) {
                            lastChangedStat = statName
                        }
                    }

                    navigateToScene(choice.nextSceneId)
                }
            }
            choicesContainer.addView(button)
        }
    }

    private fun navigateToScene(sceneId: String) {
        // Перехоплюємо технічний ID "logic_gate" для комплексного підрахунку статів
        if (sceneId == "logic_gate") {
            val passingScores = storyContent.storySettings.passingScores

            // Відфільтровуємо лише ті стати, які НАБРАЛИ прохідний бал
            val qualifiedStats = playerStats.filter { (statName, score) ->
                val threshold = passingScores[statName] ?: 0
                score >= threshold
            }

            when {
                // КЕЙС 1: Жоден стат не набрав прохідного балу -> Дефолтний стандартний фінал
                qualifiedStats.isEmpty() -> {
                    navigateToScene("scene_end_default")
                }

                // КЕЙС 2: Тільки один стат успішно подолав поріг -> Запускаємо його фінал
                qualifiedStats.size == 1 -> {
                    val winningStat = qualifiedStats.keys.first()
                    navigateToScene("scene_end_$winningStat")
                }

                // КЕЙС 3: Кілька статів набрали прохідний бал
                else -> {
                    // Знаходимо максимальний бал серед тих, хто пройшов поріг
                    val maxScore = qualifiedStats.maxOf { it.value }
                    val leaders = qualifiedStats.filter { it.value == maxScore }

                    if (leaders.size == 1) {
                        // Якщо є один чіткий лідер за балами (наприклад 15 проти 13)
                        val winningStat = leaders.keys.first()
                        navigateToScene("scene_end_$winningStat")
                    } else {
                        // КЕЙС 4: Драматична нічия! Два або більше статів мають однакові максимальні бали (наприклад 13 і 13)
                        if (storyContent.storySettings.hasBalanceEnding) {
                            // Якщо в цій історії передбачена прихована сцена балансу
                            navigateToScene("scene_end_balance")
                        } else {
                            // Якщо сцени балансу немає -> фінал визначається ОСТАННІМ обраним балом
                            // Якщо і останнього вибору не було (раптом що), беремо перший лідируючий стат
                            val finalStat = if (leaders.containsKey(lastChangedStat)) lastChangedStat else leaders.keys.first()
                            navigateToScene("scene_end_$finalStat")
                        }
                    }
                }
            }
            return
        }

        // Звичайний пошук сцени в файлі JSON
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