package com.example.novel.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.novel.R
import com.example.novel.data.CharacterType
import com.example.novel.data.Choice
import com.example.novel.data.DialogLogEntry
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
 * - відображення сцен та діалогів
 * - обробку виборів гравця
 * - перемикання між сценами, серіями та сезонами
 * - автозбереження прогресу та знімків стану для системи скидання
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
    /** Невидима область натискання для переходу між репліками (верхня частина екрана) */
    private lateinit var viewTapTarget: View
    /** Кнопка виходу в головне меню */
    private lateinit var exitToMenuButton: Button
    /** Спливаюче сповіщення про бонуси після вибору */
    private lateinit var choiceResultTextView: TextView
    /** Індикатор поточних статів коли є вибори з умовами */
    private lateinit var statHintTextView: TextView
    /** Напівпрозорий оверлей із логом діалогу поточної серії */
    private lateinit var dialogLogOverlay: FrameLayout
    /** Текстове поле всередині оверлею логу */
    private lateinit var textViewDialogLog: TextView
    /** Кнопка відкриття логу (знизу зліва) */
    private lateinit var buttonOpenLog: Button

    /** Репозиторій для завантаження JSON-вмісту історій */
    private lateinit var storyRepository: StoryRepository
    /** Менеджер збережень (SharedPreferences) */
    private lateinit var saveManager: SaveManager
    /** ID поточної історії */
    private lateinit var currentStoryId: String
    /** Повний вміст поточної історії */
    private lateinit var storyContent: StoryContent
    /** ID поточного сезону */
    private var currentSeasonId: String = ""
    /** ID поточної серії */
    private var currentEpisodeId: String = ""
    /** Поточна відображувана сцена */
    private var currentScene: Scene? = null
    /** Індекс поточної репліки в діалозі сцени */
    private var currentLineIndex = 0
    /** Стан гравця: стати, предмети, стосунки */
    private val session = PlayerSession()
    /** Лог реплік та виборів поточної серії */
    private val dialogLog = mutableListOf<DialogLogEntry>()
    /** Handler для автоматичного приховування сповіщення після вибору */
    private val hideResultHandler = Handler(Looper.getMainLooper())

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
        choiceResultTextView = findViewById(R.id.textViewChoiceResult)
        statHintTextView = findViewById(R.id.textViewStatHint)
        dialogLogOverlay = findViewById(R.id.dialogLogOverlay)
        textViewDialogLog = findViewById(R.id.textViewDialogLog)
        buttonOpenLog = findViewById(R.id.buttonOpenLog)
    }

    /**
     * Встановлює обробники натискань.
     * Натискання на верхню область екрана або на текст переходить до наступної репліки,
     * а якщо відкритий лог — закриває його.
     */
    private fun setupClickListeners() {
        val advanceOrCloseLog = View.OnClickListener {
            if (dialogLogOverlay.visibility == View.VISIBLE) hideDialogLog()
            else advanceDialogue()
        }

        viewTapTarget.setOnClickListener(advanceOrCloseLog)
        storyTextView.setOnClickListener(advanceOrCloseLog)
        dialogLogOverlay.setOnClickListener { hideDialogLog() }
        textViewDialogLog.setOnClickListener { hideDialogLog() }
        exitToMenuButton.setOnClickListener { exitGameWithResult() }
        buttonOpenLog.setOnClickListener {
            if (dialogLogOverlay.visibility == View.VISIBLE) hideDialogLog()
            else showDialogLog()
        }
    }

    /**
     * Завантажує історію на основі переданого STORY_ID.
     * Якщо є збереження — відновлює прогрес, інакше починає з першої сцени.
     */
    private fun loadStory() {
        val storyId = intent.getStringExtra(IntentKeys.STORY_ID) ?: run { finish(); return }
        currentStoryId = storyId

        storyContent = storyRepository.loadStoryContent(storyId) ?: run {
            Toast.makeText(this, "Не вдалося завантажити історію", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val save = saveManager.loadGame(storyId)
        if (save != null) {
            restoreProgress(save)
        } else {
            startFromBeginning()
        }
    }

    /** Починає гру з самого початку: перший сезон → перша серія → перша сцена. */
    private fun startFromBeginning() {
        val firstSeason  = storyContent.seasons.firstOrNull() ?: return finishWithError()
        val firstEpisode = firstSeason.episodes.firstOrNull() ?: return finishWithError()
        val firstScene   = firstEpisode.scenes.firstOrNull() ?: return finishWithError()
        currentSeasonId  = firstSeason.id
        currentEpisodeId = firstEpisode.id
        displayScene(firstScene)
    }

    /**
     * Відновлює прогрес зі збереженого файлу.
     * Спочатку шукає точну сцену за ID; якщо не знаходить (наприклад, після оновлення контенту) —
     * відкриває першу сцену серії.
     */
    private fun restoreProgress(save: SaveData) {
        currentSeasonId  = save.currentSeasonId
        currentEpisodeId = save.currentEpisodeId
        session.restoreSession(save.stats, save.items, save.relationships)

        val scene = findScene(currentSeasonId, currentEpisodeId, save.currentSceneId)
            ?: findFirstSceneInEpisode(currentSeasonId, currentEpisodeId)
            ?: run { finishWithError(); return }
        displayScene(scene)
    }

    /** Показує помилку структури та повертається у меню. */
    private fun finishWithError() {
        Toast.makeText(this, "Помилка структури історії", Toast.LENGTH_SHORT).show()
        finish()
    }

    /**
     * Відображає нову сцену: скидає індекс репліки, очищує вибори та оновлює UI.
     * Якщо сцена має лише одну репліку та є варіанти вибору — показує їх одразу.
     */
    private fun displayScene(scene: Scene) {
        currentScene = scene
        currentLineIndex = 0
        choicesContainer.removeAllViews()
        statHintTextView.visibility = View.GONE

        updateBackground(scene.backgroundImageName)
        showCurrentLine()

        if (scene.dialogue.size <= 1 && scene.choices.isNotEmpty()) {
            showChoices(scene)
        }
    }

    /** Оновлює фонове зображення сцени. Якщо drawable не знайдено — ставить чорний фон. */
    @SuppressLint("DiscouragedApi")
    private fun updateBackground(imageName: String) {
        val imageId = resources.getIdentifier( imageName, "drawable", packageName)

        if (imageId != 0) backgroundImageView.setImageResource(imageId)
        else backgroundImageView.setImageResource(android.R.color.background_dark)
    }

    /**
     * Відображає поточну репліку за індексом currentLineIndex.
     * Додає запис до dialogLog для подальшого перегляду в лозі.
     *
     * Три варіанти:
     * 1. characterId == null → авторський текст (нарратор), спрайти приховані
     * 2. Персонаж знайдений у storySettings → показуємо спрайт і ім'я з даних
     * 3. Персонаж не знайдений → показуємо резервне ім'я з репліки, спрайт прихований
     */
    private fun showCurrentLine() {
        val scene = currentScene ?: return
        if (scene.dialogue.isEmpty() || currentLineIndex >= scene.dialogue.size) return

        val line = scene.dialogue[currentLineIndex]
        storyTextView.text = line.text

        val speakerName = resolveSpeakerName(line.characterId, line.characterName)
        dialogLog.add(DialogLogEntry.Line(speakerName, line.text))

        if (line.characterId == null) {
            characterNameTextView.visibility = View.GONE
            hideCharacters()
            return
        }

        val character = storyContent.storySettings.characters.find { it.id == line.characterId }
        if (character != null) {
            showCharacter(character)
        } else {
            characterNameTextView.text = line.characterName ?: line.characterId
            characterNameTextView.visibility = View.VISIBLE
            hideCharacters()
        }
    }

    /**
     * Визначає ім'я спікера для запису у лог.
     */
    private fun resolveSpeakerName(characterId: String?, fallback: String?): String {
        if (characterId == null) return "Автор"
        return storyContent.storySettings.characters.find { it.id == characterId }?.name
            ?: fallback ?: characterId
    }

    /** Відображає персонажа і його спрайт. MC — справа, всі інші — зліва. */
    @SuppressLint("DiscouragedApi")
    private fun showCharacter(character: StoryCharacter) {
        characterNameTextView.visibility = View.VISIBLE
        characterNameTextView.text = character.name
        val spriteId = resources.getIdentifier(character.imageName, "drawable", packageName)

        if (character.type == CharacterType.MC) {
            rightCharacterImageView.visibility = View.VISIBLE
            leftCharacterImageView.visibility = View.GONE

            if (spriteId != 0) rightCharacterImageView.setImageResource(spriteId)

        } else {
            leftCharacterImageView.visibility = View.VISIBLE
            rightCharacterImageView.visibility = View.GONE

            if (spriteId != 0) leftCharacterImageView.setImageResource(spriteId)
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
     * Переходить до наступної репліки діалогу.
     * Якщо активні кнопки вибору — блокує гортання.
     * Після останньої репліки показує варіанти вибору або обробляє кінець серії.
     */
    private fun advanceDialogue() {
        val scene = currentScene ?: return
        if (choicesContainer.childCount > 0) return

        if (currentLineIndex < scene.dialogue.lastIndex) {
            currentLineIndex++
            showCurrentLine()

            if (currentLineIndex == scene.dialogue.lastIndex  && scene.choices.isNotEmpty()) {
                val immediateRouteChoice = scene.choices.find { it.text.isEmpty() && it.conditionalRoutes != null }
                if (immediateRouteChoice != null) {
                    processChoice(immediateRouteChoice)
                    return
                }
                showChoices(scene)
            }
        } else if (scene.choices.isEmpty()) {
            handleEpisodeEnd()
        } else {
            val automaticChoice = scene.choices.find { it.text.isEmpty() }
            if (automaticChoice != null) {
                processChoice(automaticChoice)
            }
        }
    }

    /**
     * Відображає кнопки вибору поточної сцени та оновлює індикатор статів.
     */
    private fun showChoices(scene: Scene) {
        choicesContainer.removeAllViews()
        val visibleChoices = scene.choices.filter { it.text.isNotEmpty() }
        if (visibleChoices.isEmpty()) return

        updateStatHint(scene.choices)
        scene.choices.forEach { choicesContainer.addView(createChoiceButton(it)) }
    }

    /** Створює кнопку вибору з урахуванням доступності. */
    private fun createChoiceButton(choice: Choice): Button {
        val isAvailable = isChoiceAvailable(choice)

        return Button(this).apply {
            text = buildChoiceText(choice, isAvailable)
            layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 8, 0, 8)
                }

            /** Показуємо всі варіанти, але недоступні затінюємо — щоб гравець бачив усі гілки */
            isEnabled = isAvailable
            alpha = if (isAvailable) 1.0f else 0.5f
            setOnClickListener { processChoice(choice) }
        }
    }

    /**
     * Перевіряє доступність вибору за умовами статів та наявності предметів.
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
     * Формує текст кнопки. Для недоступних варіантів додає підказку з умовою.
     */
    private fun buildChoiceText(choice: Choice, isAvailable: Boolean): String {
        if (isAvailable) return choice.text
        val suffix = buildString {
            if (choice.requiredStatName != null) append(" [Потрібно: ${choice.requiredStatName} ${choice.requiredStatValue}]")
            if (choice.requiredItem != null) append(" [Потрібен предмет: ${choice.requiredItem}]")
        }
        return choice.text + suffix
    }

    /**
     * Обробляє вибір гравця:
     * застосовує зміни статів/стосунків/предметів, показує сповіщення,
     * записує вибір у лог та переходить до наступної сцени.
     */
    private fun processChoice(choice: Choice) {
        choice.statChanges?.let { session.applyStatChanges(it) }
        choice.relationshipChanges?.let { session.applyRelationshipChanges(it) }
        choice.awardItem?.let { session.addItem(it) }

        if (choice.text.isNotEmpty()) {
            showChoiceResultToast(choice)
            dialogLog.add(DialogLogEntry.PlayerChoice(choice.text))
        }

        val targetSceneId = resolveTargetScene(choice)
        saveProgress(targetSceneId)
        navigateToScene(targetSceneId)
    }

    /**
     * Визначає ID наступної сцени: через умовні маршрути або фіксований nextSceneId.
     */
    private fun resolveTargetScene(choice: Choice): String {
        val routes = choice.conditionalRoutes ?: return choice.nextSceneId

        return if (routes.checkOnly != null) {
            session.calculateCompanionScene(routes, storyContent.storySettings, routes.checkOnly)
        } else {
            session.calculateTargetScene(routes, storyContent.storySettings)
        }
    }

    /**
     * Переходить до сцени за її ID у межах поточної серії.
     */
    private fun navigateToScene(sceneId: String) {
        val scene = findScene(currentSeasonId, currentEpisodeId, sceneId)
        if (scene != null) displayScene(scene)
        else Toast.makeText(this, "Помилка: сцену $sceneId не знайдено", Toast.LENGTH_SHORT).show()
    }

    /**
     * Обробляє завершення серії:
     * переходить до наступної серії, наступного сезону або фіксує кінець гри.
     * Перед кожним переходом зберігає знімок стану та прогрес.
     * Після збереження повертає гравця до головного меню.
     */
    private fun handleEpisodeEnd() {
        val currentSeason = storyContent.seasons.find { it.id == currentSeasonId } ?: return
        val currentEpisodeIndex = currentSeason.episodes.indexOfFirst { it.id == currentEpisodeId }

        // Налаштовуємо результат для повернення в головне меню
        val resultIntent = android.content.Intent().apply {
            putExtra(IntentKeys.STORY_ID, currentStoryId)
        }
        setResult(RESULT_OK, resultIntent)

        /** Є наступна серія в поточному сезоні */
        if (currentEpisodeIndex in 0 until currentSeason.episodes.lastIndex) {
            val nextEpisode = currentSeason.episodes[currentEpisodeIndex + 1]
            currentEpisodeId = nextEpisode.id
            nextEpisode.scenes.firstOrNull()?.let { saveProgress(it.id) }
            Toast.makeText(this, "Серію завершено! Прогрес збережено.", Toast.LENGTH_SHORT).show()
            exitGameWithResult()
            return
        }

        val currentSeasonIndex = storyContent.seasons.indexOfFirst { it.id == currentSeasonId }

        /** Є наступний сезон */
        if (currentSeasonIndex in 0 until storyContent.seasons.lastIndex) {
            val nextSeason = storyContent.seasons[currentSeasonIndex + 1]
            val firstEpisode = nextSeason.episodes.firstOrNull()
            currentSeasonId = nextSeason.id

            if (firstEpisode != null) {
                currentEpisodeId = firstEpisode.id
                firstEpisode.scenes.firstOrNull()?.let { saveProgress(it.id) }
            }

            Toast.makeText(this, "Сезон завершено! Перехід до нового сезону.", Toast.LENGTH_SHORT).show()
            exitGameWithResult()
            return
        }

        /** Гравець пройшов усю історію */
        saveManager.saveGame(
            currentStoryId,
            SaveData(
                currentSeasonId = "FINISHED",
                currentEpisodeId = "FINISHED",
                currentSceneId = "FINISHED",
                stats = session.getAllStats(),
                items = session.getAllItems(),
                relationships = session.getAllRelationships()
            )
        )

        Toast.makeText(this, "Вітаємо! Ви повністю пройшли історію!", Toast.LENGTH_LONG).show()
        exitGameWithResult()
    }

    /**
     * Автоматично зберігає поточний прогрес разом із усіма знімками серій.
     */
    private fun saveProgress(sceneId: String) {
        saveManager.saveGame(
            currentStoryId,
            SaveData(
                currentSeasonId = currentSeasonId,
                currentEpisodeId = currentEpisodeId,
                currentSceneId = sceneId,
                currentSeasonNumber = currentSeasonNumber(),
                currentEpisodeNumber = currentEpisodeNumber(),
                stats = session.getAllStats(),
                items = session.getAllItems(),
                relationships = session.getAllRelationships()
            )
        )
    }

    private fun currentSeasonNumber(): Int =
        storyContent.seasons.indexOfFirst { it.id == currentSeasonId } + 1

    private fun currentEpisodeNumber(): Int =
        storyContent.seasons.find { it.id == currentSeasonId }
            ?.episodes?.indexOfFirst { it.id == currentEpisodeId }?.plus(1) ?: 1

    private fun findScene(seasonId: String, episodeId: String, sceneId: String) =
        storyContent.seasons.find { it.id == seasonId }
            ?.episodes?.find { it.id == episodeId }
            ?.scenes?.find { it.id == sceneId }

    private fun findFirstSceneInEpisode(seasonId: String, episodeId: String) =
        storyContent.seasons.find { it.id == seasonId }
            ?.episodes?.find { it.id == episodeId }
            ?.scenes?.firstOrNull()

    /**
     * Показує коротке сповіщення зверху екрана про бонуси від вибору.
     * Автоматично зникає через 2 секунди з плавним fade-out.
     * Не показується якщо вибір не дав жодних змін.
     */
    private fun showChoiceResultToast(choice: Choice) {
        val parts = mutableListOf<String>()
        choice.statChanges?.forEach { (stat, v) -> if (v != 0) parts.add("$stat ${if (v > 0) "+$v" else "$v"}") }
        choice.relationshipChanges?.forEach { (char, v) -> if (v != 0) parts.add("♥ $char ${if (v > 0) "+$v" else "$v"}") }
        choice.awardItem?.let { parts.add("Отримано: $it") }

        if (parts.isEmpty()) return

        choiceResultTextView.text = parts.joinToString("  •  ")
        choiceResultTextView.visibility = View.VISIBLE
        choiceResultTextView.alpha = 1f

        hideResultHandler.removeCallbacksAndMessages(null)
        hideResultHandler.postDelayed({
            choiceResultTextView.animate()
                .alpha(0f).setDuration(400)
                .withEndAction { choiceResultTextView.visibility = View.GONE }
                .start()
        }, 2000)
    }

    /**
     * Оновлює індикатор статів у правому верхньому куті текстового блоку.
     * Показує назву та поточний бал для кожного стату, який фігурує в умовах виборів.
     * Якщо ні один вибір не має умови за статом — індикатор прихований.
     */
    private fun updateStatHint(choices: List<Choice>) {
        val activeStats = choices.mapNotNull { it.requiredStatName }.distinct()

        if (activeStats.isEmpty()) {
            statHintTextView.visibility = View.GONE
            return
        }

        statHintTextView.text = activeStats.joinToString(", ") { statName ->
            "$statName: ${session.getStatScore(statName)}"
        }
        statHintTextView.visibility = View.VISIBLE
    }

    /**
     * Відкриває напівпрозорий оверлей із логом діалогу поточної серії.
     * Прокручується до останньої прочитаної репліки.
     */
    private fun showDialogLog() {
        if (dialogLog.isEmpty()) return

        val sb = StringBuilder()
        dialogLog.forEach { entry ->
            when (entry) {
                is DialogLogEntry.Line -> sb.append("${entry.characterName}\n${entry.text}\n\n")
                is DialogLogEntry.PlayerChoice -> sb.append("▶ ${entry.text}\n\n")
            }
        }

        textViewDialogLog.text = sb.toString().trimEnd()
        dialogLogOverlay.visibility = View.VISIBLE
        buttonOpenLog.visibility = View.GONE

        val scrollView = findViewById<androidx.core.widget.NestedScrollView>(R.id.dialogLogScrollView)
        scrollView.setOnClickListener { hideDialogLog() }
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    /** Закриває оверлей логу і повертає кнопку відкриття. */
    private fun hideDialogLog() {
        dialogLogOverlay.visibility = View.GONE
        buttonOpenLog.visibility = View.VISIBLE
    }

    /**
     * Спільний метод для виходу з гри.
     * Передає ID історії назад в MainActivity, щоб там автоматично відкрився діалог.
     */
    private fun exitGameWithResult() {
        val resultIntent = android.content.Intent().apply {
            putExtra(IntentKeys.STORY_ID, currentStoryId)
        }
        setResult(RESULT_OK, resultIntent)
        finish()
    }
}