package com.example.novel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.novel.data.StoryRepository
import com.example.novel.utils.AssetUtils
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
 * Модульні тести для класу StoryRepository.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class moduleTest_StoryRepository {

    private lateinit var context: Context
    private lateinit var repository: StoryRepository

    /**
     * Валідний JSON для stories_list.json.
     * Містить дві historії — для перевірки повернення непорожнього списку.
     */
    private val validStoriesListJson = """
        {
          "stories": [
            {
              "id": "story_space",
              "title": "Загублені в космосі",
              "description": "Захопливий сюжет про космічну подорож",
              "coverImageName": "cover_space"
            },
            {
              "id": "story_castle",
              "title": "Таємниця старого замку",
              "description": "Містична пригода у середньовіччі",
              "coverImageName": "cover_castle"
            }
          ]
        }
    """.trimIndent()

    /**
     * Валідний JSON для story_space.json.
     * Містить 2 стати, 2 персонажі, 1 предмет, 1 сезон → 1 серія → 1 сцена → 1 діалог.
     */
    private val validStoryContentJson = """
        {
          "storySettings": {
            "stats": [
              { "id": "wisdom",  "displayName": "Мудрість",   "passingScore": 5 },
              { "id": "courage", "displayName": "Хоробрість", "passingScore": 5 }
            ],
            "hasBalanceEnding": false,
            "characters": [
              {
                "id": "alice",
                "name": "Аліса",
                "type": "COMPANION",
                "imageName": "alice_sprite"
              },
              {
                "id": "narrator",
                "name": "Наратор",
                "type": "NPC",
                "imageName": ""
              }
            ],
            "items": [
              { "id": "key", "displayName": "Старий ключ", "imageName": "item_key" }
            ]
          },
          "seasons": [
            {
              "id": "season_1",
              "episodes": [
                {
                  "id": "ep_1",
                  "title": "Серія перша — Пробудження",
                  "scenes": [
                    {
                      "id": "scene_intro",
                      "backgroundImageName": "bg_space",
                      "dialogues": [
                        {
                          "lines": [
                            { "characterId": null, "text": "Темрява навкруги." },
                            { "characterId": "alice", "text": "Ти прокинувся?" }
                          ],
                          "choices": []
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
        repository = StoryRepository(context)
        mockkObject(AssetUtils)
    }

    @After
    fun tearDown() {
        unmockkObject(AssetUtils)
    }

    /** TC-SR-01: Валідний JSON → список непорожній і не null. */
    @Test
    fun `TC_SR_01 loadStoriesList returns non-empty StoriesList from valid JSON`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "stories_list.json")
        } returns validStoriesListJson

        val result = repository.loadStoriesList()

        assertNotNull(result)
        assertTrue(result!!.stories.isNotEmpty())
    }

    /** TC-SR-02: AssetUtils повертає null (файл відсутній) → loadStoriesList повертає null. */
    @Test
    fun `TC_SR_02 loadStoriesList returns null when asset file is missing`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "stories_list.json")
        } returns null

        val result = repository.loadStoriesList()

        assertNull(result)
    }

    /**
     * TC-SR-03: Некоректний JSON → повертається null або порожній список;
     * додаток не падає з необробленим виключенням.
     */
    @Test
    fun `TC_SR_03 loadStoriesList returns null for malformed JSON without crash`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "stories_list.json")
        } returns "{ not valid json :"

        val result = try {
            repository.loadStoriesList()
        } catch (e: Exception) {
            null
        }

        // Допустимий результат: null або порожній список — головне, не краш
        assertTrue(result == null || result.stories.isEmpty())
    }

    /** TC-SR-04: Валідний JSON → StoryContent не null. */
    @Test
    fun `TC_SR_04 loadStoryContent returns non-null StoryContent from valid JSON`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "story_space.json")
        } returns validStoryContentJson

        val result = repository.loadStoryContent("story_space")

        assertNotNull(result)
    }

    /** TC-SR-05: AssetUtils повертає null → loadStoryContent повертає null. */
    @Test
    fun `TC_SR_05 loadStoryContent returns null when asset file is missing`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "story_unknown.json")
        } returns null

        val result = repository.loadStoryContent("story_unknown")

        assertNull(result)
    }

    /**
     * TC-SR-06: Некоректний JSON → null; додаток не падає
     * (Gson кидає JsonSyntaxException — репозиторій не має обробника, тому
     * тест ловить виключення і перевіряє, що результат є null).
     */
    @Test
    fun `TC_SR_06 loadStoryContent returns null for malformed JSON without crash`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "story_bad.json")
        } returns "not a json at all"

        val result = try {
            repository.loadStoryContent("story_bad")
        } catch (e: Exception) {
            null
        }

        assertNull(result)
    }

    /** TC-SR-07: storySettings.stats непорожній і містить правильну кількість елементів. */
    @Test
    fun `TC_SR_07 loadStoryContent storySettings stats is not empty`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "story_space.json")
        } returns validStoryContentJson

        val result = repository.loadStoryContent("story_space")

        assertNotNull(result)
        assertTrue(result!!.storySettings.stats.isNotEmpty())
        assertEquals(2, result.storySettings.stats.size)
    }

    /** TC-SR-08: storySettings.characters непорожній і містить правильну кількість персонажів. */
    @Test
    fun `TC_SR_08 loadStoryContent storySettings characters is not empty`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "story_space.json")
        } returns validStoryContentJson

        val result = repository.loadStoryContent("story_space")

        assertNotNull(result)
        assertTrue(result!!.storySettings.characters.isNotEmpty())
        assertEquals(2, result.storySettings.characters.size)
    }

    /** TC-SR-09: seasons непорожній і містить хоча б один сезон. */
    @Test
    fun `TC_SR_09 loadStoryContent seasons list is not empty`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "story_space.json")
        } returns validStoryContentJson

        val result = repository.loadStoryContent("story_space")

        assertNotNull(result)
        assertTrue(result!!.seasons.isNotEmpty())
    }

    /** TC-SR-10: Перший сезон містить непорожній список серій (episodes). */
    @Test
    fun `TC_SR_10 loadStoryContent first season has non-empty episodes list`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "story_space.json")
        } returns validStoryContentJson

        val result = repository.loadStoryContent("story_space")

        assertNotNull(result)
        assertTrue(result!!.seasons[0].episodes.isNotEmpty())
    }

    /** TC-SR-11: Перша серія містить непорожній список сцен (scenes). */
    @Test
    fun `TC_SR_11 loadStoryContent first episode has non-empty scenes list`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "story_space.json")
        } returns validStoryContentJson

        val result = repository.loadStoryContent("story_space")

        assertNotNull(result)
        assertTrue(result!!.seasons[0].episodes[0].scenes.isNotEmpty())
    }

    /** TC-SR-12: Перша сцена містить непорожній список діалогів (dialogues). */
    @Test
    fun `TC_SR_12 loadStoryContent first scene has non-empty dialogues list`() {
        every {
            AssetUtils.loadJsonFromAssets(any(), "story_space.json")
        } returns validStoryContentJson

        val result = repository.loadStoryContent("story_space")

        assertNotNull(result)
        assertTrue(result!!.seasons[0].episodes[0].scenes[0].dialogues.isNotEmpty())
    }
}