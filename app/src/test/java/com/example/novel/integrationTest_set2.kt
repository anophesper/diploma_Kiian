package com.example.novel

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import com.example.novel.data.Story
import com.example.novel.save.SaveData
import com.example.novel.save.SaveManager
import com.example.novel.ui.StoryAdapter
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Інтеграційні тести — Збірка 2: MainActivity + StoryAdapter + SaveManager.
 *
 * Мета збірки: перевірити повний цикл «збереження → читання → скидання» між
 * StoryAdapter (UI-логіка діалогів) та реальним SaveManager.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class integrationTest_set2 {

    private lateinit var context: Context
    private lateinit var settingsManager: SettingsManager
    private lateinit var saveManager: SaveManager // РЕАЛЬНИЙ
    private lateinit var activityCtx: AppCompatActivity

    private val stories = listOf(
        Story("story_space", "Загублені в космосі", "Опис 1", "cover_space"),
        Story("story_castle", "Таємниця замку", "Опис 2", "cover_castle")
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Очищаємо SharedPreferences перед кожним тестом
        context.getSharedPreferences("game_saves", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            .edit().clear().commit()
        settingsManager = SettingsManager(context)
        saveManager = SaveManager(context)// реальний екземпляр
        activityCtx = Robolectric.buildActivity(AppCompatActivity::class.java)
            .create().start().resume().get()

        // Мокуємо AssetUtils щоб showStatsDialog не завантажував реальний JSON.
        // Без цього settings != null і dialog показує displayName замість id,
        // через що assertions на "key"/"sword"/"alice" та "Знайомств" падають.
        mockkObject(AssetUtils)
        every { AssetUtils.loadJsonFromAssets(any(), any()) } returns null
    }

    @After
    fun tearDown() {
        unmockkObject(AssetUtils)
    }

    private fun buildAdapter(): StoryAdapter =
        StoryAdapter(stories, saveManager, settingsManager, onStoryClick = {})

    private fun makeSave(
        storyId: String = "story_space",
        seasonId: String = "season_1",
        seasonNum: Int = 1,
        episodeNum: Int = 2,
        stats: Map<String, Int> = mapOf("wisdom" to 5),
        items: List<String> = listOf("key"),
        relationships: Map<String, Int> = mapOf("alice" to 7)
    ) = SaveData(
        currentSeasonId = seasonId,
        currentEpisodeId = "ep_$episodeNum",
        currentSceneId = "scene_3",
        currentSeasonNumber = seasonNum,
        currentEpisodeNumber = episodeNum,
        stats = stats,
        items = items,
        relationships = relationships
    ).also { saveManager.saveGame(storyId, it) }

    private fun openDetailDialog(story: Story = stories[0]): AlertDialog {
        buildAdapter().showStoryDetailDialog(activityCtx, story)
        return latestAlertDialog("Діалог деталей не відкрився")
    }

    /**
     * Повертає кореневий View вікна діалогу (decorView).
     * StoryAdapter створює androidx.appcompat.app.AlertDialog, для якого
     * немає окремого Shadow з кешованим getView() (як ShadowAlertDialog
     * для android.app.AlertDialog) — тому читаємо decorView напряму.
     * Production-код завжди викликає dialog.show() до повернення контролю
     * тесту, тож decorView вже містить кастомний layout.
     */
    private fun AlertDialog.customView(): android.view.View? = this.window?.decorView

    /**
     * Повертає останній показаний діалог як androidx AlertDialog.
     * ShadowAlertDialog.getLatestAlertDialog() стежить лише за android.app.AlertDialog
     * і не підходить тут — використовуємо загальний ShadowDialog.
     */
    private fun latestAlertDialog(errorMessage: String): AlertDialog =
        ShadowDialog.getLatestDialog() as? AlertDialog ?: throw AssertionError(errorMessage)

    /**
     * TC-INT2-01: Гравець має збереження → відкриває dialog_story_detail →
     * натискає «Скинути» → підтверджує → clearSave() виконано реальним SaveManager,
     * кнопка «Читати» повертається, «Скинути»/«Стати» ховаються.
     */
    @Test
    fun `TC_INT2_01 confirm reset calls real clearSave and UI reverts to initial state`() {
        makeSave() // зберігаємо реальне збереження
        assertTrue("Збереження існує до скидання", saveManager.hasSave("story_space"))

        val detailDialog = openDetailDialog()
        detailDialog.customView()?.findViewById<Button>(R.id.buttonDetailReset)?.performClick()

        val resetDialog = ShadowDialog.getLatestDialog() as? AlertDialog
        resetDialog?.customView()?.findViewById<Button>(R.id.buttonConfirmReset)?.performClick()

        // SaveManager повинен реально видалити збереження
        assertFalse("Збереження видалено", saveManager.hasSave("story_space"))

        // UI батьківського діалогу оновлено
        val cv = detailDialog.customView()
        val btnRead = cv?.findViewById<Button>(R.id.buttonDetailRead)
        val btnReset = cv?.findViewById<View>(R.id.buttonDetailReset)
        val btnStats = cv?.findViewById<View>(R.id.buttonDetailStats)

        assertEquals("Читати", btnRead?.text?.toString())
        assertEquals(View.GONE, btnReset?.visibility)
        assertEquals(View.GONE, btnStats?.visibility)
    }

    /**
     * TC-INT2-02: Гравець натискає «Скинути» → «Скасувати» →
     * SaveManager.hasSave() все ще true, дані не змінені.
     */
    @Test
    fun `TC_INT2_02 cancel reset keeps save data intact`() {
        val originalSave = makeSave()

        val detailDialog = openDetailDialog()
        detailDialog.customView()?.findViewById<Button>(R.id.buttonDetailReset)?.performClick()

        val resetDialog = ShadowDialog.getLatestDialog() as? AlertDialog
        resetDialog?.customView()?.findViewById<Button>(R.id.buttonCancelReset)?.performClick()

        assertTrue("Збереження ще існує", saveManager.hasSave("story_space"))
        val loaded = saveManager.loadGame("story_space")
        assertNotNull(loaded)
        assertEquals(originalSave.currentSceneId, loaded!!.currentSceneId)
        assertEquals(originalSave.stats, loaded.stats)
        assertEquals(originalSave.items, loaded.items)
    }

    /**
     * TC-INT2-03: Після реального збереження (stats, items, relationships) →
     * dialog_stats відображає відповідні значення зі збереженого стану.
     */
    @Test
    fun `TC_INT2_03 stats dialog displays actual data loaded from real SaveManager`() {
        makeSave(
            stats = mapOf("wisdom" to 5, "courage" to 3),
            items = listOf("key", "sword"),
            relationships = mapOf("alice" to 8)
        )

        val detailDialog = openDetailDialog()
        detailDialog.customView()?.findViewById<Button>(R.id.buttonDetailStats)?.performClick()

        val statsDialog = ShadowDialog.getLatestDialog() as? AlertDialog
        val statsText = statsDialog?.customView()?.findViewById<TextView>(R.id.textViewStatsList)
            ?.text?.toString()

        assertNotNull("Текст статів не null", statsText)
        // Стати відображаються (ключ або displayName, залежно від assets)
        assertTrue("5 або 3 у тексті", statsText!!.contains("5") || statsText.contains("3"))
        // Предмети
        assertTrue("key або sword у тексті", statsText.contains("key") || statsText.contains("sword"))
        // Стосунки
        assertTrue("alice або 8 у тексті", statsText.contains("alice") || statsText.contains("8"))
    }

    /**
     * TC-INT2-04: Дві різні історії мають незалежні збереження.
     * story_space — прогрес, story_castle — FINISHED.
     * Відкриття діалогу для кожної показує правильний стан.
     */
    @Test
    fun `TC_INT2_04 two different stories have independent saves with correct dialog states`() {
        // Зберігаємо різний прогрес для двох historій
        makeSave(storyId = "story_space", seasonId = "season_1", seasonNum = 1, episodeNum = 3)
        makeSave(storyId = "story_castle", seasonId = "FINISHED", seasonNum = 2, episodeNum = 6)

        // story_space → «Продовжити»
        val dialogSpace = openDetailDialog(stories[0])
        val btnReadSpace = dialogSpace.customView()?.findViewById<Button>(R.id.buttonDetailRead)
        assertEquals("story_space: Продовжити", "Продовжити", btnReadSpace?.text?.toString())
        dialogSpace.dismiss()

        // story_castle → «Історію пройдено»
        val dialogCastle = openDetailDialog(stories[1])
        val btnReadCastle = dialogCastle.customView()?.findViewById<Button>(R.id.buttonDetailRead)
        assertEquals("story_castle: Пройдено", "Історію пройдено", btnReadCastle?.text?.toString())
        assertFalse("кнопка вимкнена", btnReadCastle?.isEnabled ?: true)
    }
}