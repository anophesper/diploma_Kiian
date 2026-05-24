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
import androidx.appcompat.app.AlertDialog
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
import com.example.novel.save.ProgressSnapshot
import com.example.novel.save.ResetBottomSheet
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
    /** Кнопка скидання прогресу під час гри */
    private lateinit var resetInGameButton: Button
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

    /**
     * Знімки стану гравця на початку кожної серії.
     * Ключ: "$seasonId/$episodeId". Заповнюється автоматично при переході до нової серії.
     */
    private val episodeSnapshots = mutableMapOf<String, ProgressSnapshot>()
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
        resetInGameButton = findViewById(R.id.buttonResetInGame)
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
        /** Натискання будь-де на оверлей логу закриває його */
        dialogLogOverlay.setOnClickListener { hideDialogLog() }
        exitToMenuButton.setOnClickListener { finish() }
        resetInGameButton.setOnClickListener { showInGameResetDialog() }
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
            /** Відновлюємо накопичені знімки серій із збереження */
            episodeSnapshots.putAll(saveData.episodeSnapshots)
            restoreSavedProgress(saveData)
        } else {
            val firstSeason = storyContent.seasons.firstOrNull()
            val firstEpisode = firstSeason?.episodes?.firstOrNull()
            val firstScene = firstEpisode?.scenes?.firstOrNull()

            if (firstSeason != null && firstEpisode != null && firstScene != null) {
                currentSeasonId = firstSeason.id
                currentEpisodeId = firstEpisode.id
                /** Знімок перед першою серією — порожній стан */
                saveEpisodeSnapshot()
                displayScene(firstScene)
            } else {
                Toast.makeText(this, "Помилка структури історії", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    /**
     * Відновлює стан сесії та відображає потрібну сцену після завантаження збереження.
     * Якщо збереження містить маркер скидання — відкриває першу сцену серії.
     */
    private fun restoreSavedProgress(saveData: SaveData) {
        session.restoreSession(
            restoredStats         = saveData.stats,
            restoredItems         = saveData.items,
            restoredRelationships = saveData.relationships
        )

        val isResetEntry = saveData.currentSceneId.startsWith("RESET_TO_")

        val targetScene = if (isResetEntry) {
            /** Після скидання — починаємо з першої сцени серії */
            storyContent.seasons
                .find { it.id == currentSeasonId }
                ?.episodes?.find { it.id == currentEpisodeId }
                ?.scenes?.firstOrNull()
        } else {
            storyContent.seasons
                .find { it.id == currentSeasonId }
                ?.episodes?.find { it.id == currentEpisodeId }
                ?.scenes?.find { it.id == saveData.currentSceneId }
        }

        if (targetScene != null) {
            displayScene(targetScene)
        } else {
            navigateToScene(saveData.currentSceneId)
        }
    }

    /**
     * Зберігає знімок поточного стану гравця як точку початку активної серії.
     * Знімок використовується для відновлення стану при скиданні серії або сезону.
     * Викликається перед переходом до кожної нової серії.
     */
    private fun saveEpisodeSnapshot() {
        episodeSnapshots[snapshotKey(currentSeasonId, currentEpisodeId)] = ProgressSnapshot(
            stats         = session.getAllStats(),
            items         = session.getAllItems(),
            relationships = session.getAllRelationships()
        )
    }

    /** Формує ключ знімку у форматі "seasonId/episodeId" */
    private fun snapshotKey(seasonId: String, episodeId: String) = "$seasonId/$episodeId"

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
        updateDialogueUI()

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
     * Оновлює текст діалогу, спрайти персонажів і додає поточну репліку до логу.
     */
    private fun updateDialogueUI() {
        val scene = currentScene ?: return
        if (scene.dialogue.isEmpty() || currentLineIndex >= scene.dialogue.size) return

        val currentLine = scene.dialogue[currentLineIndex]
        storyTextView.text = currentLine.text

        /** Визначаємо ім'я для логу */
        val speakerName = when {
            currentLine.characterId == null -> "Автор"
            else -> storyContent.storySettings.characters
                .find { it.id == currentLine.characterId }?.name
                ?: currentLine.characterName
                ?: currentLine.characterId
        }
        dialogLog.add(DialogLogEntry.Line(speakerName ?: "Автор", currentLine.text))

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

    /** Відображає персонажа і його спрайт. MC — справа, всі інші — зліва. */
    @SuppressLint("DiscouragedApi")
    private fun showCharacter(character: StoryCharacter) {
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
            updateDialogueUI()

            if (currentLineIndex == scene.dialogue.lastIndex  && scene.choices.isNotEmpty()) {
                showChoices(scene)
            }
        } else if (scene.choices.isEmpty()) {
            handleEpisodeEnd()
        }
    }

    /**
     * Відображає кнопки вибору поточної сцени та оновлює індикатор статів.
     */
    private fun showChoices(scene: Scene) {
        choicesContainer.removeAllViews()
        if (scene.choices.isEmpty()) return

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
        var text = choice.text

        if (choice.requiredStatName != null) {
            text += " [Потрібно: " + "${choice.requiredStatName} " + "${choice.requiredStatValue}]"
        }

        if (choice.requiredItem != null) {
            text += " [Потрібен предмет: " + "${choice.requiredItem}]"
        }

        return text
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
        showChoiceResultToast(choice)
        dialogLog.add(DialogLogEntry.PlayerChoice(choice.text))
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
        val scene = storyContent.seasons
            .find { it.id == currentSeasonId }
            ?.episodes?.find { it.id == currentEpisodeId }
            ?.scenes?.find { it.id == sceneId }

        if (scene != null) {
            displayScene(scene)
        } else {
            Toast.makeText(this, "Помилка: сцену $sceneId не знайдено", Toast.LENGTH_SHORT).show()
        }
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

        /** Є наступна серія в поточному сезоні */
        if (currentEpisodeIndex != -1 && currentEpisodeIndex < currentSeason.episodes.lastIndex) {
            val nextEpisode = currentSeason.episodes[currentEpisodeIndex + 1]
            val firstScene = nextEpisode.scenes.firstOrNull()

            currentEpisodeId = nextEpisode.id
            /** Знімок стану перед початком нової серії */
            saveEpisodeSnapshot()
            if (firstScene != null) saveProgress(firstScene.id)

            Toast.makeText(this, "Серію завершено! Прогрес збережено.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val currentSeasonIndex = storyContent.seasons.indexOfFirst { it.id == currentSeasonId }

        /** Є наступний сезон */
        if (currentSeasonIndex != -1 && currentSeasonIndex < storyContent.seasons.lastIndex) {
            val nextSeason = storyContent.seasons[currentSeasonIndex + 1]
            val firstEpisode = nextSeason.episodes.firstOrNull()
            val firstScene = firstEpisode?.scenes?.firstOrNull()

            currentSeasonId = nextSeason.id
            if (firstEpisode != null) currentEpisodeId = firstEpisode.id

            /** Знімок стану перед початком нового сезону (і нової серії) */
            saveEpisodeSnapshot()
            if (firstScene != null) saveProgress(firstScene.id)

            Toast.makeText(this, "Сезон завершено! Перехід до нового сезону.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        /** Гравець пройшов усю історію */
        saveManager.saveGame(
            currentStoryId,
            SaveData(
                currentSeasonId  = "FINISHED",
                currentEpisodeId = "FINISHED",
                currentSceneId   = "FINISHED",
                stats            = session.getAllStats(),
                items            = session.getAllItems(),
                relationships    = session.getAllRelationships(),
                episodeSnapshots = episodeSnapshots.toMap()
            )
        )

        Toast.makeText(this, "Вітаємо! Ви повністю пройшли історію!", Toast.LENGTH_LONG).show()
        finish()
    }

    /**
     * Автоматично зберігає поточний прогрес разом із усіма знімками серій.
     */
    private fun saveProgress(sceneId: String) {
        saveManager.saveGame(
            currentStoryId,
            SaveData(
                currentSeasonId  = currentSeasonId,
                currentEpisodeId = currentEpisodeId,
                currentSceneId   = sceneId,
                stats            = session.getAllStats(),
                items            = session.getAllItems(),
                relationships    = session.getAllRelationships(),
                episodeSnapshots = episodeSnapshots.toMap()
            )
        )
    }

    /**
     * Показує компактний AlertDialog з трьома варіантами скидання прогресу.
     *
     * Логіка активності кнопок:
     * - "Скинути серію" — активна тільки якщо серія ще не завершена
     *   (знімок є і поточна сцена не є першою сценою після переходу)
     * - "Скинути сезон" — завжди активна
     * - "Скинути все"   — завжди активна
     */
    private fun showInGameResetDialog() {
        val save = saveManager.loadGame(currentStoryId) ?: return
        val dialogView = layoutInflater.inflate(R.layout.dialog_reset_ingame, null)
        val dialog = AlertDialog.Builder(this).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val btnEpisode = dialogView.findViewById<Button>(R.id.buttonResetEpisode)
        val btnSeason = dialogView.findViewById<Button>(R.id.buttonResetSeason)
        val btnAll = dialogView.findViewById<Button>(R.id.buttonResetAll)

        /**
         * Серію можна скинути лише якщо гравець вже зробив хоч один хід у ній.
         * Ознака: знімок є, але поточна сцена — не перша в серії.
         */
        val episodeKey    = snapshotKey(currentSeasonId, currentEpisodeId)
        val hasSnapshot   = save.episodeSnapshots.containsKey(episodeKey)
        val firstSceneId  = storyContent.seasons
            .find { it.id == currentSeasonId }
            ?.episodes?.find { it.id == currentEpisodeId }
            ?.scenes?.firstOrNull()?.id
        val isAtFirstScene = save.currentSceneId == firstSceneId

        /** Кнопка "Скинути серію" неактивна якщо серія щойно розпочалась або ми на першій сцені */
        val episodeResetEnabled = hasSnapshot && !isAtFirstScene
        btnEpisode.isEnabled = episodeResetEnabled
        btnEpisode.alpha     = if (episodeResetEnabled) 1.0f else 0.4f

        btnEpisode.setOnClickListener {
            dialog.dismiss()
            applyInGameReset(ResetBottomSheet.ResetType.EPISODE, save)
        }
        btnSeason.setOnClickListener {
            dialog.dismiss()
            applyInGameReset(ResetBottomSheet.ResetType.SEASON, save)
        }
        btnAll.setOnClickListener {
            dialog.dismiss()
            saveManager.clearSave(currentStoryId)
            finish()
        }

        dialog.show()
    }

    /**
     * Застосовує скидання серії або сезону безпосередньо під час гри:
     * відновлює стан сесії зі знімку та перезавантажує першу сцену без виходу в меню.
     */
    private fun applyInGameReset(resetType: ResetBottomSheet.ResetType, save: SaveData) {
        when (resetType) {
            ResetBottomSheet.ResetType.EPISODE -> {
                val key      = snapshotKey(currentSeasonId, currentEpisodeId)
                val snapshot = save.episodeSnapshots[key] ?: return
                session.restoreSession(snapshot.stats, snapshot.items, snapshot.relationships)
                /** Знімок не чіпаємо — лишається для повторних скидань цієї серії */
            }

            ResetBottomSheet.ResetType.SEASON -> {
                val firstKey = save.episodeSnapshots.keys
                    .filter { it.startsWith("$currentSeasonId/") }
                    .minOrNull() ?: return
                val snapshot       = save.episodeSnapshots[firstKey] ?: return
                val firstEpisodeId = firstKey.substringAfter("/")

                session.restoreSession(snapshot.stats, snapshot.items, snapshot.relationships)
                currentEpisodeId = firstEpisodeId

                /** Прибираємо знімки серій поточного сезону крім першої (вона лишається точкою відновлення) */
                val updatedSnapshots = save.episodeSnapshots.filterKeys {
                    !it.startsWith("$currentSeasonId/") || it == firstKey
                }
                episodeSnapshots.clear()
                episodeSnapshots.putAll(updatedSnapshots)
            }

            ResetBottomSheet.ResetType.ALL -> {
                saveManager.clearSave(currentStoryId)
                finish()
                return
            }
        }

        /** Знаходимо першу сцену відповідної серії та перезавантажуємо її */
        val firstScene = storyContent.seasons
            .find { it.id == currentSeasonId }
            ?.episodes?.find { it.id == currentEpisodeId }
            ?.scenes?.firstOrNull() ?: return

        dialogLog.clear()
        saveProgress(firstScene.id)
        displayScene(firstScene)
    }

    /**
     * Показує коротке сповіщення зверху екрана про бонуси від вибору.
     * Автоматично зникає через 2 секунди з плавним fade-out.
     * Не показується якщо вибір не дав жодних змін.
     */
    private fun showChoiceResultToast(choice: Choice) {
        val parts = mutableListOf<String>()
        choice.statChanges?.forEach         { (stat, v) -> if (v != 0) parts.add("$stat ${if (v > 0) "+$v" else "$v"}") }
        choice.relationshipChanges?.forEach { (char, v) -> if (v != 0) parts.add("♥ $char ${if (v > 0) "+$v" else "$v"}") }
        choice.awardItem?.let { parts.add("Отримано: $it") }

        if (parts.isEmpty()) return

        choiceResultTextView.text       = parts.joinToString("  •  ")
        choiceResultTextView.visibility = View.VISIBLE
        choiceResultTextView.alpha      = 1f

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
        val requiredStats = choices.mapNotNull { it.requiredStatName }.distinct()

        if (requiredStats.isEmpty()) {
            statHintTextView.visibility = View.GONE
            return
        }

        /** Формуємо рядок виду "scout: 3  nature: 1" для всіх задіяних статів */
        val hintsText = requiredStats.joinToString("   ") { stat ->
            "$stat: ${session.getStatScore(stat)}"
        }
        statHintTextView.text       = hintsText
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
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    /** Закриває оверлей логу і повертає кнопку відкриття. */
    private fun hideDialogLog() {
        dialogLogOverlay.visibility = View.GONE
        buttonOpenLog.visibility = View.VISIBLE
    }
}