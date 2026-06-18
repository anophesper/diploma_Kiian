package com.example.novel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.novel.save.SaveData
import com.example.novel.save.SaveManager
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Модульні тести для класу SaveManager.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class moduleTest_SaveManagerTest {

    private lateinit var context: Context
    private lateinit var saveManager: SaveManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Очищаємо SharedPreferences перед кожним тестом → ізоляція
        context.getSharedPreferences("game_saves", Context.MODE_PRIVATE)
            .edit().clear().commit()
        saveManager = SaveManager(context)
    }

    private fun makeSave(
        seasonId: String = "season_1",
        episodeId: String = "ep_1",
        sceneId: String = "scene_1",
        seasonNum: Int = 1,
        episodeNum: Int = 1,
        stats: Map<String, Int> = emptyMap(),
        items: List<String> = emptyList(),
        relationships:Map<String, Int> = emptyMap()
    ) = SaveData(
        currentSeasonId = seasonId,
        currentEpisodeId = episodeId,
        currentSceneId = sceneId,
        currentSeasonNumber = seasonNum,
        currentEpisodeNumber= episodeNum,
        stats = stats,
        items = items,
        relationships = relationships
    )

    /** TC-SM-01: saveGame виконується без помилок і hasSave повертає true. */
    @Test
    fun `TC_SM_01 saveGame stores data and hasSave returns true`() {
        saveManager.saveGame("story_space", makeSave())

        assertTrue(saveManager.hasSave("story_space"))
    }

    /** TC-SM-02: loadGame після saveGame повертає об'єкт із ідентичними полями. */
    @Test
    fun `TC_SM_02 loadGame returns identical SaveData after saveGame`() {
        val original = makeSave(
            seasonId = "season_2",
            episodeId = "ep_3",
            sceneId = "scene_7",
            seasonNum = 2,
            episodeNum = 3,
            stats = mapOf("wisdom" to 5, "courage" to 3),
            items = listOf("key", "sword"),
            relationships = mapOf("alice" to 8)
        )
        saveManager.saveGame("story_space", original)
        val loaded = saveManager.loadGame("story_space")

        assertNotNull(loaded)
        assertEquals(original.currentSeasonId, loaded!!.currentSeasonId)
        assertEquals(original.currentEpisodeId, loaded.currentEpisodeId)
        assertEquals(original.currentSceneId, loaded.currentSceneId)
        assertEquals(original.currentSeasonNumber, loaded.currentSeasonNumber)
        assertEquals(original.currentEpisodeNumber, loaded.currentEpisodeNumber)
        assertEquals(original.stats, loaded.stats)
        assertEquals(original.items, loaded.items)
        assertEquals(original.relationships, loaded.relationships)
    }

    /** TC-SM-03: loadGame для неіснуючого storyId повертає null. */
    @Test
    fun `TC_SM_03 loadGame returns null when no save exists`() {
        val result = saveManager.loadGame("story_space")

        assertNull(result)
    }

    /** TC-SM-04: hasSave повертає true після saveGame. */
    @Test
    fun `TC_SM_04 hasSave returns true after saveGame`() {
        saveManager.saveGame("story_space", makeSave())

        assertTrue(saveManager.hasSave("story_space"))
    }

    /** TC-SM-05: hasSave повертає false до першого saveGame. */
    @Test
    fun `TC_SM_05 hasSave returns false before saveGame`() {
        assertFalse(saveManager.hasSave("story_space"))
    }

    /** TC-SM-06: clearSave після saveGame → hasSave повертає false. */
    @Test
    fun `TC_SM_06 clearSave after saveGame makes hasSave false`() {
        saveManager.saveGame("story_space", makeSave())
        saveManager.clearSave("story_space")

        assertFalse(saveManager.hasSave("story_space"))
    }

    /** TC-SM-07: clearSave без попереднього saveGame не кидає виключення. */
    @Test
    fun `TC_SM_07 clearSave without prior saveGame does not throw`() {
        // Не повинно падати
        saveManager.clearSave("story_space")

        assertFalse(saveManager.hasSave("story_space"))
    }

    /** TC-SM-08: SaveData з порожніми колекціями серіалізується і відновлюється без помилок. */
    @Test
    fun `TC_SM_08 saveGame with empty collections serializes and restores correctly`() {
        val data = makeSave(stats = emptyMap(), items = emptyList(), relationships = emptyMap())
        saveManager.saveGame("story_space", data)
        val loaded = saveManager.loadGame("story_space")

        assertNotNull(loaded)
        assertTrue(loaded!!.stats.isEmpty())
        assertTrue(loaded.items.isEmpty())
        assertTrue(loaded.relationships.isEmpty())
    }

    /**
     * TC-SM-09: Маркер завершення currentSeasonId == "FINISHED"
     * зберігається та правильно відновлюється.
     */
    @Test
    fun `TC_SM_09 FINISHED marker saves and loads correctly`() {
        val data = makeSave(seasonId = "FINISHED")
        saveManager.saveGame("story_space", data)
        val loaded = saveManager.loadGame("story_space")

        assertNotNull(loaded)
        assertEquals("FINISHED", loaded!!.currentSeasonId)
    }

    /** TC-SM-10: saveGame для двох різних storyId → обидва записи незалежні. */
    @Test
    fun `TC_SM_10 saveGame for two different storyIds saves both independently`() {
        saveManager.saveGame("story_space", makeSave(seasonId = "season_1"))
        saveManager.saveGame("story_castle", makeSave(seasonId = "season_2"))

        assertTrue(saveManager.hasSave("story_space"))
        assertTrue(saveManager.hasSave("story_castle"))
    }

    /** TC-SM-11: loadGame повертає правильні дані для кожного storyId окремо. */
    @Test
    fun `TC_SM_11 loadGame returns correct SaveData per storyId`() {
        saveManager.saveGame(
            "story_space",
            makeSave(seasonId = "season_space", episodeId = "ep_space")
        )
        saveManager.saveGame(
            "story_castle",
            makeSave(seasonId = "season_castle", episodeId = "ep_castle")
        )

        val loaded1 = saveManager.loadGame("story_space")
        val loaded2 = saveManager.loadGame("story_castle")

        assertEquals("season_space", loaded1!!.currentSeasonId)
        assertEquals("ep_space", loaded1.currentEpisodeId)
        assertEquals("season_castle", loaded2!!.currentSeasonId)
        assertEquals("ep_castle", loaded2.currentEpisodeId)
    }

    /** TC-SM-12: Повторний saveGame для того самого storyId перезаписує попередні дані. */
    @Test
    fun `TC_SM_12 second saveGame for same storyId overwrites first`() {
        saveManager.saveGame("story_space", makeSave(sceneId = "scene_old"))
        saveManager.saveGame("story_space", makeSave(sceneId = "scene_new"))
        val loaded = saveManager.loadGame("story_space")

        assertEquals("scene_new", loaded!!.currentSceneId)
    }

    /** TC-SM-13: Всі поля (stats, items, relationships) відновлюються коректно. */
    @Test
    fun `TC_SM_13 loadGame restores all stats items and relationships correctly`() {
        val data = makeSave(
            stats = mapOf("wisdom" to 5, "tech" to 3, "courage" to 7),
            items = listOf("key", "sword", "shield"),
            relationships = mapOf("alice" to 7, "bob" to 2)
        )
        saveManager.saveGame("story_space", data)
        val loaded = saveManager.loadGame("story_space")

        assertNotNull(loaded)
        assertEquals(5, loaded!!.stats["wisdom"])
        assertEquals(3, loaded.stats["tech"])
        assertEquals(7, loaded.stats["courage"])
        assertTrue(loaded.items.containsAll(listOf("key", "sword", "shield")))
        assertEquals(7, loaded.relationships["alice"])
        assertEquals(2, loaded.relationships["bob"])
    }

    /**
     * TC-SM-14: Після збереження порожньої relationships-мапи,
     * loadGame повертає НЕ null — порожню Map, а не null.
     */
    @Test
    fun `TC_SM_14 loadGame with empty relationships returns non-null empty map`() {
        saveManager.saveGame("story_space", makeSave(relationships = emptyMap()))
        val loaded = saveManager.loadGame("story_space")

        assertNotNull(loaded)
        assertNotNull(loaded!!.relationships)
        assertTrue(loaded.relationships.isEmpty())
    }
}