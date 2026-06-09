package com.example.novel

import com.example.novel.data.ConditionalRoute
import com.example.novel.data.PlayerSession
import com.example.novel.data.StorySettings
import com.example.novel.data.StoryStat
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Модульні тести для класу PlayerSession.
 */
class moduleTest_PlayerSession {

    private lateinit var session: PlayerSession

    @Before
    fun setUp() {
        session = PlayerSession()
    }

    private fun makeSettings(
        stats: List<Pair<String, Int>>,
        hasBalance: Boolean = false
    ): StorySettings = StorySettings(
        stats = stats.map { (id, passing) ->
            StoryStat(id = id, displayName = id.replaceFirstChar { it.uppercase() }, passingScore = passing)
        },
        hasBalanceEnding = hasBalance,
        characters = emptyList()
    )

    private fun makeRoute(
        defaultScene: String = "default_scene",
        prefix: String = "ending_",
        balanceScene: String? = null
    ): ConditionalRoute = ConditionalRoute(
        defaultSceneId = defaultScene,
        prefix = prefix,
        balanceSceneId = balanceScene
    )

    /** TC-PS-01: Один стат збільшується на правильне значення (+2). */
    @Test
    fun `TC_PS_01 applyStatChanges single stat increases to correct value`() {
        session.applyStatChanges(mapOf("wisdom" to 2))

        assertEquals(2, session.getStatScore("wisdom"))
    }

    /** TC-PS-02: Два стати з одного виклику оновлюються одночасно і правильно. */
    @Test
    fun `TC_PS_02 applyStatChanges multiple stats both updated correctly`() {
        session.applyStatChanges(mapOf("wisdom" to 2, "tech" to 1))

        assertEquals(2, session.getStatScore("wisdom"))
        assertEquals(1, session.getStatScore("tech"))
    }

    /**
     * TC-PS-03: Нульова зміна не оновлює стат та не змінює lastChangedStat.
     * Після встановлення wisdom=3, виклик {tech: 0} не повинен змінювати
     * лідируючий стат — ним лишається "wisdom".
     */
    @Test
    fun `TC_PS_03 applyStatChanges zero value does not update stat or lastChangedStat`() {
        session.applyStatChanges(mapOf("wisdom" to 3))
        session.applyStatChanges(mapOf("tech" to 0))

        assertEquals(3, session.getStatScore("wisdom"))
        assertEquals(0, session.getStatScore("tech"))
        // lastChangedStat не оновився нулем — лідер лишається "wisdom"
        assertEquals("wisdom", session.getLeadingStatId())
    }

    /** TC-PS-04: Кілька послідовних викликів накопичують стат адитивно (2+3=5). */
    @Test
    fun `TC_PS_04 applyStatChanges multiple calls accumulate additively`() {
        session.applyStatChanges(mapOf("wisdom" to 2))
        session.applyStatChanges(mapOf("wisdom" to 3))

        assertEquals(5, session.getStatScore("wisdom"))
    }

    /** TC-PS-05: Позитивна зміна стосунків зберігається правильно (+3). */
    @Test
    fun `TC_PS_05 applyRelationshipChanges positive change stored correctly`() {
        session.applyRelationshipChanges(mapOf("alice" to 3))

        assertEquals(3, session.getAllRelationships()["alice"])
    }

    /** TC-PS-06: Від'ємна зміна зменшує рівень стосунків (3-2=1). */
    @Test
    fun `TC_PS_06 applyRelationshipChanges negative change reduces score`() {
        session.applyRelationshipChanges(mapOf("alice" to 3))
        session.applyRelationshipChanges(mapOf("alice" to -2))

        assertEquals(1, session.getAllRelationships()["alice"])
    }

    /** TC-PS-07: Після addItem("key") → hasItem("key") == true. */
    @Test
    fun `TC_PS_07 addItem then hasItem returns true`() {
        session.addItem("key")

        assertTrue(session.hasItem("key"))
    }

    /** TC-PS-08: Після removeItem("key") → hasItem("key") == false. */
    @Test
    fun `TC_PS_08 removeItem then hasItem returns false`() {
        session.addItem("key")
        session.removeItem("key")

        assertFalse(session.hasItem("key"))
    }

    /** TC-PS-09: Подвійний addItem не створює дублікатів у Set. */
    @Test
    fun `TC_PS_09 addItem twice creates no duplicate in inventory`() {
        session.addItem("key")
        session.addItem("key")

        assertTrue(session.hasItem("key"))
        assertEquals(1, session.getAllItems().count { it == "key" })
    }

