package com.example.novel.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.novel.R
import com.example.novel.data.CharacterType
import com.example.novel.data.Choice
import com.example.novel.data.PlayerSession
import com.example.novel.data.Scene
import com.example.novel.data.StoryCharacter
import com.example.novel.data.StoryContent
import com.example.novel.data.StoryRepository
import com.example.novel.utils.IntentKeys
import com.example.novel.save.SaveData
import com.example.novel.save.SaveManager

/**
 * Основний екран ігрового процесу візуальної новели.
 * Відповідає за:
 * - відображення сцен
 * - показ діалогів
 * - обробку виборів
 * - перемикання між сюжетними сценами
 */
class GameActivity : AppCompatActivity() {
    /** Фонове зображення сцени */
    private lateinit var backgroundImageView: ImageView
    /** Спрайт персонажа зліва */
    private lateinit var leftCharacterImageView: ImageView
    /** Спрайт персонажа справа */
    private lateinit var rightCharacterImageView: ImageView
    /** Ім'я персонажа */
    private lateinit var characterNameTextView: TextView
    /** Текст діалогу */
    private lateinit var storyTextView: TextView
    /** Контейнер для кнопок вибору */
    private lateinit var choicesContainer: LinearLayout
    /** Область натискання для переходу між репліками */
    private lateinit var viewTapTarget: View
    /** Кнопка виходу в головне меню */
    private lateinit var exitToMenuButton: Button
    /** Репозиторій для завантаження історій */
    private lateinit var storyRepository: StoryRepository
    /** Менеджер збережень */
    private lateinit var saveManager: SaveManager
    /** ID поточної історії */
    private lateinit var currentStoryId: String
    /** Повний вміст поточної історії */
    private lateinit var storyContent: StoryContent
    /** Поточний сезон */
    private var currentSeasonId: String = ""
    /** Поточна серія */
    private var currentEpisodeId: String = ""
    /** Поточна сцена */
    private var currentScene: Scene? = null
    /** Індекс поточної репліки */
    private var currentLineIndex = 0
    /** Поточний стан гравця */
    private val session = PlayerSession()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)
        initializeViews()
        storyRepository = StoryRepository(this)
        saveManager = SaveManager(this)
        loadStory()
        setupClickListeners()
    }

    /**
     * Ініціалізує всі UI-компоненти екрана.
     */
    private fun initializeViews() {
        backgroundImageView = findViewById(R.id.imageViewBackground)
        leftCharacterImageView = findViewById(R.id.imageViewLeftCharacter)
        rightCharacterImageView = findViewById(R.id.imageViewRightCharacter)
        characterNameTextView = findViewById(R.id.textViewCharacterName)
        storyTextView = findViewById(R.id.textViewStoryText)
        choicesContainer = findViewById(R.id.choicesContainer)
        viewTapTarget = findViewById(R.id.viewTapTarget)
        exitToMenuButton = findViewById(R.id.buttonExitToMenu)
    }

    /**
     * Встановлює обробники натискань для переходу між репліками.
     */
    private fun setupClickListeners() {
        viewTapTarget.setOnClickListener { advanceDialogue() }
        storyTextView.setOnClickListener { advanceDialogue() }
        exitToMenuButton.setOnClickListener { finish() }
    }

    /**
     * Завантажує історію на основі переданого STORY_ID.
     */
    private fun loadStory() {
        val storyId = intent.getStringExtra(IntentKeys.STORY_ID)

        if (storyId == null) {
            finish()
            return
        }

        currentStoryId = storyId
        val loadedStory = storyRepository.loadStoryContent(storyId)

        if (loadedStory == null) {
            Toast.makeText(
                this,
                "Не вдалося завантажити історію",
                Toast.LENGTH_LONG
            ).show()

            finish()
            return
        }

        storyContent = loadedStory
        val saveData = saveManager.loadGame(storyId)

        if (saveData != null) {
            currentSeasonId = saveData.currentSeasonId
            currentEpisodeId = saveData.currentEpisodeId
            restoreSavedProgress(saveData)
        } else {
            val firstSeason = storyContent.seasons.firstOrNull()
            val firstEpisode = firstSeason?.episodes?.firstOrNull()
            val firstScene = firstEpisode?.scenes?.firstOrNull()

            if (firstSeason != null && firstEpisode != null && firstScene != null) {
                currentSeasonId = firstSeason.id
                currentEpisodeId = firstEpisode.id
                displayScene(firstScene)
            } else {
                Toast.makeText(this, "Помилка структури історії", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    /**
     * Відображає нову сцену.
     */
    private fun displayScene(scene: Scene) {
        currentScene = scene
        currentLineIndex = 0
        choicesContainer.removeAllViews()

        updateBackground(scene.backgroundImageName)
        updateDialogueUI()

        /** Якщо сцена має лише одну репліку, кнопки вибору показуються одразу */
        if (scene.dialogue.size <= 1 && scene.choices.isNotEmpty()) {
            showChoices(scene)
        }
    }

    /**
     * Оновлює фонове зображення сцени.
     */
    @SuppressLint("DiscouragedApi")
    private fun updateBackground(imageName: String) {
        val imageId = resources.getIdentifier( imageName, "drawable", packageName)

        if (imageId != 0) {
            backgroundImageView.setImageResource(imageId)
        } else {
            backgroundImageView.setImageResource(android.R.color.background_dark)
        }
    }

    /**
     * Переходить до наступної репліки діалогу.
     */
    private fun advanceDialogue() {
        val scene = currentScene ?: return
        /** Блокуємо гортання тексту, якщо на екрані вже є активні кнопки вибору */
        if (choicesContainer.childCount > 0) return

        if (currentLineIndex < scene.dialogue.lastIndex) {
            currentLineIndex++
            updateDialogueUI()

            /** Показуємо вибори після останньої репліки */
            if (currentLineIndex == scene.dialogue.lastIndex  && scene.choices.isNotEmpty()) {
                showChoices(scene)
            }

        } else if (scene.choices.isEmpty()) {
            handleEpisodeEnd()
        }
    }

    private fun handleEpisodeEnd() {
        val currentSeason = storyContent.seasons.find { it.id == currentSeasonId } ?: return
        val currentEpisodeIndex = currentSeason.episodes.indexOfFirst { it.id == currentEpisodeId }

        if (currentEpisodeIndex != -1 && currentEpisodeIndex < currentSeason.episodes.lastIndex) {
            val nextEpisode = currentSeason.episodes[currentEpisodeIndex + 1]
            val firstSceneOfNextEpisode = nextEpisode.scenes.firstOrNull()

            if (firstSceneOfNextEpisode != null) {
                currentEpisodeId = nextEpisode.id
                saveProgress(firstSceneOfNextEpisode.id)

                Toast.makeText(this, "Серію завершено! Прогрес збережено.", Toast.LENGTH_SHORT)
                    .show()
                finish()
                return
            }
        }

        val currentSeasonIndex = storyContent.seasons.indexOfFirst { it.id == currentSeasonId }
        if (currentSeasonIndex != -1 && currentSeasonIndex < storyContent.seasons.lastIndex) {
            val nextSeason = storyContent.seasons[currentSeasonIndex + 1]
            val firstEpisodeOfNextSeason = nextSeason.episodes.firstOrNull()
            val firstSceneOfNextSeason = firstEpisodeOfNextSeason?.scenes?.firstOrNull()

            if (firstSceneOfNextSeason != null && firstEpisodeOfNextSeason != null) {
                currentSeasonId = nextSeason.id
                currentEpisodeId = firstEpisodeOfNextSeason.id
                saveProgress(firstSceneOfNextSeason.id)

                Toast.makeText(this, "Сезон завершено! Перехід до нового сезону.", Toast.LENGTH_SHORT).show()
                finish()
                return
            }
        }

        val finalSave = SaveData(
            currentSeasonId = "FINISHED",
            currentEpisodeId = "FINISHED",
            currentSceneId = "FINISHED",
            stats = session.getAllStats(),
            items = session.getAllItems(),
            relationships = session.getAllRelationships()
        )

        saveManager.saveGame(currentStoryId, finalSave)
        Toast.makeText(this, "Вітаємо! Ви повністю пройшли історію!", Toast.LENGTH_LONG).show()
        finish()
    }

    /**
     * Оновлює текст діалогу та спрайти персонажів
     */
    private fun updateDialogueUI() {
        val scene = currentScene ?: return
        if (scene.dialogue.isEmpty() || currentLineIndex >= scene.dialogue.size) {
            return
        }

        val currentLine = scene.dialogue[currentLineIndex]
        storyTextView.text = currentLine.text

        if (currentLine.characterId == null) {
            showNarrator()
            return
        }

        val character = storyContent.storySettings.characters.find { it.id == currentLine.characterId }

        if (character != null) {
            showCharacter(character)
        } else {
            /** Fallback якщо персонажа не знайдено */
            characterNameTextView.text = currentLine.characterName ?: currentLine.characterId
            hideCharacters()
        }
    }

    /**
     * Відображає репліку наратора без персонажів.
     */
    @SuppressLint("SetTextI18n")
    private fun showNarrator() {
        characterNameTextView.text = "Автор"
        hideCharacters()
    }

    /**
     * Відображає персонажа та його спрайт.
     */
    @SuppressLint("DiscouragedApi")
    private fun showCharacter(character: StoryCharacter) {
        characterNameTextView.text = character.name
        val spriteId = resources.getIdentifier(character.imageName, "drawable", packageName)

        if (character.type == CharacterType.MC) {
            rightCharacterImageView.visibility = View.VISIBLE
            leftCharacterImageView.visibility = View.GONE

            if (spriteId != 0) {
                rightCharacterImageView.setImageResource(spriteId)
            }

        } else {
            leftCharacterImageView.visibility = View.VISIBLE
            rightCharacterImageView.visibility = View.GONE

            if (spriteId != 0) {
                leftCharacterImageView.setImageResource(spriteId)
            }
        }
    }

    /**
     * Приховує всі спрайти персонажів.
     */
    private fun hideCharacters() {
        leftCharacterImageView.visibility = View.GONE
        rightCharacterImageView.visibility = View.GONE
    }

    /**
     * Відображає кнопки вибору для поточної сцени.
     */
    private fun showChoices(scene: Scene) {
        choicesContainer.removeAllViews()

        if (scene.choices.isEmpty()) {
            return
        }

        scene.choices.forEach { choice ->
            val button = createChoiceButton(choice)
            choicesContainer.addView(button)
        }
    }

    /**
     * Створює кнопку вибору.
     */
    private fun createChoiceButton(choice: Choice): Button {
        val isChoiceAvailable = isChoiceAvailable(choice)

        return Button(this).apply {
            text = buildChoiceText(choice, isChoiceAvailable)

            layoutParams =
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 8, 0, 8)
                }

            /** Не приховуємо недоступні варіанти, щоб гравець бачив можливі гілки сюжету*/
            isEnabled = isChoiceAvailable

            alpha =
                if (isChoiceAvailable) 1.0f
                else 0.5f

            setOnClickListener { processChoice(choice) }
        }
    }

    /**
     * Перевіряє доступність вибору.
     */
    private fun isChoiceAvailable(choice: Choice): Boolean {
        val isStatConditionMet =
            choice.requiredStatName == null ||
                    session.getStatScore(choice.requiredStatName
                    ) >= (choice.requiredStatValue ?: 0)

        val isItemConditionMet = choice.requiredItem == null || session.hasItem(choice.requiredItem)
        return isStatConditionMet && isItemConditionMet
    }

    /**
     * Формує текст кнопки з урахуванням заблокованих умов.
     */
    private fun buildChoiceText(choice: Choice, isChoiceAvailable: Boolean): String {
        if (isChoiceAvailable) { return choice.text }
        var buttonText = choice.text

        if (choice.requiredStatName != null) {
            buttonText += " [Потрібно: " + "${choice.requiredStatName} " + "${choice.requiredStatValue}]"
        }

        if (choice.requiredItem != null) {
            buttonText += " [Потрібен предмет: " + "${choice.requiredItem}]"
        }

        return buttonText
    }

    /**
     * Обробляє натискання на кнопку вибору.
     */
    private fun processChoice(choice: Choice) {
        choice.statChanges?.let { session.applyStatChanges(it) }
        choice.relationshipChanges?.let { session.applyRelationshipChanges(it) }
        choice.awardItem?.let { session.addItem(it) }
        val targetSceneId = resolveTargetScene(choice)
        saveProgress(targetSceneId)
        navigateToScene(targetSceneId)
    }

    /**
     * Визначає наступну сцену.
     */
    private fun resolveTargetScene(choice: Choice): String {
        val routes = choice.conditionalRoutes

        return if (routes != null) {
            if (routes.checkOnly != null) {
                session.calculateCompanionScene(routes, storyContent.storySettings, routes.checkOnly)
            } else {
                session.calculateTargetScene(routes, storyContent.storySettings)
            }

        } else {
            choice.nextSceneId
        }
    }

    /**
     * Переходить до сцени за її ID.
     */
    private fun navigateToScene(sceneId: String) {
        val currentEpisode = storyContent.seasons
            .find { it.id == currentSeasonId }
            ?.episodes?.find { it.id == currentEpisodeId }

        val nextScene = currentEpisode?.scenes?.find { it.id == sceneId }

        if (nextScene != null) {
            displayScene(nextScene)
        } else {
            Toast.makeText(this, "Помилка: сцену $sceneId не знайдено", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Відновлює прогрес із збереження.
     */
    private fun restoreSavedProgress(saveData: SaveData) {
        session.restoreSession(
            restoredStats = saveData.stats,
            restoredItems = saveData.items,
            restoredRelationships = saveData.relationships
        )

        val savedScene = storyContent.seasons
            .find { it.id == currentSeasonId }
            ?.episodes?.find { it.id == currentEpisodeId }
            ?.scenes?.find { it.id == saveData.currentSceneId }

        if (savedScene != null) {
            displayScene(savedScene)
        } else {
            navigateToScene(saveData.currentSceneId)
        }
    }

    /**
     * Автоматично зберігає поточний прогрес.
     */
    private fun saveProgress(sceneId: String) {
        val saveData = SaveData(
            currentSeasonId = currentSeasonId,
            currentEpisodeId = currentEpisodeId,
            currentSceneId = sceneId,
            stats = session.getAllStats(),
            items = session.getAllItems(),
            relationships = session.getAllRelationships()
        )

        saveManager.saveGame(currentStoryId, saveData)
    }
}