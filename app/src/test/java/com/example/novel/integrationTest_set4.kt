package com.example.novel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.novel.data.*
import com.example.novel.save.SaveData
import com.example.novel.save.SaveManager
import com.example.novel.utils.AssetUtils
import com.example.novel.utils.SettingsManager
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Інтеграційні тести — Збірка 4: Повна інтеграція всіх компонентів.
 *
 * Мета збірки: наскрізний сценарій від завантаження контенту до запису прогресу,
 * що охоплює всі рівні стеку без UI (зосереджено на логіці, не на відображенні).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class integrationTest_set4 {

    private lateinit var context: Context
    private lateinit var session: PlayerSession
    private lateinit var saveManager: SaveManager
    private lateinit var settingsManager: SettingsManager
    private lateinit var storyRepository: StoryRepository

    // ── Тестовий JSON з одним сезоном, двома серіями, двома сценами ─────────

    private val storyId = "story_space"

    private val testStoryJson = """
        {
          "storySettings": {
            "stats": [
              { "id": "wisdom",  "displayName": "Мудрість",   "passingScore": 5 },
              { "id": "courage", "displayName": "Хоробрість", "passingScore": 5 }
            ],
            "hasBalanceEnding": true,
            "characters": [
              { "id": "alice", "name": "Аліса", "type": "COMPANION", "imageName": "alice" }
            ],
            "items": [
              { "id": "key", "displayName": "Ключ", "imageName": "item_key" }
            ]
          },
          "seasons": [
            {
              "id": "season_1",
              "episodes": [
                {
                  "id": "ep_1",
                  "title": "Перша серія",
                  "scenes": [
                    {
                      "id": "scene_intro",
                      "backgroundImageName": "bg_space",
                      "dialogues": [
                        {
                          "lines": [{ "characterId": null, "text": "Темрява навкруги." }],
                          "choices": [
                            {
                              "text": "Озирнутись",
                              "nextSceneId": "scene_corridor",
                              "statChanges": { "wisdom": 2 }
                            }
                          ]
                        }
                      ]
                    },
                    {
                      "id": "scene_corridor",
                      "backgroundImageName": "bg_corridor",
                      "dialogues": [
                        {
                          "lines": [{ "characterId": "alice", "text": "Тут є ключ!" }],
                          "choices": [
                            {
                              "text": "Взяти ключ",
                              "nextSceneId": "scene_exit",
                              "awardItemId": "key",
                              "statChanges": { "courage": 1 }
                            }
                          ]
                        }
                      ]
                    }
                  ]
                },
                {
                  "id": "ep_2",
                  "title": "Друга серія",
                  "scenes": [
                    {
                      "id": "scene_exit",
                      "backgroundImageName": "bg_exit",
                      "dialogues": [
                        {
                          "lines": [{ "characterId": null, "text": "Вихід знайдено!" }],
                          "choices": [
                            {
                              "text": "",
                              "nextSceneId": "ending_route",
                              "conditionalRoute": {
                                "defaultSceneId": "ending_default",
                                "prefix": "ending_"
                              }
                            }
                          ]
                        }
                      ]
                    }
                  ]
                }
              ]
            }
          ]
        }
    """.trimIndent()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("game_saves", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit().clear().commit()

        session = PlayerSession()
        saveManager = SaveManager(context)
        settingsManager = SettingsManager(context)
        storyRepository = StoryRepository(context)

        mockkObject(AssetUtils)
        every { AssetUtils.loadJsonFromAssets(any(), "$storyId.json") } returns testStoryJson
    }

    @After
    fun tearDown() {
        unmockkObject(AssetUtils)
    }

    /** Завантажує тестовий StoryContent через реальний StoryRepository (з мок-асетом). */
    private fun loadContent(): StoryContent =
        storyRepository.loadStoryContent(storyId)
            ?: throw AssertionError("StoryContent не завантажився")

    /** Симулює processChoice() з GameActivity. */
    private fun processChoice(choice: Choice) {
        choice.statChanges?.let { session.applyStatChanges(it) }
        choice.relationshipChanges?.let { session.applyRelationshipChanges(it) }
        choice.awardItemId?.let { session.addItem(it) }
    }

    /** Будує SaveData з поточного стану сесії та позиції. */
    private fun buildSaveData(
        seasonId: String, episodeId: String, sceneId: String,
        seasonNum: Int, episodeNum: Int
    ) = SaveData(
        currentSeasonId = seasonId,
        currentEpisodeId = episodeId,
        currentSceneId = sceneId,
        currentSeasonNumber = seasonNum,
        currentEpisodeNumber = episodeNum,
        stats = session.getAllStats(),
        items = session.getAllItems(),
        relationships = session.getAllRelationships()
    )

    /**
     * TC-INT4-01: Немає збереження → перша сцена першого епізоду першого сезону.
     */
    @Test
    fun `TC_INT4_01 fresh start without save begins at first scene of first episode`() {
        assertFalse("Збереження ще немає", saveManager.hasSave(storyId))

        val content = loadContent()
        val firstSeason = content.seasons.first()
        val firstEpisode = firstSeason.episodes.first()
        val firstScene = firstEpisode.scenes.first()

        assertEquals("season_1", firstSeason.id)
        assertEquals("ep_1", firstEpisode.id)
        assertEquals("scene_intro", firstScene.id)
    }

    /**
     * TC-INT4-02: Є збереження → PlayerSession відновлює стан,
     * поточна сцена береться з SaveData.
     */
    @Test
    fun `TC_INT4_02 restore from save restores PlayerSession state and scene position`() {
        val saveData = SaveData(
            currentSeasonId = "season_1",
            currentEpisodeId = "ep_1",
            currentSceneId = "scene_corridor",
            currentSeasonNumber = 1,
            currentEpisodeNumber = 1,
            stats = mapOf("wisdom" to 3),
            items = listOf("key"),
            relationships = mapOf("alice" to 5)
        )
        saveManager.saveGame(storyId, saveData)

        // GameActivity відновлює сесію із SaveData
        val loaded = saveManager.loadGame(storyId)!!
        session.restoreSession(loaded.stats, loaded.items, loaded.relationships)

        assertEquals("поточна сцена", "scene_corridor", loaded.currentSceneId)
        assertEquals("wisdom відновлено", 3, session.getStatScore("wisdom"))
        assertTrue("key у інвентарі", session.hasItem("key"))
        assertEquals("alice відновлено", 5, session.getAllRelationships()["alice"])
    }

    /**
     * TC-INT4-03: SaveData містить sceneId, якого немає у поточному епізоді →
     * GameActivity повертається до першої сцени епізоду (fallback).
     */
    @Test
    fun `TC_INT4_03 invalid saved sceneId falls back to first scene of episode`() {
        val content = loadContent()
        val episode = content.seasons.first().episodes.first()

        val invalidSceneId = "scene_does_not_exist"
        val currentScene = episode.scenes.find { it.id == invalidSceneId }
            ?: episode.scenes.first()

        assertEquals("fallback до першої сцени", "scene_intro", currentScene.id)
    }

    /**
     * TC-INT4-04: Досягнуто кінця ep_1 (не останній епізод) →
     * SaveData записується з наступним episodeId (ep_2), hasSave == true.
     */
    @Test
    fun `TC_INT4_04 end of non-last episode saves progress with next episode id`() {
        val content = loadContent()
        val season = content.seasons.first()
        val episode1 = season.episodes[0]
        val episode2 = season.episodes[1]

        // Симулюємо вибори в ep_1
        val choice = episode1.scenes[0].dialogues[0].choices[0]
        processChoice(choice)   // wisdom+2

        // Кінець ep_1 → зберігаємо прогрес із початком ep_2
        val saveData = buildSaveData(
            seasonId   = season.id,
            episodeId  = episode2.id,
            sceneId    = episode2.scenes.first().id,
            seasonNum  = 1,
            episodeNum = 2
        )
        saveManager.saveGame(storyId, saveData)

        assertTrue("Збереження існує", saveManager.hasSave(storyId))
        val loaded = saveManager.loadGame(storyId)!!
        assertEquals("ep_2 збережено", "ep_2", loaded.currentEpisodeId)
        assertEquals("Серія 2 у SaveData", 2, loaded.currentEpisodeNumber)
        assertEquals("wisdom збережено", 2, loaded.stats["wisdom"])
    }

    /**
     * TC-INT4-05: Досягнуто кінця останнього епізоду (ep_2) →
     * SaveData зберігається з currentSeasonId == "FINISHED".
     */
    @Test
    fun `TC_INT4_05 end of last episode saves FINISHED marker`() {
        val content = loadContent()
        val season = content.seasons.first()

        // Симулюємо завершення останнього епізоду
        val finishedSave = buildSaveData(
            seasonId = "FINISHED",
            episodeId = season.episodes.last().id,
            sceneId = "scene_exit",
            seasonNum = 1,
            episodeNum = season.episodes.size
        )
        saveManager.saveGame(storyId, finishedSave)

        val loaded = saveManager.loadGame(storyId)!!
        assertEquals("Маркер FINISHED", "FINISHED", loaded.currentSeasonId)
    }

    /**
     * TC-INT4-06: Гравець тапає «Назад» посеред ep_1 →
     * SaveManager зберігає поточний стан сесії та позицію.
     */
    @Test
    fun `TC_INT4_06 back button during episode saves current session state to SaveManager`() {
        val content = loadContent()
        val season = content.seasons.first()
        val episode = season.episodes.first()

        // Один вибір під час гри
        processChoice(episode.scenes[0].dialogues[0].choices[0])   // wisdom+2

        // GameActivity.onBackPressed() → зберігаємо поточний стан
        val saveData = buildSaveData(
            seasonId = season.id,
            episodeId = episode.id,
            sceneId = episode.scenes[0].id,
            seasonNum = 1,
            episodeNum = 1
        )
        saveManager.saveGame(storyId, saveData)

        val loaded = saveManager.loadGame(storyId)!!
        assertEquals("Поточна сцена збережена", episode.scenes[0].id, loaded.currentSceneId)
        assertEquals("Стати збережені", 2, loaded.stats["wisdom"])
    }

    /**
     * TC-INT4-07: SettingsManager.textSize == LARGE →
     * spTitle == 21.5f, sp == 19f (значення, що використовуються у GameActivity
     * для масштабування TextView діалогу).
     */
    @Test
    fun `TC_INT4_07 SettingsManager LARGE provides correct sp values for GameActivity dialogue`() {
        settingsManager.textSize = SettingsManager.TextSize.LARGE
        val ts = settingsManager.textSize

        assertEquals("spTitle для LARGE", 21.5f, ts.spTitle, 0.001f)
        assertEquals("sp для LARGE", 19f,   ts.sp, 0.001f)
    }

    /**
     * TC-INT4-08: SettingsManager.showStatHints == true →
     * Вибір із statChanges відображає підказку зі змінами (+2 Мудрість).
     */
    @Test
    fun `TC_INT4_08 showStatHints true shows stat change hint text on choice button`() {
        settingsManager.showStatHints = true
        val content = loadContent()

        val choice = content.seasons.first().episodes.first().scenes.first()
            .dialogues.first().choices.first()

        // Симулюємо побудову підказки GameActivity
        val hint = if (settingsManager.showStatHints && !choice.statChanges.isNullOrEmpty()) {
            choice.statChanges!!.entries.joinToString("  ") { (statId, delta) ->
                val displayName = content.storySettings.stats
                    .find { it.id == statId }?.displayName ?: statId
                "${if (delta >= 0) "+" else ""}$delta $displayName"
            }
        } else {
            ""
        }

        assertTrue("Підказка не пуста", hint.isNotEmpty())
        assertTrue("Підказка містить +2", hint.contains("+2"))
        assertTrue("Підказка містить назву стату", hint.contains("Мудрість"))
    }

    /**
     * TC-INT4-09: SettingsManager.showStatHints == false →
     * підказка не генерується (порожній рядок).
     */
    @Test
    fun `TC_INT4_09 showStatHints false shows no hint text on choice button`() {
        settingsManager.showStatHints = false
        val content = loadContent()

        val choice = content.seasons.first().episodes.first().scenes.first()
            .dialogues.first().choices.first()

        val hint = if (settingsManager.showStatHints && !choice.statChanges.isNullOrEmpty()) {
            choice.statChanges!!.entries.joinToString("  ") { (statId, delta) ->
                "${if (delta >= 0) "+" else ""}$delta $statId"
            }
        } else {
            ""
        }

        assertTrue("Підказка пуста коли showStatHints=false", hint.isEmpty())
    }
}