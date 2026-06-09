package com.example.novel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.novel.data.*
import com.example.novel.utils.AssetUtils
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
 * Інтеграційні тести — Збірка 3: GameActivity + PlayerSession.
 *
 * Мета збірки: перевірити, що GameActivity правильно транслює вибір гравця
 * у зміни стану PlayerSession. Оскільки GameActivity не має DI, тест симулює
 * саме ту логіку processChoice(), яку Activity виконує після тапу на кнопку
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class integrationTest_set3 {

    private lateinit var session: PlayerSession
    private lateinit var context: Context

    // Тестові налаштування: два стати, один компаньйон
    private val testSettings = StorySettings(
        stats = listOf(
            StoryStat(id = "wisdom", displayName = "Мудрість", passingScore = 5),
            StoryStat(id = "courage", displayName = "Хоробрість", passingScore = 5)
        ),
        hasBalanceEnding = true,
        characters = listOf(
            Character(id = "alice", name = "Аліса", type = CharacterType.COMPANION, imageName = "alice")
        )
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        session = PlayerSession()
        mockkObject(AssetUtils)
    }

    @After
    fun tearDown() {
        unmockkObject(AssetUtils)
    }

    /**
     * Симулює логіку GameActivity.processChoice() без реального Activity.
     * Виконує ті самі виклики на PlayerSession, що й Activity після тапу гравця.
     */
    private fun processChoice(choice: Choice) {
        choice.statChanges?.let { session.applyStatChanges(it) }
        choice.relationshipChanges?.let { session.applyRelationshipChanges(it) }
        choice.awardItemId?.let { session.addItem(it) }
    }

    /**
     * Перевіряє, чи доступна кнопка вибору (алгоритм GameActivity).
     * true = кнопка активна, false = кнопка сіра (умова не виконана).
     */
    private fun isChoiceEnabled(choice: Choice): Boolean {
        val statOk = choice.requiredStatId == null ||
                session.getStatScore(choice.requiredStatId!!) >= (choice.requiredStatValue ?: 0)
        val itemOk = choice.requiredItemId == null ||
                session.hasItem(choice.requiredItemId!!)
        return statOk && itemOk
    }

    /**
     * TC-INT3-01: Вибір з statChanges {wisdom: +2, courage: +1} →
     * session.getStatScore("wisdom") == 2, session.getStatScore("courage") == 1.
     */
    @Test
    fun `TC_INT3_01 choice with statChanges updates PlayerSession stats correctly`() {
        val choice = Choice(
            text = "Проаналізувати ситуацію",
            nextSceneId = "scene_2",
            statChanges = mapOf("wisdom" to 2, "courage" to 1)
        )

        processChoice(choice)

        assertEquals("wisdom після вибору",  2, session.getStatScore("wisdom"))
        assertEquals("courage після вибору", 1, session.getStatScore("courage"))
    }

    /**
     * TC-INT3-02: Вибір з relationshipChanges {alice: +3} →
     * session.getAllRelationships()["alice"] == 3.
     */
    @Test
    fun `TC_INT3_02 choice with relationshipChanges updates PlayerSession relationships`() {
        val choice = Choice(
            text = "Підтримати Алісу",
            nextSceneId = "scene_2",
            relationshipChanges = mapOf("alice" to 3)
        )

        processChoice(choice)

        assertEquals("alice після вибору", 3, session.getAllRelationships()["alice"])
    }

    /**
     * TC-INT3-03: Вибір з awardItemId = "key" →
     * session.hasItem("key") == true.
     */
    @Test
    fun `TC_INT3_03 choice with awardItemId adds item to PlayerSession inventory`() {
        val choice = Choice(
            text = "Взяти ключ зі столу",
            nextSceneId = "scene_2",
            awardItemId = "key"
        )

        processChoice(choice)

        assertTrue("key у інвентарі", session.hasItem("key"))
    }

    /**
     * TC-INT3-04: Після кількох виборів, що накопичили бали,
     * calculateTargetScene() повертає правильний кінцевий id сцени.
     * wisdom=6 (>= passingScore 5), courage=3 (<5) → кінець мудрості.
     */
    @Test
    fun `TC_INT3_04 conditional route resolves to correct ending based on accumulated stats`() {
        // Кілька виборів протягом гри
        processChoice(Choice("вибір 1", nextSceneId = "s2", statChanges = mapOf("wisdom" to 3)))
        processChoice(Choice("вибір 2", nextSceneId = "s3", statChanges = mapOf("wisdom" to 2, "courage" to 1)))
        processChoice(Choice("вибір 3", nextSceneId = "s4", statChanges = mapOf("wisdom" to 1, "courage" to 2)))

        // wisdom = 6, courage = 3 → тільки wisdom кваліфіковано
        val route = ConditionalRoute(
            defaultSceneId = "ending_default",
            prefix = "ending_"
        )
        val targetScene = session.calculateTargetScene(route, testSettings)

        assertEquals("ending_wisdom", targetScene)
    }

    /**
     * TC-INT3-05: Лідируючий стат == wisdom і умова сцени conditionStatId="wisdom" →
     * getLeadingStatId() повертає "wisdom" (сцена активується).
     */
    @Test
    fun `TC_INT3_05 leading stat matches scene condition so scene activates`() {
        processChoice(Choice("в1", statChanges = mapOf("wisdom" to 5)))
        processChoice(Choice("в2", statChanges = mapOf("courage" to 2)))

        val leadingStat = session.getLeadingStatId()
        val sceneCondition = SceneCondition(statId = "wisdom", minScore = 5)
        val conditionMet = session.getStatScore(sceneCondition.statId) >= sceneCondition.minScore

        assertEquals("wisdom лідирує", "wisdom", leadingStat)
        assertTrue("Умова сцени виконана", conditionMet)
    }

    /**
     * TC-INT3-06: Лідируючий стат == courage, умова сцени conditionStatId="wisdom" →
     * wisdom нижче порогу (сцена пропускається).
     */
    @Test
    fun `TC_INT3_06 leading stat does not match scene condition so scene is skipped`() {
        processChoice(Choice("в1", statChanges = mapOf("courage" to 7)))
        processChoice(Choice("в2", statChanges = mapOf("wisdom" to 2)))

        val sceneCondition = SceneCondition(statId = "wisdom", minScore = 5)
        val conditionMet = session.getStatScore(sceneCondition.statId) >= sceneCondition.minScore

        assertEquals("courage лідирує", "courage", session.getLeadingStatId())
        assertFalse("Умова сцени НЕ виконана — сцена пропускається", conditionMet)
    }

    /**
     * TC-INT3-07: Вибір вимагає wisdom >= 5, але поточний wisdom == 2 →
     * isChoiceEnabled() == false (кнопка сіра).
     */
    @Test
    fun `TC_INT3_07 choice blocked when stat below required threshold`() {
        processChoice(Choice("в1", statChanges = mapOf("wisdom" to 2)))

        val lockedChoice = Choice(
            text = "Розшифрувати код",
            nextSceneId = "scene_secret",
            requiredStatId = "wisdom",
            requiredStatValue = 5
        )

        assertFalse("Вибір заблоковано (стат нижче порогу)", isChoiceEnabled(lockedChoice))
    }

    /**
     * TC-INT3-08: Вибір вимагає предмет "key", але у гравця його немає →
     * isChoiceEnabled() == false.
     */
    @Test
    fun `TC_INT3_08 choice blocked when required item is not in inventory`() {
        val lockedChoice = Choice(
            text = "Відкрити скриньку",
            nextSceneId = "scene_chest",
            requiredItemId = "key"
        )

        assertFalse("Вибір заблоковано (немає предмета)", isChoiceEnabled(lockedChoice))
    }

    /**
     * TC-INT3-09: Вибір вимагає "key", гравець має "key" →
     * isChoiceEnabled() == true (кнопка активна).
     */
    @Test
    fun `TC_INT3_09 choice enabled when required item is present in inventory`() {
        session.addItem("key")

        val unlockedChoice = Choice(
            text = "Відкрити скриньку",
            nextSceneId = "scene_chest",
            requiredItemId = "key"
        )

        assertTrue("Вибір розблоковано (предмет є)", isChoiceEnabled(unlockedChoice))
    }
}