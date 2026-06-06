package com.example.novel.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import com.example.novel.R
import com.example.novel.data.CharacterType
import com.example.novel.data.Choice
import com.example.novel.data.DialogLogEntry
import com.example.novel.data.PlayerSession
import com.example.novel.data.Scene
import com.example.novel.data.Character
import com.example.novel.data.Dialogue
import com.example.novel.data.Item
import com.example.novel.data.StoryContent
import com.example.novel.data.StoryRepository
import com.example.novel.utils.IntentKeys
import com.example.novel.save.SaveData
import com.example.novel.save.SaveManager
import com.example.novel.utils.SettingsManager

/**
 * Основний екран ігрового процесу візуальної новели.
 * Відповідає за:
 * - відображення сцен та діалогів
 * - обробку виборів гравця
 * - перемикання між сценами, серіями та сезонами
 * - автозбереження прогресу та знімків стану для системи скидання
 */
class GameActivity : AppCompatActivity() {
    private lateinit var backgroundImageView: ImageView
    private lateinit var backgroundOverlayImageView: ImageView
    private lateinit var itemAwardOverlay: LinearLayout
    private lateinit var imageViewAwardedItem: ImageView
    private lateinit var textViewAwardedItemName: TextView
    private lateinit var secretSceneTextView: TextView
    private lateinit var episodeTitleOverlay: TextView
    private lateinit var characterImageView: ImageView
    private lateinit var characterNameTextView: TextView
    private lateinit var storyTextView: TextView
    private lateinit var choicesContainer: LinearLayout
    private lateinit var viewTapTarget: View
    private lateinit var exitToMenuButton: Button
    private lateinit var choiceResultTextView: TextView
    private lateinit var statHintTextView: TextView
    private lateinit var dialogLogOverlay: FrameLayout
    private lateinit var textViewDialogLog: TextView
    private lateinit var buttonOpenLog: Button
    private lateinit var textContainer: LinearLayout

    private lateinit var storyRepository: StoryRepository
    private lateinit var saveManager: SaveManager
    private lateinit var settingsManager: SettingsManager
    private lateinit var currentStoryId: String
    private lateinit var storyContent: StoryContent

    private var currentSeasonId: String = ""
    private var currentEpisodeId: String = ""

    private var currentScene: Scene? = null
    private var currentDialogueIndex: Int = 0
    private var currentLineIndex: Int = 0

    private val session = PlayerSession()
    private val dialogLog = mutableListOf<DialogLogEntry>()
    private var lastBackgroundName: String = ""

