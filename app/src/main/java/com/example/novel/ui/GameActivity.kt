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
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import com.example.novel.R
import com.example.novel.data.Choice
import com.example.novel.data.ConditionalRoute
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
 * Основний екран ігрового процесу.
 * Відображає сцени, репліки та вибори гравця, керує переходами між сценами,
 * серіями та сезонами, а також автоматично зберігає прогрес.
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
    private lateinit var dialogLogScrollView: NestedScrollView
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

    /** Перехід до наступної сцени/діалогу, відкладений до закриття попапу отриманого предмета. */
    private var pendingNavigation: (() -> Unit)? = null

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
        setupClickListeners()
        setupBackPressHandler()
        loadStory()
    }

    /**
     * Знаходить усі view екрана та виставляє розміри тексту
     * відповідно до налаштувань гравця.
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
        dialogLogScrollView = findViewById(R.id.dialogLogScrollView)
        buttonOpenLog = findViewById(R.id.buttonOpenLog)
        textContainer = findViewById(R.id.textContainer)

        // Розміри тексту масштабуються відповідно до налаштування "Розмір тексту",
        // щоб службові підказки/сповіщення виглядали консистентно з основним текстом.
        val ts = settingsManager.textSize
        storyTextView.textSize = ts.sp
        characterNameTextView.textSize = ts.spTitle
        textViewDialogLog.textSize = ts.sp
        exitToMenuButton.textSize = ts.sp
        buttonOpenLog.textSize = ts.sp + 4f
        statHintTextView.textSize = ts.spSecondary
        choiceResultTextView.textSize = ts.sp
        textViewAwardedItemName.textSize = ts.sp
        secretSceneTextView.textSize = ts.spSecondary
        episodeTitleOverlay.textSize = ts.spTitle + 4f
    }

    /**
     * Встановлює обробники натискань.
     * Пріоритет обробки тапу по екрану (від вищого до нижчого):
     * 1. Відкритий попап отриманого предмета → закрити його і виконати відкладений перехід
     * 2. Відкритий лог діалогу → закрити лог
     * 3. Інакше → просунути діалог далі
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
        dialogLogScrollView.setOnClickListener { hideDialogLog() }
        exitToMenuButton.setOnClickListener { exitGameWithResult() }
        buttonOpenLog.setOnClickListener { showDialogLog() }
    }

    /**
     * Системний жест/кнопка "Назад" працює так само, як кнопка "← Меню":
     * зберігає прогрес і повертає гравця в головне меню.
     */
    private fun setupBackPressHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                exitGameWithResult()
            }
        })
    }

    /**
     * Завантажує JSON історії за STORY_ID з intent.
     * Якщо є збереження — відновлює прогрес, інакше починає з початку.
     */
    private fun loadStory() {
        val storyId = intent.getStringExtra(IntentKeys.STORY_ID) ?: run {
            Toast.makeText(this, "Помилка: історію не вказано", Toast.LENGTH_LONG).show()
            finish()
            return
        }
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

    /** Починає нову гру: перший сезон → перша серія → перша сцена. */
    private fun startFromBeginning() {
        val firstSeason = storyContent.seasons.firstOrNull() ?: return finishWithError()
        val firstEpisode = firstSeason.episodes.firstOrNull() ?: return finishWithError()
        val firstScene = firstEpisode.scenes.firstOrNull() ?: return finishWithError()

        currentSeasonId = firstSeason.id
        currentEpisodeId = firstEpisode.id
        navigateToScene(firstScene.id, isEpisodeStart = true)
    }

    /**
     * Відновлює прогрес зі збереження: стати, предмети, стосунки та поточну сцену.
     * Якщо збережена сцена не знайдена в актуальних даних історії — відкриває
     * першу сцену поточної серії.
     *
     * Якщо сцена, на яку відбувається відновлення, є першою сценою серії —
     * перед нею показується заставка з назвою серії (так само, як на старті нової гри).
     */
    private fun restoreProgress(save: SaveData) {
        currentSeasonId = save.currentSeasonId
        currentEpisodeId = save.currentEpisodeId
        session.restoreSession(save.stats, save.items, save.relationships)

        val sceneId = findScene(currentSeasonId, currentEpisodeId, save.currentSceneId)?.id
            ?: findFirstSceneInEpisode(currentSeasonId, currentEpisodeId)?.id
            ?: return finishWithError()

        val firstSceneId = findFirstSceneInEpisode(currentSeasonId, currentEpisodeId)?.id
        navigateToScene(sceneId, isEpisodeStart = sceneId == firstSceneId)
    }

    /** Показує повідомлення про помилку структури історії та завершує екран. */
    private fun finishWithError() {
        Toast.makeText(this, "Помилка структури історії", Toast.LENGTH_LONG).show()
        finish()
    }

    /**
     * Відображає нову сцену: скидає індекс репліки/діалогу, очищує вибори,
     * оновлює фон і показує першу репліку.
     */
    private fun displayScene(scene: Scene) {
        currentScene = scene
        currentDialogueIndex = 0
        currentLineIndex = 0
        choicesContainer.removeAllViews()
        choicesContainer.visibility = View.GONE
        statHintTextView.visibility = View.GONE

        updateBackground(scene.backgroundImageName)
        displayCurrentDialogue()
    }

    /**
     * Відображає поточний Dialogue (currentDialogueIndex) сцени.
     * Якщо у Dialogue немає реплік — одразу обробляє його choices.
     * Якщо репліка єдина і є choices — показує їх разом із реплікою.
     */
    private fun displayCurrentDialogue() {
        val scene = currentScene ?: return
        val dialogue = scene.dialogues.getOrNull(currentDialogueIndex) ?: return handleSceneEnd()

        choicesContainer.removeAllViews()
        if (dialogue.lines.isEmpty()) {
            handleDialogueEnd(dialogue)
            return
        }

        showCurrentLine()

        if (dialogue.lines.size == 1 && dialogue.choices.isNotEmpty()) {
            showChoices(dialogue)
        }
    }

    /**
     * Оновлює фонове зображення сцени плавним переходом (crossfade).
     * Якщо фон не змінився — нічого не робить. Якщо drawable не знайдено — використовує
     * однотонний темний фон як заглушку.
     */
    @SuppressLint("DiscouragedApi")
    private fun updateBackground(imageName: String) {
        if (imageName == lastBackgroundName) return
        lastBackgroundName = imageName

        val imageId = resources.getIdentifier(imageName, "drawable", packageName)
        val newRes = if (imageId != 0) imageId else android.R.color.background_dark

        backgroundOverlayImageView.animate().cancel()
        backgroundOverlayImageView.setImageResource(newRes)
        backgroundOverlayImageView.alpha = 0f
        backgroundOverlayImageView.animate().alpha(1f).setDuration(300).withEndAction {
            backgroundImageView.setImageResource(newRes)
            backgroundOverlayImageView.alpha = 0f
        }.start()
    }

    /**
     * Показує поточну репліку (currentLineIndex): текст, ім'я персонажа та спрайт.
     * Якщо репліка авторська (characterId == null) або персонажа не знайдено серед
     * персонажів історії — ім'я та спрайт ховаються (репліка показується як нарративна).
     * Кожна показана репліка додається до лога діалогу.
     */
    private fun showCurrentLine() {
        val scene = currentScene ?: return
        val dialogue = scene.dialogues.getOrNull(currentDialogueIndex) ?: return
        val line = dialogue.lines.getOrNull(currentLineIndex) ?: return

        storyTextView.text = line.text

        val character = line.characterId?.let { id ->
            storyContent.storySettings.characters.find { it.id == id }
        }

        val speakerName = character?.name ?: line.characterId ?: "Автор"
        dialogLog.add(DialogLogEntry.Line(speakerName, line.text))

        if (character != null) {
            showCharacter(character)
        } else {
            characterNameTextView.visibility = View.GONE
            hideCharacter()
        }
    }

    /**
     * Показує персонажа: ім'я та спрайт.
     * Якщо для character.imageName не знайдено drawable — спрайт ховається,
     * щоб не показувати застаріле зображення попереднього персонажа.
     */
    @SuppressLint("DiscouragedApi")
    private fun showCharacter(character: Character) {
        characterNameTextView.visibility = View.VISIBLE
        characterNameTextView.text = character.name

        val spriteId = resources.getIdentifier(character.imageName, "drawable", packageName)
        if (spriteId != 0) {
            characterImageView.setImageResource(spriteId)
            characterImageView.visibility = View.VISIBLE
        } else {
            hideCharacter()
        }
    }

    /** Ховає спрайт персонажа. */
    private fun hideCharacter() {
        characterImageView.visibility = View.GONE
    }

    /**
     * Тап гравця для просування діалогу.
     * Якщо вже показані кнопки вибору — нічого не робить (гравець має зробити вибір).
     * Якщо є ще репліки в поточному Dialogue — показує наступну.
     * Якщо досягнуто останньої репліки — обробляє кінець Dialogue.
     */
    private fun advanceDialogue() {
        val scene = currentScene ?: return
        if (choicesContainer.childCount > 0) return

        val dialogue = scene.dialogues.getOrNull(currentDialogueIndex) ?: return

        if (currentLineIndex < dialogue.lines.lastIndex) {
            currentLineIndex++
            showCurrentLine()

            if (currentLineIndex == dialogue.lines.lastIndex && dialogue.choices.isNotEmpty()) {
                showChoices(dialogue)
            }
        } else {
            handleDialogueEnd(dialogue)
        }
    }

    /**
     * Обробляє кінець Dialogue (останню репліку прочитано):
     * - є choices з текстом → показуємо кнопки вибору
     * - є автоматичний choice (text == "") → виконуємо його одразу, без кнопки
     * - choices відсутні → переходимо до наступного Dialogue / завершення сцени
     */
    private fun handleDialogueEnd(dialogue: Dialogue) {
        when {
            dialogue.choices.any { it.text.isNotEmpty() } -> showChoices(dialogue)
            dialogue.choices.any { it.text.isEmpty() } -> processChoice(dialogue.choices.first { it.text.isEmpty() })
            else -> advanceToNextDialogue()
        }
    }

    /** Переходить до наступного Dialogue в сцені або завершує сцену. */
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
     * Завершує поточну сцену.
     * Якщо у сцени задано nextSceneId — переходить до неї (з урахуванням condition,
     * якщо вона є). Якщо ні — завершує серію.
     */
    private fun handleSceneEnd() {
        val scene = currentScene
        if (scene?.nextSceneId != null) {
            navigateToScene(scene.nextSceneId)
        } else {
            handleEpisodeEnd()
        }
    }

    /**
     * Показує кнопки вибору поточного Dialogue та оновлює індикатор статів.
     * Якщо немає choices з текстом (усі автоматичні) — контейнер ховається,
     * а індикатор статів очищується, щоб не показувати застарілі дані.
     */
    private fun showChoices(dialogue: Dialogue) {
        choicesContainer.removeAllViews()
        val visible = dialogue.choices.filter { it.text.isNotEmpty() }
        if (visible.isEmpty()) {
            choicesContainer.visibility = View.GONE
            statHintTextView.visibility = View.GONE
            return
        }

        choicesContainer.visibility = View.VISIBLE
        updateStatHint(dialogue.choices)
        visible.forEach { choicesContainer.addView(createChoiceButton(it)) }
    }

    /** Створює кнопку вибору з урахуванням її доступності та підказок статів. */
    private fun createChoiceButton(choice: Choice): Button {
        val available = isChoiceAvailable(choice)
        val (mainText, hintText) = buildChoiceText(choice, available)

        return Button(this).apply {
            isSingleLine = false
            maxLines = 5
            gravity = Gravity.CENTER

            if (hintText != null) {
                val fullText = "$mainText\n$hintText"
                val hintRatio = settingsManager.textSize.spSecondary / settingsManager.textSize.sp
                val hintStart = mainText.length + 1
                val spannable = SpannableString(fullText)
                spannable.setSpan(
                    RelativeSizeSpan(hintRatio),
                    hintStart, fullText.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                spannable.setSpan(
                    ForegroundColorSpan(Color.argb(180, 255, 255, 255)),
                    hintStart, fullText.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                text = spannable
            } else {
                text = mainText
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

    /** Перевіряє, чи доступний вибір гравцю за поточними статами та предметами. */
    private fun isChoiceAvailable(choice: Choice): Boolean {
        val statOk = choice.requiredStatId == null ||
                session.getStatScore(choice.requiredStatId) >= (choice.requiredStatValue ?: 0)
        val itemOk = choice.requiredItemId == null || session.hasItem(choice.requiredItemId)
        return statOk && itemOk
    }

    /**
     * Формує текст кнопки вибору.
     *
     * Перше значення пари — основний текст: для недоступних варіантів до нього
     * додаються умови у вигляді "[Потрібно: <стат> X]" / "[Потрібен: <предмет>]".
     *
     * Друге значення — підказка зі змінами статів/стосунків (null, якщо showStatHints
     * вимкнено або змін немає). Підказка відображається меншим напівпрозорим текстом
     * під основним і додається окремим рядком у createChoiceButton.
     */
    private fun buildChoiceText(choice: Choice, available: Boolean): Pair<String, String?> {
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

        if (!settingsManager.showStatHints) return mainText to null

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

        return if (hintParts.isEmpty()) mainText to null
        else mainText to "▸ ${hintParts.joinToString("  ")}"
    }

    /**
     * Обробляє вибір гравця: застосовує зміни статів/стосунків, витрачає потрібний
     * предмет (якщо був), показує сповіщення про зміни та записує вибір у лог.
     *
     * Якщо вибір нагороджує предметом (awardItemId) — перехід до наступної сцени/діалогу
     * відкладається до закриття попапу нагороди (showItemAwardPopup / dismissItemAwardPopup),
     * щоб гравець спершу побачив отриманий предмет на тлі поточної репліки, а вже потім —
     * нову сцену. Якщо предмета немає — перехід відбувається одразу.
     */
    private fun processChoice(choice: Choice) {
        choice.statChanges?.let { session.applyStatChanges(it) }
        choice.relationshipChanges?.let { session.applyRelationshipChanges(it) }
        choice.requiredItemId?.let { session.removeItem(it) }

        if (choice.text.isNotEmpty()) {
            showChoiceResultToast(choice)
            dialogLog.add(DialogLogEntry.PlayerChoice(choice.text))
        }

        choicesContainer.removeAllViews()
        choicesContainer.visibility = View.GONE

        val navigate: () -> Unit = {
            when {
                // Перехід до іншого Dialogue в межах тієї самої сцени
                choice.nextDialogueIndex != null -> {
                    currentDialogueIndex = choice.nextDialogueIndex
                    currentLineIndex = 0
                    displayCurrentDialogue()
                }

                // Динамічний маршрут (фінальні/умовні сцени)
                choice.conditionalRoute != null -> navigateToScene(resolveTargetScene(choice.conditionalRoute))

                // Перехід до конкретної сцени
                choice.nextSceneId != null -> navigateToScene(choice.nextSceneId)

                // Нічого не задано — просто йдемо до наступного Dialogue
                else -> advanceToNextDialogue()
            }
        }

        val itemId = choice.awardItemId
        if (itemId != null) {
            session.addItem(itemId)
            val item = storyContent.storySettings.items.find { it.id == itemId }
            pendingNavigation = navigate
            showItemAwardPopup(item)
        } else {
            navigate()
        }
    }

    /** Визначає ID наступної сцени за динамічним маршрутом (conditionalRoute). */
    private fun resolveTargetScene(routes: ConditionalRoute): String {
        return if (routes.checkOnly != null)
            session.calculateCompanionScene(routes, storyContent.storySettings, routes.checkOnly)
        else
            session.calculateTargetScene(routes, storyContent.storySettings)
    }

    /**
     * Переходить до сцени з заданим id.
     *
     * Пошук сцени відбувається у два кроки:
     * 1. Спочатку шукаємо в поточній серії (currentSeasonId / currentEpisodeId).
     * 2. Якщо не знайдено — шукаємо глобально по всій структурі контенту.
     *    При успіху оновлюємо currentSeasonId / currentEpisodeId, щоб подальша
     *    навігація (умовні переходи, handleEpisodeEnd) працювала відносно
     *    правильного епізоду.
     * 3. Якщо сцена не знайдена ніде — вважаємо, що контент вичерпано, і
     *    завершуємо серію (handleEpisodeEnd), а не показуємо помилку.
     *    Це гарантує, що будь-яка фінальна сцена, незалежно від її позиції
     *    в масиві або розміщення у JSON, коректно завершує гру зі статусом FINISHED.
     *
     * Якщо у сцени задано condition і він не виконується — сцена пропускається,
     * і функція рекурсивно переходить до наступної сцени серії (або завершує серію,
     * якщо наступної сцени немає). Для гравця такий перехід виглядає як звичайний
     * тап-перехід до наступної репліки/сцени, незалежно від того, скільки сцен
     * було пропущено всередині.
     *
     * Прогрес зберігається лише для сцени, яка дійсно відображається (після
     * розв'язання всіх умов), тож save завжди відповідає тому, що бачить гравець.
     *
     * isEpisodeStart: якщо true і сцена відображається — перед нею показується
     * заставка з назвою серії.
     */
    private fun navigateToScene(sceneId: String, isEpisodeStart: Boolean = false) {
        // Крок 1: локальний пошук у поточній серії
        var scene = findScene(currentSeasonId, currentEpisodeId, sceneId)

        // Крок 2: глобальний пошук, якщо локальний не знайшов
        if (scene == null) {
            val location = findSceneGlobally(sceneId)
            if (location != null) {
                currentSeasonId = location.first
                currentEpisodeId = location.second
                scene = location.third
            } else {
                // Крок 3: сцена не знайдена ніде — вважаємо кінцем контенту
                handleEpisodeEnd()
                return
            }
        }

        val condition = scene.condition
        if (condition != null) {
            val currentScore = session.getStatScore(condition.statId)
            val leadingStatId = session.getLeadingStatId()
            val isOnThisPath = leadingStatId == null || leadingStatId == condition.statId

            if (currentScore < condition.minScore || !isOnThisPath) {
                val nextScene = findNextSceneInEpisode(currentSeasonId, currentEpisodeId, sceneId)
                if (nextScene != null) navigateToScene(nextScene.id, isEpisodeStart)
                else handleEpisodeEnd()
                return
            } else {
                val statDisplayName = storyContent.storySettings.stats
                    .find { it.id == condition.statId }?.displayName ?: condition.statId
                showSecretSceneNotification("✦ Шлях $statDisplayName")
            }
        }

        saveProgress(scene.id)

        if (isEpisodeStart) {
            val episodeTitle = storyContent.seasons.find { it.id == currentSeasonId }
                ?.episodes?.find { it.id == currentEpisodeId }?.title.orEmpty()
            if (episodeTitle.isNotEmpty()) {
                showEpisodeTitle(episodeTitle) { displayScene(scene) }
                return
            }
        }

        displayScene(scene)
    }

    /**
     * Завершує поточну серію: переходить до наступної серії сезону, до першої серії
     * наступного сезону, або (якщо це остання серія останнього сезону) позначає
     * історію як повністю пройдену.
     *
     * Реальне відображення першої сцени наступної серії/сезону відбувається при
     * наступному запуску GameActivity через restoreProgress.
     *
     * Усі три гілки явно зберігають потрібний стан і викликають returnToMenu() —
     * а не exitGameWithResult() — щоб уникнути повторного збереження, яке
     * перезаписало б щойно збережений прогрес.
     */
    private fun handleEpisodeEnd() {
        val currentSeason = storyContent.seasons.find { it.id == currentSeasonId } ?: return
        val episodeIndex = currentSeason.episodes.indexOfFirst { it.id == currentEpisodeId }

        // Наступна серія в цьому ж сезоні
        if (episodeIndex in 0 until currentSeason.episodes.lastIndex) {
            val nextEpisode = currentSeason.episodes[episodeIndex + 1]
            currentEpisodeId = nextEpisode.id
            nextEpisode.scenes.firstOrNull()?.let { saveProgress(it.id) }
            returnToMenu()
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
            returnToMenu()
            return
        }

        // Остання серія останнього сезону — позначаємо як FINISHED.
        // returnToMenu() не чіпає SharedPreferences, тому FINISHED-збереження
        // залишається чинним незалежно від того, яка фінальна сцена була активна.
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
        returnToMenu()
    }

    /** Зберігає поточний прогрес (сцену, стати, предмети, стосунки, номери сезону/серії). */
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

    /** Номер поточного сезону (з 1) для відображення в меню. */
    private fun currentSeasonNumber(): Int {
        val index = storyContent.seasons.indexOfFirst { it.id == currentSeasonId }
        return if (index >= 0) index + 1 else 1
    }

    /** Номер поточної серії в межах сезону (з 1) для відображення в меню. */
    private fun currentEpisodeNumber(): Int {
        val season = storyContent.seasons.find { it.id == currentSeasonId } ?: return 1
        val index = season.episodes.indexOfFirst { it.id == currentEpisodeId }
        return if (index >= 0) index + 1 else 1
    }

    /** Знаходить сцену за id у вказаній серії. */
    private fun findScene(seasonId: String, episodeId: String, sceneId: String): Scene? {
        return storyContent.seasons.find { it.id == seasonId }
            ?.episodes?.find { it.id == episodeId }
            ?.scenes?.find { it.id == sceneId }
    }

    /** Повертає першу сцену вказаної серії. */
    private fun findFirstSceneInEpisode(seasonId: String, episodeId: String): Scene? {
        return storyContent.seasons.find { it.id == seasonId }
            ?.episodes?.find { it.id == episodeId }
            ?.scenes?.firstOrNull()
    }

    /** Повертає наступну сцену в серії після вказаної (null, якщо вказана сцена остання чи не знайдена). */
    private fun findNextSceneInEpisode(seasonId: String, episodeId: String, currentSceneId: String): Scene? {
        val scenes = storyContent.seasons.find { it.id == seasonId }
            ?.episodes?.find { it.id == episodeId }
            ?.scenes ?: return null

        val index = scenes.indexOfFirst { it.id == currentSceneId }
        return if (index in 0 until scenes.lastIndex) scenes[index + 1] else null
    }

    /**
     * Шукає сцену за id по всій структурі контенту (всі сезони, всі серії).
     * Повертає Triple(seasonId, episodeId, scene) або null, якщо сцену не знайдено ніде.
     *
     * Використовується як резервний крок у navigateToScene, коли локальний пошук
     * в поточному епізоді не дав результату — наприклад, якщо фінальні сцени
     * розміщені поза поточною серією або порядок сцен у масиві змінився.
     */
    private fun findSceneGlobally(sceneId: String): Triple<String, String, Scene>? {
        for (season in storyContent.seasons) {
            for (episode in season.episodes) {
                val scene = episode.scenes.find { it.id == sceneId }
                if (scene != null) return Triple(season.id, episode.id, scene)
            }
        }
        return null
    }

    /**
     * Показує заставку з назвою серії на весь екран.
     * На час показу приховує textContainer, щоб текстова панель не просвічувала
     * крізь напівпрозорий фон заставки.
     *
     * Заставка зникає по тапу (на саму заставку чи будь-де на екрані) або
     * автоматично через 3 секунди, після чого викликається onDismiss().
     */
    private fun showEpisodeTitle(title: String, onDismiss: () -> Unit) {
        textContainer.visibility = View.INVISIBLE

        episodeTitleOverlay.text = title
        episodeTitleOverlay.visibility = View.VISIBLE
        episodeTitleOverlay.alpha = 0f
        episodeTitleOverlay.animate().alpha(1f).setDuration(400).start()

        val dismiss = {
            hideEpisodeTitleHandler.removeCallbacksAndMessages(null)
            setupClickListeners()
            episodeTitleOverlay.setOnClickListener(null)
            textContainer.visibility = View.VISIBLE
            onDismiss()
            episodeTitleOverlay.animate().alpha(0f).setDuration(300).withEndAction {
                episodeTitleOverlay.visibility = View.GONE
            }.start()
        }

        episodeTitleOverlay.setOnClickListener { dismiss() }
        viewTapTarget.setOnClickListener { dismiss() }
        hideEpisodeTitleHandler.postDelayed({ dismiss() }, 3000)
    }

    /**
     * Спливаюче повідомлення зі змінами статів та стосунків після вибору гравця.
     * Показує українські назви статів/персонажів та зникає через 2 секунди.
     */
    private fun showChoiceResultToast(choice: Choice) {
        val parts = mutableListOf<String>()

        choice.statChanges?.forEach { (statId, v) ->
            if (v != 0) {
                val name = storyContent.storySettings.stats.find { it.id == statId }?.displayName ?: statId
                parts.add("${if (v > 0) "+$v" else "$v"} $name")
            }
        }
        choice.relationshipChanges?.forEach { (charId, v) ->
            if (v != 0) {
                val name = storyContent.storySettings.characters.find { it.id == charId }?.name ?: charId
                parts.add("${if (v > 0) "+$v" else "$v"} ♥ $name")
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
     * Popup з отриманим предметом: зображення (item_{imageName}, або {imageName},
     * або системна заглушка) і назва предмета.
     *
     * Після того як popup зникає — по тапу гравця (dismissItemAwardPopup) або
     * автоматично через 2.5 секунди — виконується перехід, відкладений у
     * pendingNavigation (див. processChoice).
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
                .withEndAction {
                    itemAwardOverlay.visibility = View.GONE
                    proceedAfterItemPopup()
                }.start()
        }, 2500)
    }

    /** Закриває popup отриманого предмета по тапу гравця і продовжує перехід до наступної сцени/діалогу. */
    private fun dismissItemAwardPopup() {
        hideItemHandler.removeCallbacksAndMessages(null)
        itemAwardOverlay.animate().alpha(0f).setDuration(200)
            .withEndAction {
                itemAwardOverlay.visibility = View.GONE
                proceedAfterItemPopup()
            }.start()
    }

    /** Виконує перехід до наступної сцени/діалогу, відкладений на час показу popup-у предмета. */
    private fun proceedAfterItemPopup() {
        val navigate = pendingNavigation
        pendingNavigation = null
        navigate?.invoke()
    }

    /** Показує банер "✦ Шлях {назва стату}" при активації умовної (таємної) сцени. Зникає через 2.5 секунди. */
    private fun showSecretSceneNotification(text: String) {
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
     * Оновлює індикатор поточних значень статів, від яких залежать видимі вибори
     * (показується лише якщо в налаштуваннях увімкнено showStatHints).
     */
    private fun updateStatHint(choices: List<Choice>) {
        if (!settingsManager.showStatHints) {
            statHintTextView.visibility = View.GONE
            return
        }

        val activeStatIds = choices.mapNotNull { it.requiredStatId }.distinct()
        if (activeStatIds.isEmpty()) {
            statHintTextView.visibility = View.GONE
            return
        }

        statHintTextView.text = activeStatIds.joinToString(", ") { statId ->
            val name = storyContent.storySettings.stats.find { it.id == statId }?.displayName ?: statId
            "$name: ${session.getStatScore(statId)}"
        }
        statHintTextView.visibility = View.VISIBLE
    }

    /** Показує повний лог діалогу поточної серії та прокручує його до останнього запису. */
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

        dialogLogScrollView.post { dialogLogScrollView.fullScroll(View.FOCUS_DOWN) }
    }

    /** Закриває лог діалогу і повертає кнопку його відкриття. */
    private fun hideDialogLog() {
        dialogLogOverlay.visibility = View.GONE
        buttonOpenLog.visibility = View.VISIBLE
    }

    /**
     * Повертає гравця в головне меню, передаючи STORY_ID, щоб меню могло одразу
     * відкрити деталі історії. Не зберігає прогрес — викликайте лише після того,
     * як прогрес вже збережено явно.
     */
    private fun returnToMenu() {
        val resultIntent = Intent().apply {
            putExtra(IntentKeys.STORY_ID, currentStoryId)
        }
        setResult(RESULT_OK, resultIntent)
        finish()
    }

    /**
     * Зберігає прогрес для поточної (реально показаної) сцени і повертає гравця
     * в головне меню. Використовується лише для виходу гравця вручну (кнопка / жест "Назад").
     */
    private fun exitGameWithResult() {
        currentScene?.id?.let { saveProgress(it) }
        returnToMenu()
    }

    /** Скасовує всі відкладені анімації/таймери, щоб вони не виконувались на знищеному екрані. */
    override fun onDestroy() {
        super.onDestroy()
        hideResultHandler.removeCallbacksAndMessages(null)
        hideSecretHandler.removeCallbacksAndMessages(null)
        hideItemHandler.removeCallbacksAndMessages(null)
        hideEpisodeTitleHandler.removeCallbacksAndMessages(null)
    }
}