    /** TC-PS-10: Невідомий стат повертає 0. */
    @Test
    fun `TC_PS_10 getStatScore unknown stat returns zero`() {
        assertEquals(0, session.getStatScore("unknown_stat"))
    }

    /** TC-PS-11: Один стат із балом > 0 → повертає його id. */
    @Test
    fun `TC_PS_11 getLeadingStatId single positive stat returns its id`() {
        session.applyStatChanges(mapOf("wisdom" to 5))

        assertEquals("wisdom", session.getLeadingStatId())
    }

    /** TC-PS-12: Кілька статів — повертає id того, хто лідирує. */
    @Test
    fun `TC_PS_12 getLeadingStatId multiple stats returns leader id`() {
        session.applyStatChanges(mapOf("wisdom" to 5, "tech" to 3))

        assertEquals("wisdom", session.getLeadingStatId())
    }

    /**
     * TC-PS-13: Нічия між двома статами — повертає lastChangedStat.
     * Спочатку wisdom=3, потім tech=3 → lastChangedStat == "tech".
     */
    @Test
    fun `TC_PS_13 getLeadingStatId tie returns lastChangedStat`() {
        session.applyStatChanges(mapOf("wisdom" to 3))
        session.applyStatChanges(mapOf("tech" to 3))

        assertEquals("tech", session.getLeadingStatId())
    }

    /** TC-PS-14: Всі стати == 0 → повертає null. */
    @Test
    fun `TC_PS_14 getLeadingStatId all zero stats returns null`() {
        session.applyStatChanges(mapOf("wisdom" to 0))

        assertNull(session.getLeadingStatId())
    }

    /** TC-PS-15: Порожня stats-мапа → повертає null. */
    @Test
    fun `TC_PS_15 getLeadingStatId empty stats returns null`() {
        assertNull(session.getLeadingStatId())
    }

    /** TC-PS-16: Жоден стат не досяг passingScore → defaultSceneId. */
    @Test
    fun `TC_PS_16 calculateTargetScene no qualified stats returns defaultSceneId`() {
        session.applyStatChanges(mapOf("wisdom" to 1))
        val settings = makeSettings(listOf("wisdom" to 10))
        val route = makeRoute("default_end")

        assertEquals("default_end", session.calculateTargetScene(route, settings))
    }

    /** TC-PS-17: Один кваліфікований стат → "{prefix}{statId}". */
    @Test
    fun `TC_PS_17 calculateTargetScene one qualified stat returns prefix plus statId`() {
        session.applyStatChanges(mapOf("wisdom" to 10))
        val settings = makeSettings(listOf("wisdom" to 5))
        val route = makeRoute("default_end", prefix = "ending_")

        assertEquals("ending_wisdom", session.calculateTargetScene(route, settings))
    }

    /** TC-PS-18: Кілька кваліфікованих, один лідер за балом → повертає лідера. */
    @Test
    fun `TC_PS_18 calculateTargetScene multiple qualified returns highest scorer`() {
        session.applyStatChanges(mapOf("wisdom" to 10, "tech" to 6))
        val settings = makeSettings(listOf("wisdom" to 5, "tech" to 5))
        val route = makeRoute("default_end", prefix = "ending_")

        assertEquals("ending_wisdom", session.calculateTargetScene(route, settings))
    }

    /** TC-PS-19: Нічия + hasBalanceEnding=true → balanceSceneId. */
    @Test
    fun `TC_PS_19 calculateTargetScene tie with balance ending returns balanceSceneId`() {
        session.applyStatChanges(mapOf("wisdom" to 8, "tech" to 8))
        val settings = makeSettings(listOf("wisdom" to 5, "tech" to 5), hasBalance = true)
        val route = makeRoute("default_end", balanceScene = "balance_end")

        assertEquals("balance_end", session.calculateTargetScene(route, settings))
    }

    /**
     * TC-PS-20: Нічия + hasBalanceEnding=false + lastChangedStat серед лідерів
     * → "{prefix}{lastChangedStat}".
     * wisdom=8, потім tech=8 → lastChangedStat="tech".
     */
    @Test
    fun `TC_PS_20 calculateTargetScene tie no balance uses lastChangedStat`() {
        session.applyStatChanges(mapOf("wisdom" to 8))
        session.applyStatChanges(mapOf("tech" to 8))
        val settings = makeSettings(listOf("wisdom" to 5, "tech" to 5), hasBalance = false)
        val route = makeRoute("default_end", prefix = "ending_")

        assertEquals("ending_tech", session.calculateTargetScene(route, settings))
    }