    private val hideResultHandler = Handler(Looper.getMainLooper())
    private val hideSecretHandler = Handler(Looper.getMainLooper())
    private val hideItemHandler = Handler(Looper.getMainLooper())
    private val hideEpisodeTitleHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)
        settingsManager = SettingsManager(this)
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
        backgroundOverlayImageView = findViewById(R.id.imageViewBackgroundOverlay)
        itemAwardOverlay = findViewById(R.id.itemAwardOverlay)
        imageViewAwardedItem = findViewById(R.id.imageViewAwardedItem)
        textViewAwardedItemName = findViewById(R.id.textViewAwardedItemName)
        secretSceneTextView = findViewById(R.id.textViewSecretScene)
        episodeTitleOverlay = findViewById(R.id.textViewEpisodeTitle)
        characterImageView = findViewById(R.id.imageViewCharacter)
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
        textContainer = findViewById(R.id.textContainer)
        val ts = settingsManager.textSize
        storyTextView.textSize         = ts.sp
        characterNameTextView.textSize = ts.spTitle
        textViewDialogLog.textSize     = ts.sp
        exitToMenuButton.textSize      = ts.sp
        buttonOpenLog.textSize         = ts.sp + 4f
    }

    /**
     * Встановлює обробники натискань.
     * Пріоритет обробки тапу (від вищого до нижчого):
     * 1. Якщо видно попап предмета → закрити його, не просувати діалог
     * 2. Якщо відкритий лог → закрити лог
     * 3. Інакше → просунути діалог
     */
    private fun setupClickListeners() {
        val advanceOrCloseLog = View.OnClickListener {
            when {
                itemAwardOverlay.visibility == View.VISIBLE -> dismissItemAwardPopup()
                dialogLogOverlay.visibility == View.VISIBLE -> hideDialogLog()
                else -> advanceDialogue()
            }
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
        currentSeasonId  = firstSeason.id
        currentEpisodeId = firstEpisode.id
        showEpisodeTitle(firstEpisode.title) {
            val firstScene = firstEpisode.scenes.firstOrNull() ?: return@showEpisodeTitle finishWithError()
            displayScene(firstScene)
        }
    }

    /**
     * Відновлює прогрес зі збереженого файлу.
     * Спочатку шукає точну сцену за ID; якщо не знаходить (наприклад, після оновлення контенту) —
     * відкриває першу сцену серії.
     *
     * Якщо відновлення відбувається на першій сцені серії (тобто гравець повертається
     * на початок нової серії після виходу з попередньої) — показуємо заставку з назвою серії,
     * так само як при старті з нуля.
     */
    private fun restoreProgress(save: SaveData) {
        currentSeasonId  = save.currentSeasonId
        currentEpisodeId = save.currentEpisodeId
        session.restoreSession(save.stats, save.items, save.relationships)

        val scene = findScene(currentSeasonId, currentEpisodeId, save.currentSceneId)
            ?: findFirstSceneInEpisode(currentSeasonId, currentEpisodeId)
            ?: run { finishWithError(); return }

        // Якщо гравець відновлюється на першій сцені серії — показати заставку з назвою
        val firstSceneId = findFirstSceneInEpisode(currentSeasonId, currentEpisodeId)?.id
        val isAtEpisodeStart = scene.id == firstSceneId
        if (isAtEpisodeStart) {
            val episodeTitle = storyContent.seasons
                .find { it.id == currentSeasonId }
                ?.episodes?.find { it.id == currentEpisodeId }?.title.orEmpty()
            if (episodeTitle.isNotEmpty()) {
                showEpisodeTitle(episodeTitle) { displayScene(scene) }
                return
            }
        }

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
        currentDialogueIndex = 0
        currentLineIndex = 0
        choicesContainer.removeAllViews()
        statHintTextView.visibility = View.GONE

        updateBackground(scene.backgroundImageName)
        displayCurrentDialogue()
    }

    /**
     * Відображає поточний Dialogue (currentDialogueIndex).
     * Якщо lines порожній — одразу обробляємо choices цього Dialogue.
     */
    private fun displayCurrentDialogue() {
        val scene = currentScene ?: return
        val dialogue = scene.dialogues.getOrNull(currentDialogueIndex) ?: return handleSceneEnd()

        choicesContainer.removeAllViews()

        if (dialogue.lines.isEmpty()) {
            // Немає рядків — одразу до choices або до наступного Dialogue
            handleDialogueEnd(dialogue)
            return
        }

        showCurrentLine()

        // Якщо рядок один і є choices — відразу показати вибори
        if (dialogue.lines.size == 1 && dialogue.choices.isNotEmpty()) {
            showChoices(dialogue)
        }
    }

    /** Оновлює фонове зображення сцени. Якщо drawable не знайдено — ставить чорний фон. */
    @SuppressLint("DiscouragedApi")
    private fun updateBackground(imageName: String) {
        if (imageName == lastBackgroundName) return
        lastBackgroundName = imageName

        val imageId = resources.getIdentifier(imageName, "drawable", packageName)
        val newRes = if (imageId != 0) imageId else android.R.color.background_dark

        backgroundOverlayImageView.setImageResource(newRes)
        backgroundOverlayImageView.alpha = 0f
        backgroundOverlayImageView.animate().alpha(1f).setDuration(300).withEndAction {
            backgroundImageView.setImageResource(newRes)
            backgroundOverlayImageView.alpha = 0f
        }.start()
    }

    /**
     * Відображає поточний рядок (currentLineIndex) у поточному Dialogue.
     * characterId == null → нарратор, спрайт схований.
     */
    private fun showCurrentLine() {
        val scene = currentScene ?: return
        val dialogue = scene.dialogues.getOrNull(currentDialogueIndex) ?: return
        val line = dialogue.lines.getOrNull(currentLineIndex) ?: return

        storyTextView.text = line.text

        val speakerName = if (line.characterId == null) "Автор"
        else storyContent.storySettings.characters.find { it.id == line.characterId }?.name
            ?: line.characterId

        dialogLog.add(DialogLogEntry.Line(speakerName, line.text))

        if (line.characterId == null) {
            characterNameTextView.visibility = View.GONE
            hideCharacter()
            return
        }

        val character = storyContent.storySettings.characters.find { it.id == line.characterId }
        if (character != null) showCharacter(character)
        else {
            characterNameTextView.text = line.characterId
            characterNameTextView.visibility = View.VISIBLE
            hideCharacter()
        }
    }

    /** Відображає персонажа і його спрайт. MC — справа, всі інші — зліва. */
    @SuppressLint("DiscouragedApi")
    private fun showCharacter(character: Character) {
        characterNameTextView.visibility = View.VISIBLE
        characterNameTextView.text = character.name

        val spriteId = resources.getIdentifier(character.imageName, "drawable", packageName)
        if (spriteId != 0) characterImageView.setImageResource(spriteId)

        characterImageView.visibility = View.VISIBLE
        val params = characterImageView.layoutParams as ConstraintLayout.LayoutParams
        params.horizontalBias = if (character.type == CharacterType.MC) 1.0f else 0.0f
        characterImageView.layoutParams = params
    }

    /**
     * Приховує всі спрайти персонажів.
     */
    private fun hideCharacter() {
        characterImageView.visibility = View.GONE
    }

    /**
     * Тап гравця:
     * 1. Якщо є активні choices — нічого (гравець має натиснути кнопку)
     * 2. Якщо є ще рядки в поточному Dialogue — наступний рядок
     * 3. Якщо рядки скінчились — обробляємо кінець Dialogue
     */
    private fun advanceDialogue() {
        val scene = currentScene ?: return
        if (choicesContainer.childCount > 0) return

        val dialogue = scene.dialogues.getOrNull(currentDialogueIndex) ?: return

        if (currentLineIndex < dialogue.lines.lastIndex) {
            currentLineIndex++
            showCurrentLine()

            // Останній рядок і є choices — показати
            if (currentLineIndex == dialogue.lines.lastIndex && dialogue.choices.isNotEmpty()) {
                val autoChoice = dialogue.choices.find { it.text.isEmpty() && it.conditionalRoute != null }
                if (autoChoice != null) { processChoice(autoChoice); return }
                showChoices(dialogue)
            }
        } else {
            handleDialogueEnd(dialogue)
        }
    }

    /**
     * Обробляє кінець Dialogue:
     * - Є choices з текстом → показуємо їх
     * - Є автоматичний choice (text == "") → виконуємо одразу
     * - Немає choices → переходимо до наступного Dialogue або завершуємо сцену
     */
    private fun handleDialogueEnd(dialogue: Dialogue) {
        when {
            dialogue.choices.any { it.text.isNotEmpty() } -> showChoices(dialogue)
            dialogue.choices.any { it.text.isEmpty() } -> processChoice(dialogue.choices.first { it.text.isEmpty() })
            else -> advanceToNextDialogue()
        }
    }

    /** Переходить до наступного Dialogue або завершує сцену */
    private fun advanceToNextDialogue() {
        val scene = currentScene ?: return
        val nextIndex = currentDialogueIndex + 1
        if (nextIndex < scene.dialogues.size) {
            currentDialogueIndex = nextIndex
            currentLineIndex = 0
            displayCurrentDialogue()
        } else {
            handleSceneEnd()
        }
    }

    /**
     * Кінець останнього Dialogue в Scene.
     * Якщо у сцени задано nextSceneId — автоматично переходимо до неї (без жодних кнопок).
     * Інакше — завершуємо серію.
     */
    private fun handleSceneEnd() {
        val scene = currentScene
        if (scene?.nextSceneId != null) {
            saveProgress(scene.nextSceneId)
            navigateToScene(scene.nextSceneId)
        } else {
            handleEpisodeEnd()
        }
    }

    /**
     * Відображає кнопки вибору поточної сцени та оновлює індикатор статів.
     */
    private fun showChoices(dialogue: Dialogue) {
        choicesContainer.removeAllViews()
        val visible = dialogue.choices.filter { it.text.isNotEmpty() }
        if (visible.isEmpty()) return

        updateStatHint(dialogue.choices)
        visible.forEach { choicesContainer.addView(createChoiceButton(it)) }
    }

    /** Створює кнопку вибору з урахуванням доступності. */
    private fun createChoiceButton(choice: Choice): Button {
        val available = isChoiceAvailable(choice)
        val fullText = buildChoiceText(choice, available)
        val hintStart = fullText.indexOf('\n')

        return Button(this).apply {
            // Підтримка багаторядкового тексту (для підказок статів)
            isSingleLine = false
            maxLines     = 5
            gravity      = Gravity.CENTER

            if (hintStart > 0) {
                // Основний текст — білий, підказка — розміром spSecondary і напівпрозора
                val hintRatio = settingsManager.textSize.spSecondary / settingsManager.textSize.sp
                val spannable = SpannableString(fullText)
                spannable.setSpan(
                    RelativeSizeSpan(hintRatio),
                    hintStart + 1, fullText.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                spannable.setSpan(
                    ForegroundColorSpan(Color.argb(180, 255, 255, 255)),
                    hintStart + 1, fullText.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                text = spannable
            } else {
                text = fullText
            }

            setBackgroundResource(R.drawable.bg_choice_button)
            backgroundTintList = null
            setTextColor(Color.WHITE)
            textSize = settingsManager.textSize.sp
            isAllCaps = false

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                val marginPx = (8 * resources.displayMetrics.density).toInt()
                setMargins(0, marginPx, 0, marginPx)
            }

            isEnabled = available
            alpha = if (available) 1.0f else 0.4f
            setOnClickListener { processChoice(choice) }
        }
    }

    /**
     * Перевіряє доступність вибору за умовами статів та наявності предметів.
     */
    private fun isChoiceAvailable(choice: Choice): Boolean {
        val statOk = choice.requiredStatId == null ||
                session.getStatScore(choice.requiredStatId) >= (choice.requiredStatValue ?: 0)
        val itemOk = choice.requiredItemId == null || session.hasItem(choice.requiredItemId)
        return statOk && itemOk
    }

    /**
     * Текст кнопки: для недоступних додає підказку з умовою.
     * Назва стату береться з displayName (читабельна українська назва).
     */
    private fun buildChoiceText(choice: Choice, available: Boolean): String {
        val mainText = buildString {
            append(choice.text)
            if (!available) {
                if (choice.requiredStatId != null) {
                    val name = storyContent.storySettings.stats
                        .find { it.id == choice.requiredStatId }?.displayName ?: choice.requiredStatId
                    append(" [Потрібно: $name ${choice.requiredStatValue}]")
                }
                if (choice.requiredItemId != null) {
                    val name = storyContent.storySettings.items
                        .find { it.id == choice.requiredItemId }?.displayName ?: choice.requiredItemId
                    append(" [Потрібен: $name]")
                }
            }
        }

        if (!settingsManager.showStatHints) return mainText

        val hintParts = mutableListOf<String>()
        choice.statChanges?.forEach { (statId, v) ->
            if (v != 0) {
                val name = storyContent.storySettings.stats.find { it.id == statId }?.displayName ?: statId
                hintParts.add("${if (v > 0) "+$v" else "$v"} $name")
            }
        }
        choice.relationshipChanges?.forEach { (charId, v) ->
            if (v != 0) {
                val name = storyContent.storySettings.characters.find { it.id == charId }?.name ?: charId
                hintParts.add("♥ ${if (v > 0) "+$v" else "$v"} $name")
            }
        }

        return if (hintParts.isEmpty()) mainText
        else "$mainText\n▸ ${hintParts.joinToString("  ")}"
    }

    /**
     * Обробляє вибір гравця:
     * застосовує зміни статів/стосунків/предметів, показує сповіщення,
     * записує вибір у лог та переходить до наступної сцени.
     *
     * Якщо вибір вимагав предмет (requiredItemId) — предмет витрачається після вибору.
     * Кожен предмет є одноразовим: він існує в інвентарі лише до моменту використання.
     */
    private fun processChoice(choice: Choice) {
        choice.statChanges?.let { session.applyStatChanges(it) }
        choice.relationshipChanges?.let { session.applyRelationshipChanges(it) }
        choice.awardItemId?.let { itemId ->
            session.addItem(itemId)
            val item = storyContent.storySettings.items.find { it.id == itemId }
            showItemAwardPopup(item)
        }

        choice.requiredItemId?.let { session.removeItem(it) }

        if (choice.text.isNotEmpty()) {
            showChoiceResultToast(choice)
            dialogLog.add(DialogLogEntry.PlayerChoice(choice.text))
        }

        choicesContainer.removeAllViews()

        when {
            // Перехід до іншого Dialogue в тій самій сцені
            choice.nextDialogueIndex != null -> {
                currentDialogueIndex = choice.nextDialogueIndex
                currentLineIndex = 0
                displayCurrentDialogue()
            }

            // Динамічний маршрут (фінали)
            choice.conditionalRoute != null -> {
                val targetSceneId = resolveTargetScene(choice)
                saveProgress(targetSceneId)
                navigateToScene(targetSceneId, isConditional = true)
            }

            // Перехід до іншої сцени
            choice.nextSceneId != null -> {
                saveProgress(choice.nextSceneId)
                navigateToScene(choice.nextSceneId)
            }

            // Нічого не задано — авто-перехід до наступного Dialogue
            else -> advanceToNextDialogue()
        }
    }

    /**
     * Визначає ID наступної сцени: через умовні маршрути або фіксований nextSceneId.
     */
    private fun resolveTargetScene(choice: Choice): String {
        val routes = choice.conditionalRoute ?: return choice.nextSceneId ?: ""
        return if (routes.checkOnly != null)
            session.calculateCompanionScene(routes, storyContent.storySettings, routes.checkOnly)
        else
            session.calculateTargetScene(routes, storyContent.storySettings)
    }

    /**
     * Знаходить сцену за id та відображає її.
     * Перед відображенням перевіряє SceneCondition у два кроки:
     *   1. Мінімальний бал — якщо не досягнуто, сцена пропускається.
     *   2. Поточний шлях — умовна сцена активується лише якщо стат condition.statId
     *      наразі є лідуючим (має найбільше балів серед усіх статів).
     *      Наприклад: technique +6, survival +4 → ми на шляху техніки, тому
     *      таємна сцена виживання (навіть із достатнім балом) пропускається.
     *
     * isConditional: чи переходимо через conditionalRoute (тоді без банера "Шлях")
     */
    private fun navigateToScene(sceneId: String, isConditional: Boolean = false) {
        val scene = findScene(currentSeasonId, currentEpisodeId, sceneId)
        if (scene == null) {
            Toast.makeText(this, "Помилка: сцену '$sceneId' не знайдено", Toast.LENGTH_SHORT).show()
            return
        }

        val condition = scene.condition
        if (condition != null) {
            val currentScore = session.getStatScore(condition.statId)
            val leadingStatId = session.getLeadingStatId()
            // Шлях збігається якщо лідер ще не визначений або саме цей стат лідирує
            val isOnThisPath = leadingStatId == null || leadingStatId == condition.statId

            if (currentScore < condition.minScore || !isOnThisPath) {
                // Або бал не дотягнув, або ми йдемо іншим шляхом — сцену пропускаємо
                val nextScene = findNextSceneInEpisode(currentSeasonId, currentEpisodeId, sceneId)
                if (nextScene != null) navigateToScene(nextScene.id, isConditional)
                else handleEpisodeEnd()
                return
            } else {
                // Умова виконана і ми на правильному шляху — показуємо банер
                val statDisplayName = storyContent.storySettings.stats
                    .find { it.id == condition.statId }?.displayName ?: condition.statId
                showSecretSceneNotification("✦ Шлях $statDisplayName")
            }
        }

        displayScene(scene)
    }

    /**
     * Обробляє завершення серії:
     * переходить до наступної серії, наступного сезону або фіксує кінець гри.
     * Перед кожним переходом зберігає знімок стану та прогрес.
     * Після збереження повертає гравця до головного меню.
     * Toast-сповіщення між серіями/сезонами підпорядковуються налаштуванню showSaveNotifications.
     */
    private fun handleEpisodeEnd() {
        val currentSeason = storyContent.seasons.find { it.id == currentSeasonId } ?: return
        val episodeIndex = currentSeason.episodes.indexOfFirst { it.id == currentEpisodeId }

        // Наступна серія в цьому ж сезоні
        if (episodeIndex in 0 until currentSeason.episodes.lastIndex) {
            val nextEpisode = currentSeason.episodes[episodeIndex + 1]
            currentEpisodeId = nextEpisode.id
            nextEpisode.scenes.firstOrNull()?.let { saveProgress(it.id) }
            exitGameWithResult()
            return
        }

        val seasonIndex = storyContent.seasons.indexOfFirst { it.id == currentSeasonId }

        // Наступний сезон
        if (seasonIndex in 0 until storyContent.seasons.lastIndex) {
            val nextSeason = storyContent.seasons[seasonIndex + 1]
            val firstEpisode = nextSeason.episodes.firstOrNull()
            currentSeasonId = nextSeason.id
            if (firstEpisode != null) {
                currentEpisodeId = firstEpisode.id
                firstEpisode.scenes.firstOrNull()?.let { saveProgress(it.id) }
            }
            exitGameWithResult()
            return
        }

        // Кінець всієї історії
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
     * Повертає наступну сцену після заданої у списку серії (для пропуску умовних сцен).
     */
    private fun findNextSceneInEpisode(seasonId: String, episodeId: String, currentSceneId: String): Scene? {
        val scenes = storyContent.seasons.find { it.id == seasonId }
            ?.episodes?.find { it.id == episodeId }?.scenes ?: return null
        val index = scenes.indexOfFirst { it.id == currentSceneId }
        return if (index in 0 until scenes.lastIndex) scenes[index + 1] else null
    }

    /**
     * Показує заставку з назвою серії по центру екрана.
     * На час показу ховає textContainer — інакше білий блок тексту
     * просвічується крізь напівпрозорий темний фон заставки.
     * Після тапу або через 3 секунди повертає textContainer і викликає onDismiss.
     */
    private fun showEpisodeTitle(title: String, onDismiss: () -> Unit) {
        textContainer.visibility = View.INVISIBLE

        episodeTitleOverlay.text = title
        episodeTitleOverlay.visibility = View.VISIBLE
        episodeTitleOverlay.alpha = 0f
        episodeTitleOverlay.animate().alpha(1f).setDuration(400).start()

        val dismiss = {
            episodeTitleOverlay.animate().alpha(0f).setDuration(300).withEndAction {
                episodeTitleOverlay.visibility = View.GONE
                textContainer.visibility = View.VISIBLE
                onDismiss()
            }.start()
        }

        // Тап ховає заставку і продовжує
        episodeTitleOverlay.setOnClickListener { hideEpisodeTitleHandler.removeCallbacksAndMessages(null); dismiss() }
        viewTapTarget.setOnClickListener     { hideEpisodeTitleHandler.removeCallbacksAndMessages(null); dismiss() }

        hideEpisodeTitleHandler.postDelayed({ dismiss() }, 3000)
    }

    /**
     * Toast зі змінами статів / стосунків після вибору.
     * Відображає displayName статів (українська назва).
     * Не показується якщо в налаштуваннях вимкнено showStatChanges.
     */
    private fun showChoiceResultToast(choice: Choice) {
        val parts = mutableListOf<String>()
        choice.statChanges?.forEach { (statId, v) ->
            if (v != 0) {
                val name = storyContent.storySettings.stats.find { it.id == statId }?.displayName ?: statId
                parts.add("$name ${if (v > 0) "+$v" else "$v"}")
            }
        }
        choice.relationshipChanges?.forEach { (charId, v) ->
            if (v != 0) {
                val name = storyContent.storySettings.characters.find { it.id == charId }?.name ?: charId
                parts.add("♥ $name ${if (v > 0) "+$v" else "$v"}")
            }
        }
        if (parts.isEmpty()) return

        choiceResultTextView.text = parts.joinToString("  •  ")
        choiceResultTextView.visibility = View.VISIBLE
        choiceResultTextView.alpha = 1f

        hideResultHandler.removeCallbacksAndMessages(null)
        hideResultHandler.postDelayed({
            choiceResultTextView.animate().alpha(0f).setDuration(400)
                .withEndAction { choiceResultTextView.visibility = View.GONE }.start()
        }, 2000)
    }

    /**
     * Popup з зображенням отриманого предмету.
     * Шукає drawable: спочатку "item_{imageName}", потім просто "{imageName}".
     * Якщо жоден не знайдено — показує системну іконку-заглушку.
     * ImageView завжди видимий, щоб попап мав стабільний вигляд.
     */
    @SuppressLint("DiscouragedApi")
    private fun showItemAwardPopup(item: Item?) {
        if (item != null) {
            var imageId = resources.getIdentifier("item_${item.imageName}", "drawable", packageName)
            if (imageId == 0) imageId = resources.getIdentifier(item.imageName, "drawable", packageName)

            if (imageId != 0) {
                imageViewAwardedItem.setImageResource(imageId)
            } else {
                imageViewAwardedItem.setImageResource(android.R.drawable.ic_menu_gallery)
            }
            textViewAwardedItemName.text = "✦ Отримано: ${item.displayName}"
        } else {
            imageViewAwardedItem.setImageResource(android.R.drawable.ic_menu_gallery)
            textViewAwardedItemName.text = "✦ Отримано предмет"
        }

        imageViewAwardedItem.visibility = View.VISIBLE
        itemAwardOverlay.visibility = View.VISIBLE
        itemAwardOverlay.alpha = 0f
        itemAwardOverlay.animate().alpha(1f).setDuration(250).start()

        hideItemHandler.removeCallbacksAndMessages(null)
        hideItemHandler.postDelayed({
            itemAwardOverlay.animate().alpha(0f).setDuration(400)
                .withEndAction { itemAwardOverlay.visibility = View.GONE }.start()
        }, 2500)
    }

    /**
     * Негайно ховає попап предмета (за тапом гравця).
     * Скасовує відкладений авто-dismiss і запускає анімацію зникнення.
     */
    private fun dismissItemAwardPopup() {
        hideItemHandler.removeCallbacksAndMessages(null)
        itemAwardOverlay.animate().alpha(0f).setDuration(200)
            .withEndAction { itemAwardOverlay.visibility = View.GONE }.start()
    }

    /** Банер "Шлях {назва стату}" при активації умовної сцени */
    private fun showSecretSceneNotification(text: String = "✦ Таємна сцена") {
        secretSceneTextView.text = text
        secretSceneTextView.visibility = View.VISIBLE
        secretSceneTextView.alpha = 1f

        hideSecretHandler.removeCallbacksAndMessages(null)
        hideSecretHandler.postDelayed({
            secretSceneTextView.animate().alpha(0f).setDuration(400)
                .withEndAction { secretSceneTextView.visibility = View.GONE }.start()
        }, 2500)
    }

    /**
     * Індикатор статів коли є вибори з умовою.
     * Показує displayName та поточний бал.
     * Не показується якщо в налаштуваннях вимкнено showStatHints.
     */
    private fun updateStatHint(choices: List<Choice>) {
        if (!settingsManager.showStatHints) { statHintTextView.visibility = View.GONE; return }

        val activeStatIds = choices.mapNotNull { it.requiredStatId }.distinct()
        if (activeStatIds.isEmpty()) { statHintTextView.visibility = View.GONE; return }

        statHintTextView.text = activeStatIds.joinToString(", ") { statId ->
            val name = storyContent.storySettings.stats.find { it.id == statId }?.displayName ?: statId
            "$name: ${session.getStatScore(statId)}"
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
        val resultIntent = Intent().apply {
            putExtra(IntentKeys.STORY_ID, currentStoryId)
        }
        setResult(RESULT_OK, resultIntent)
        finish()
    }
}