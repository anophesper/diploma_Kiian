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

/**
 * Екран ігрового процесу візуальної новели.
 * Керує відображенням сцен, діалогами, рендером динамічних кнопок та інтерфейсом гри.
 */
class GameActivity : AppCompatActivity() {

    /** Елементи графічного інтерфейсу (UI) */
    private lateinit var backgroundImageView: ImageView
    private lateinit var leftCharacterImageView: ImageView
    private lateinit var rightCharacterImageView: ImageView
    private lateinit var characterNameTextView: TextView
    private lateinit var storyTextView: TextView
    private lateinit var choicesContainer: LinearLayout
    private lateinit var viewTapTarget: View

    /** Ігрові дані та об'єкти стану */
    private lateinit var storyContent: StoryContent
    private var currentScene: Scene? = null
    private var currentLineIndex = 0
    private val session = PlayerSession()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)

        /** Прив'язка елементів розмітки XML */
        backgroundImageView = findViewById(R.id.imageViewBackground)
        leftCharacterImageView = findViewById(R.id.imageViewLeftCharacter)
        rightCharacterImageView = findViewById(R.id.imageViewRightCharacter)
        characterNameTextView = findViewById(R.id.textViewCharacterName)
        storyTextView = findViewById(R.id.textViewStoryText)
        choicesContainer = findViewById(R.id.choicesContainer)
        viewTapTarget = findViewById(R.id.viewTapTarget)

        /** Отримання ідентифікатора історії та ініціалізація завантаження контенту */
        val storyId = intent.getStringExtra("STORY_ID")
        if (storyId != null) {
            setupStoryGame(storyId)
        } else {
            finish()
        }

        /** Встановлення слухачів для прокручування тексту по тапу на екран */
        viewTapTarget.setOnClickListener { advanceDialogue() }
        storyTextView.setOnClickListener { advanceDialogue() }
    }

    /**
     * Завантажує JSON файл історії з assets та запускає першу сцену
     */
    private fun setupStoryGame(storyId: String) {
        val jsonFileName = "${storyId}.json"
        val jsonString = loadJsonFromAssets(jsonFileName)

        if (jsonString != null) {
            storyContent = Gson().fromJson(jsonString, StoryContent::class.java)
            if (storyContent.scenes.isNotEmpty()) {
                displayScene(storyContent.scenes[0])
            }
        } else {
            Toast.makeText(this, "Файл історії не знайдено!", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    /**
     * Оновлює графічний стан екрану під нову сцену: змінює фон, скидає лічильник рядків
     */
    private fun displayScene(scene: Scene) {
        currentScene = scene
        currentLineIndex = 0
        choicesContainer.removeAllViews()

        /** Безпечне завантаження графічного ресурсу за його текстовим ім'ям з JSON */
        val imageId = resources.getIdentifier(scene.backgroundImageName, "drawable", packageName)
        backgroundImageView.setImageResource(if (imageId != 0) imageId else android.R.color.background_dark)

        /** Особливий кейс: якщо в сцені всього 1 рядок, кнопки вибору з'являються одразу */
        if (scene.dialogue.size <= 1 && scene.choices.isNotEmpty()) {
            updateDialogueUI()
            showChoices(scene)
        } else {
            updateDialogueUI()
        }
    }

    /**
     * Керує кроком прокручування реплік діалогу всередині поточної сцени
     */
    private fun advanceDialogue() {
        val scene = currentScene ?: return
        /** Блокуємо гортання тексту, якщо на екрані вже є активні кнопки вибору */
        if (choicesContainer.childCount > 0) return

        if (currentLineIndex < scene.dialogue.size - 1) {
            currentLineIndex++
            /** Якщо дійшли до останнього рядка тексту — виводимо кнопки дій */
            if (currentLineIndex == scene.dialogue.size - 1 && scene.choices.isNotEmpty()) {
                updateDialogueUI()
                showChoices(scene)
            } else {
                updateDialogueUI()
            }
        } else {
            /** Безпечний виклик завершення, якщо сценарний текст закінчився без вибору (кінцівка гри) */
            if (scene.choices.isEmpty() && choicesContainer.childCount == 0) {
                showChoices(scene)
            }
        }
    }

    /**
     * Оновлює текст інтерфейсу та динамічно керує спрайтами персонажів
     */
    private fun updateDialogueUI() {
        val scene = currentScene ?: return
        if (scene.dialogue.isNotEmpty() && currentLineIndex < scene.dialogue.size) {
            val currentLine = scene.dialogue[currentLineIndex]
            characterNameTextView.text = currentLine.characterName
            storyTextView.text = currentLine.text

            if (currentLine.characterId == null) {
                characterNameTextView.text = "Автор"
                leftCharacterImageView.visibility = View.GONE
                rightCharacterImageView.visibility = View.GONE
                return
            }

            val character = storyContent.storySettings.characters.find { it.id == currentLine.characterId }

            if (character != null) {
                characterNameTextView.text = character.name
                val spriteId = resources.getIdentifier(character.imageName, "drawable", packageName)

                if (character.type == CharacterType.MC) {
                    if (spriteId != 0) rightCharacterImageView.setImageResource(spriteId)
                    rightCharacterImageView.visibility = View.VISIBLE
                    leftCharacterImageView.visibility =
                        View.GONE
                } else {
                    if (spriteId != 0) leftCharacterImageView.setImageResource(spriteId)
                    leftCharacterImageView.visibility = View.VISIBLE
                    rightCharacterImageView.visibility = View.GONE
                }
            } else {
                characterNameTextView.text = currentLine.characterId
                leftCharacterImageView.visibility = View.GONE
                rightCharacterImageView.visibility = View.GONE
            }
        }
    }

    /**
     * Генератор динамічних кнопок вибору з перевіркою валідації умов (статів та інвентарю)
     */
    private fun showChoices(scene: Scene) {
        choicesContainer.removeAllViews()

        /** Якщо масив виборів порожній — це фінальна сцена, створюємо кнопку повернення в меню */
        if (scene.choices.isEmpty()) {
            val backButton = Button(this).apply {
                text = "Повернутися до бібліотеки"
                setOnClickListener { finish() }
            }
            choicesContainer.addView(backButton)
            return
        }

        for (choice in scene.choices) {
            /** Перевірка умови наявності необхідної кількості статів */
            val isStatConditionMet = choice.requiredStatName == null ||
                    session.getStatScore(choice.requiredStatName) >= (choice.requiredStatValue ?: 0)

            /** Перевірка умови наявності сюжетного предмета в сесії */
            val isItemConditionMet = choice.requiredItem == null || session.hasItem(choice.requiredItem)

            val isButtonEnabled = isStatConditionMet && isItemConditionMet

            val button = Button(this).apply {
                /** Динамічне формування тексту кнопки з підказками про заблоковані вимоги */
                var buttonText = choice.text
                if (!isStatConditionMet) buttonText += " [Потрібно: ${choice.requiredStatName} ${choice.requiredStatValue}]"
                if (!isItemConditionMet) buttonText += " [Потрібен предмет: ${choice.requiredItem}]"
                text = buttonText

                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 8, 0, 8) }

                /** Візуальне блокування кнопки (робимо напівпрозорою) */
                isEnabled = isButtonEnabled
                alpha = if (isButtonEnabled) 1.0f else 0.5f

                setOnClickListener {
                    /** Нараховуємо стати через менеджер сесії */
                    choice.statChanges?.let { session.applyStatChanges(it) }

                    /** Нараховуємо бали стосунків з компаньйонами */
                    choice.relationshipChanges?.let { session.applyRelationshipChanges(it) }

                    /** Видаємо предмет гравцю, якщо він прописаний у кнопці */
                    choice.awardItem?.let { session.addItem(it) }

                    /** Визначаємо шлях переходу: за формулою розгалуження або прямим лінійним ID */
                    val targetSceneId = if (choice.conditionalRoutes != null) {
                        val routes = choice.conditionalRoutes

                        if (routes.checkOnly != null) {
                            session.calculateCompanionScene(routes, storyContent.storySettings, routes.checkOnly)
                        } else {
                            session.calculateTargetScene(routes, storyContent.storySettings)
                        }
                    } else {
                        choice.nextSceneId
                    }

                    navigateToScene(targetSceneId)
                }
            }
            choicesContainer.addView(button)
        }
    }

    /**
     * Здійснює пошук сцени за її ідентифікатором у завантаженому списку та перемикає екран
     */
    private fun navigateToScene(sceneId: String) {
        val nextScene = storyContent.scenes.find { it.id == sceneId }
        if (nextScene != null) {
            displayScene(nextScene)
        } else {
            Toast.makeText(this, "Помилка: сцену $sceneId не знайдено", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Допоміжний метод для зчитування сирого тексту з папки Assets програми
     */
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