    /** TC-PS-21: Стосунки ≥ passingScore → "{prefix}{companionId}". */
    @Test
    fun `TC_PS_21 calculateCompanionScene above threshold returns companion ending`() {
        session.applyRelationshipChanges(mapOf("alice" to 10))
        val settings = makeSettings(listOf("alice" to 5))
        val route = makeRoute("default_end", prefix = "ending_")

        assertEquals("ending_alice", session.calculateCompanionScene(route, settings, "alice"))
    }

    /** TC-PS-22: Стосунки < passingScore → defaultSceneId. */
    @Test
    fun `TC_PS_22 calculateCompanionScene below threshold returns defaultSceneId`() {
        session.applyRelationshipChanges(mapOf("alice" to 2))
        val settings = makeSettings(listOf("alice" to 5))
        val route = makeRoute("default_end", prefix = "ending_")

        assertEquals("default_end", session.calculateCompanionScene(route, settings, "alice"))
    }

    /** TC-PS-23: getAllStats повертає копію мапи з усіма зміненими статами. */
    @Test
    fun `TC_PS_23 getAllStats returns map with all modified stats`() {
        session.applyStatChanges(mapOf("wisdom" to 3, "tech" to 5))
        val allStats = session.getAllStats()

        assertEquals(3, allStats["wisdom"])
        assertEquals(5, allStats["tech"])
    }

    /** TC-PS-24: getAllItems повертає список усіх доданих предметів. */
    @Test
    fun `TC_PS_24 getAllItems returns all added item ids`() {
        session.addItem("key")
        session.addItem("sword")
        val items = session.getAllItems()

        assertTrue(items.contains("key"))
        assertTrue(items.contains("sword"))
    }

    /** TC-PS-25: getAllRelationships повертає копію з усіма стосунками. */
    @Test
    fun `TC_PS_25 getAllRelationships returns all relationship entries`() {
        session.applyRelationshipChanges(mapOf("alice" to 5, "bob" to 2))
        val rels = session.getAllRelationships()

        assertEquals(5, rels["alice"])
        assertEquals(2, rels["bob"])
    }

    /** TC-PS-26: restoreSession повністю відновлює переданий стан. */
    @Test
    fun `TC_PS_26 restoreSession fully restores provided state`() {
        val stats = mapOf("wisdom" to 5, "tech" to 3)
        val items = listOf("key", "sword")
        val relationships = mapOf("alice" to 7)

        session.restoreSession(stats, items, relationships)

        assertEquals(5, session.getStatScore("wisdom"))
        assertEquals(3, session.getStatScore("tech"))
        assertTrue(session.hasItem("key"))
        assertTrue(session.hasItem("sword"))
        assertEquals(7, session.getAllRelationships()["alice"])
    }

    /** TC-PS-27: restoreSession після попередніх змін повністю замінює старий стан. */
    @Test
    fun `TC_PS_27 restoreSession after prior changes replaces old state completely`() {
        // Попередній стан
        session.applyStatChanges(mapOf("old_stat" to 99))
        session.addItem("old_item")
        session.applyRelationshipChanges(mapOf("old_char" to 50))

        // Відновлення нового стану
        session.restoreSession(
            mapOf("wisdom" to 5),
            listOf("key"),
            mapOf("alice" to 3)
        )

        // Старий стан видалено
        assertEquals(0, session.getStatScore("old_stat"))
        assertFalse(session.hasItem("old_item"))
        assertNull(session.getAllRelationships()["old_char"])

        // Новий стан встановлено
        assertEquals(5, session.getStatScore("wisdom"))
        assertTrue(session.hasItem("key"))
        assertEquals(3, session.getAllRelationships()["alice"])
    }

    /** TC-PS-28: restoreSession із порожніми колекціями → порожня сесія без помилок. */
    @Test
    fun `TC_PS_28 restoreSession with empty data results in clean empty session`() {
        // Заповнюємо і потім скидаємо
        session.applyStatChanges(mapOf("wisdom" to 5))
        session.addItem("key")
        session.restoreSession(emptyMap(), emptyList(), emptyMap())

        assertNull(session.getLeadingStatId())
        assertTrue(session.getAllItems().isEmpty())
        assertTrue(session.getAllRelationships().isEmpty())
        assertEquals(0, session.getStatScore("wisdom"))
    }
}