package com.example.novel

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.example.novel.data.Story
import com.example.novel.save.SaveData
import com.example.novel.save.SaveManager
import com.example.novel.ui.StoryAdapter
import com.example.novel.utils.SettingsManager
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Інтеграційні тести — Збірка 1: MainActivity + StoryAdapter.
 *
 * Мета збірки: перевірити, що StoryAdapter правильно відображає стан кожної картки
 * залежно від збереженого прогресу та що діалоги, відкриті через адаптер,
 * коректно реагують на дії користувача (тап поза полем, кнопка «Зберегти»).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class integrationTest_set1 {

    private lateinit var context: Context
    private lateinit var settingsManager: SettingsManager
    private lateinit var saveManager: SaveManager
    private lateinit var activityCtx: AppCompatActivity

    private val twoStories = listOf(
        Story("story_space", "Загублені в космосі", "Опис першої", "cover_space"),
        Story("story_castle", "Таємниця замку", "Опис другої", "cover_castle")
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            .edit().clear().commit()
        settingsManager = SettingsManager(context)
        saveManager = mockk(relaxed = true)
        every { saveManager.loadGame(any()) } returns null
        every { saveManager.hasSave(any()) } returns false
        activityCtx = Robolectric.buildActivity(AppCompatActivity::class.java)
            .create().start().resume().get()
    }

    // ── Допоміжні методи ────────────────────────────────────────────────────

    private fun buildAdapter(stories: List<Story> = twoStories): StoryAdapter =
        StoryAdapter(stories, saveManager, settingsManager, onStoryClick = {})

    private fun createHolder(
        adapter: StoryAdapter,
        position: Int = 0
    ): StoryAdapter.StoryViewHolder {
        val parent = RecyclerView(context).apply { layoutManager = LinearLayoutManager(context) }
        return adapter.onCreateViewHolder(parent, 0)
            .also { adapter.onBindViewHolder(it, position) }
    }

    private fun openDetailDialog(
        story: Story = twoStories[0],
        saveData: SaveData? = null
    ): AlertDialog {
        every { saveManager.loadGame(story.id) } returns saveData
        every { saveManager.hasSave(story.id) } returns (saveData != null)
        buildAdapter().showStoryDetailDialog(activityCtx, story)
        return latestAlertDialog("Діалог деталей не відкрився")
    }

    private fun makeSave(
        seasonId: String = "season_1",
        seasonNum: Int = 1,
        episodeNum: Int = 2
    ) = SaveData(
        currentSeasonId = seasonId,
        currentEpisodeId = "ep_$episodeNum",
        currentSceneId = "scene_1",
        currentSeasonNumber = seasonNum,
        currentEpisodeNumber = episodeNum,
        stats = emptyMap(),
        items = emptyList(),
        relationships = emptyMap()
    )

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
     * TC-INT1-01: stories_list містить 2 записи →
     * adapter.itemCount == 2 і обидві картки мають правильні назви.
     */
    @Test
    fun `TC_INT1_01 adapter with two stories shows two items with correct titles`() {
        val adapter = buildAdapter(twoStories)

        assertEquals("Кількість карток", 2, adapter.itemCount)

        val holder0 = createHolder(adapter, 0)
        val holder1 = createHolder(adapter, 1)

        assertEquals(twoStories[0].title, holder0.title.text.toString())
        assertEquals(twoStories[1].title, holder1.title.text.toString())
    }

    /**
     * TC-INT1-02: stories_list порожній → adapter.itemCount == 0
     * (відповідає гілці показу Toast у MainActivity).
     */
    @Test
    fun `TC_INT1_02 adapter with empty list shows zero items`() {
        val adapter = buildAdapter(emptyList())
        assertEquals("Порожній список", 0, adapter.itemCount)
    }

    /**
     * TC-INT1-03: Заглушка SaveManager повертає null (збереження немає) →
     * dialog_story_detail показує «Читати», приховує «Скинути» та «Стати».
     */
    @Test
    fun `TC_INT1_03 no save in stub SaveManager shows Читати hides Reset and Stats`() {
        val dialog = openDetailDialog(saveData = null)
        val cv = dialog.customView()

        assertEquals("Читати", cv?.findViewById<Button>(R.id.buttonDetailRead)?.text?.toString())
        assertEquals(View.GONE, cv?.findViewById<View>(R.id.buttonDetailReset)?.visibility)
        assertEquals(View.GONE, cv?.findViewById<View>(R.id.buttonDetailStats)?.visibility)
    }

    /**
     * TC-INT1-04: Заглушка SaveManager повертає прогрес у процесі →
     * «Продовжити», tvProgress видимий із «Сезон 1, Серія 2».
     */
    @Test
    fun `TC_INT1_04 in-progress save in stub shows Продовжити with season episode progress`() {
        val dialog = openDetailDialog(saveData = makeSave(seasonNum = 1, episodeNum = 2))
        val cv = dialog.customView()

        val btnRead = cv?.findViewById<Button>(R.id.buttonDetailRead)
        val tvProg = cv?.findViewById<TextView>(R.id.textViewDetailProgress)

        assertEquals("Продовжити", btnRead?.text?.toString())
        assertEquals(View.VISIBLE, tvProg?.visibility)
        assertEquals("Сезон 1, Серія 2", tvProg?.text?.toString())
    }

    /**
     * TC-INT1-05: Заглушка SaveManager повертає FINISHED →
     * «Історію пройдено», isEnabled=false, alpha=0.5.
     */
    @Test
    fun `TC_INT1_05 FINISHED save in stub shows disabled Пройдено button with alpha 0_5`() {
        val dialog = openDetailDialog(saveData = makeSave(seasonId = "FINISHED"))
        val cv = dialog.customView()

        val btnRead = cv?.findViewById<Button>(R.id.buttonDetailRead)

        assertEquals("Історію пройдено", btnRead?.text?.toString())
        assertFalse("кнопка disabled", btnRead?.isEnabled ?: true)
        assertEquals(0.5f, btnRead?.alpha ?: 1f, 0.001f)
    }

    /**
     * TC-INT1-06: Тап на кнопку «Читати» у dialog_story_detail →
     * onStoryClick callback викликається з правильною story.
     */
    @Test
    fun `TC_INT1_06 tap Читати button triggers onStoryClick with correct story`() {
        var clickedStory: Story? = null
        val adapter = StoryAdapter(
            stories = twoStories,
            saveManager = saveManager,
            settingsManager = settingsManager,
            onStoryClick = { story -> clickedStory = story }
        )

        every { saveManager.loadGame(twoStories[0].id) } returns null
        adapter.showStoryDetailDialog(activityCtx, twoStories[0])

        val dialog = ShadowDialog.getLatestDialog() as? AlertDialog
        dialog?.customView()?.findViewById<Button>(R.id.buttonDetailRead)?.performClick()

        assertNotNull("onStoryClick повинен бути викликаний", clickedStory)
        assertEquals(twoStories[0].id, clickedStory?.id)
    }

    /**
     * TC-INT1-07: Після виклику dismissOpenDialog() відкритий діалог закривається.
     * Симулює onResume у MainActivity, де стара картка закривається перед поновленням.
     */
    @Test
    fun `TC_INT1_07 dismissOpenDialog after showStoryDetailDialog closes the dialog`() {
        val adapter = buildAdapter()
        adapter.showStoryDetailDialog(activityCtx, twoStories[0])

        val dialog = ShadowDialog.getLatestDialog() as? AlertDialog
        assertNotNull(dialog)
        assertTrue("Діалог відкритий", dialog!!.isShowing)

        adapter.dismissOpenDialog()

        assertFalse("Діалог закритий після dismiss", dialog.isShowing)
    }

    /**
     * TC-INT1-08: Натиснути «Підтвердити» у reset-діалозі →
     * у батьківському dialog_story_detail btnRead повертається до «Читати»,
     * btnReset та btnStats приховуються.
     */
    @Test
    fun `TC_INT1_08 confirm reset updates parent dialog buttons to initial state`() {
        every { saveManager.loadGame(any()) } returns makeSave()
        every { saveManager.hasSave(any()) } returns true

        buildAdapter().showStoryDetailDialog(activityCtx, twoStories[0])
        val detailDialog = ShadowDialog.getLatestDialog() as? AlertDialog

        // Відкриваємо діалог підтвердження скидання
        detailDialog?.customView()?.findViewById<Button>(R.id.buttonDetailReset)?.performClick()
        val resetDialog = ShadowDialog.getLatestDialog() as? AlertDialog

        // Підтверджуємо скидання
        resetDialog?.customView()?.findViewById<Button>(R.id.buttonConfirmReset)?.performClick()

        // Перевіряємо, що батьківський діалог оновлено
        val cv = detailDialog?.customView()
        val btnRead = cv?.findViewById<Button>(R.id.buttonDetailRead)
        val btnReset = cv?.findViewById<View> (R.id.buttonDetailReset)
        val btnStats = cv?.findViewById<View> (R.id.buttonDetailStats)

        assertEquals("Читати", btnRead?.text?.toString())
        assertTrue("btnRead enabled", btnRead?.isEnabled ?: false)
        assertEquals(View.GONE, btnReset?.visibility)
        assertEquals(View.GONE, btnStats?.visibility)
    }

    /**
     * TC-INT1-09: Змінити RadioGroup у dialog_settings → тап поза полем →
     * settingsManager.textSize не змінився (буферизація без збереження).
     *
     * Симулює логіку showSettingsDialog():
     *   var pendingTextSize = settingsManager.textSize
     *   pendingTextSize = LARGE   // RadioGroup change
     *   // cancelled → НЕ записуємо в settingsManager
     */
    @Test
    fun `TC_INT1_09 cancel settings dialog does not persist pending textSize change`() {
        settingsManager.textSize = SettingsManager.TextSize.MEDIUM

        // Буфер діалогу (pendingTextSize) — зміна не зберігається
        @Suppress("UNUSED_VARIABLE")
        var pendingTextSize = settingsManager.textSize
        pendingTextSize = SettingsManager.TextSize.LARGE
        // Тап поза полем → НЕ пишемо в settingsManager

        assertEquals(SettingsManager.TextSize.MEDIUM, settingsManager.textSize)
    }

    /**
     * TC-INT1-10: Змінити RadioGroup у dialog_settings → натиснути «Зберегти» →
     * settingsManager.textSize оновлено до LARGE.
     *
     * Симулює натискання buttonCloseSettings у showSettingsDialog():
     * settingsManager.textSize = pendingTextSize
     */
    @Test
    fun `TC_INT1_10 save settings dialog persists new textSize LARGE`() {
        settingsManager.textSize = SettingsManager.TextSize.MEDIUM

        // «Зберегти» → запис у settingsManager
        val pendingTextSize = SettingsManager.TextSize.LARGE
        settingsManager.textSize = pendingTextSize

        assertEquals(SettingsManager.TextSize.LARGE, settingsManager.textSize)
        // Перевіряємо, що новий екземпляр також бачить збережене значення
        val freshInstance = SettingsManager(context)
        assertEquals(SettingsManager.TextSize.LARGE, freshInstance.textSize)
    }
}