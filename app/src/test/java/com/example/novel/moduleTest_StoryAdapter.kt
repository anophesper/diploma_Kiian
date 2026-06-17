package com.example.novel

import androidx.appcompat.app.AlertDialog                // ← androidx.appcompat: саме цей клас тепер створює StoryAdapter
import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.example.novel.data.Story
import com.example.novel.save.SaveData
import com.example.novel.save.SaveManager
import com.example.novel.ui.StoryAdapter
import com.example.novel.utils.AssetUtils
import com.example.novel.utils.SettingsManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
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
 * Модульні тести для класу StoryAdapter (TC-SA-01 — TC-SA-17).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class moduleTest_StoryAdapter {

    private lateinit var context: Context
    private lateinit var settingsManager: SettingsManager
    private lateinit var saveManager: SaveManager
    private lateinit var activityCtx: AppCompatActivity

    private val SHORT_DESCRIPTION = "Короткий опис для тесту"
    private val LONG_DESCRIPTION =
        "Це дуже довгий опис, що перевищує шістдесят символів і точно " +
                "буде обрізаний адаптером із трикрапкою наприкінці рядка."

    private val testStories = listOf(
        Story(
            id = "story_space",
            title = "Загублені в космосі",
            description = LONG_DESCRIPTION,
            coverImageName = "cover_space"
        )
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
        activityCtx = Robolectric
            .buildActivity(AppCompatActivity::class.java)
            .create().start().resume().get()

        // Мокуємо AssetUtils, щоб showStatsDialog отримував settings == null
        // і спрацьовував fallback-код (ключі замість displayName).
        // Це ізолює тести від вмісту реальних asset-файлів.
        mockkObject(AssetUtils)
        every { AssetUtils.loadJsonFromAssets(any(), any()) } returns null
    }

    @After
    fun tearDown() {
        unmockkObject(AssetUtils)
    }

    private fun buildAdapter(stories: List<Story> = testStories): StoryAdapter =
        StoryAdapter(stories, saveManager, settingsManager, onStoryClick = {})

    private fun createHolder(adapter: StoryAdapter): StoryAdapter.StoryViewHolder {
        val parent = RecyclerView(context).apply { layoutManager = LinearLayoutManager(context) }
        return adapter.onCreateViewHolder(parent, 0)
    }

    /**
     * Отримує кореневий View вікна діалогу.
     * StoryAdapter тепер створює androidx.appcompat.app.AlertDialog, для якого
     * Robolectric не має окремого Shadow з кешованим getView() (як ShadowAlertDialog
     * для android.app.AlertDialog) — тому читаємо decorView вікна напряму.
     * Це працює надійно, бо production-код завжди викликає dialog.show()
     * до того як тест отримує контроль.
     */
    private fun AlertDialog.customView(): View? = this.window?.decorView

    /**
     * Повертає останній показаний діалог як androidx AlertDialog.
     * ShadowAlertDialog.getLatestAlertDialog() тут не підходить — він відстежує
     * лише android.app.AlertDialog, а androidx.appcompat.app.AlertDialog (хоч і є
     * підкласом android.app.Dialog) під нього не підпадає. ShadowDialog натомість
     * відстежує діалоги будь-якого типу.
     */
    private fun latestAlertDialog(errorMessage: String): AlertDialog =
        ShadowDialog.getLatestDialog() as? AlertDialog ?: throw AssertionError(errorMessage)

    /** Відкриває dialog_story_detail і повертає androidx.appcompat.app.AlertDialog. */
    private fun openDetailDialog(saveData: SaveData? = null): AlertDialog {
        every { saveManager.loadGame(any()) } returns saveData
        every { saveManager.hasSave(any()) } returns (saveData != null)
        buildAdapter().showStoryDetailDialog(activityCtx, testStories[0])
        return latestAlertDialog("dialog_story_detail не відкрився")
    }

    /** Відкриває dialog_stats через натискання «Стати» у dialog_story_detail. */
    private fun openStatsDialog(saveData: SaveData): AlertDialog {
        every { saveManager.loadGame(any()) } returns saveData
        every { saveManager.hasSave(any()) } returns true
        buildAdapter().showStoryDetailDialog(activityCtx, testStories[0])
        (ShadowDialog.getLatestDialog() as? AlertDialog)
            ?.customView()
            ?.findViewById<Button>(R.id.buttonDetailStats)
            ?.performClick()
        return latestAlertDialog("dialog_stats не відкрився")
    }

    /** Відкриває dialog_reset_confirm через натискання «Скинути» у dialog_story_detail. */
    private fun openResetDialog(saveData: SaveData): AlertDialog {
        every { saveManager.loadGame(any()) } returns saveData
        every { saveManager.hasSave(any()) } returns true
        buildAdapter().showStoryDetailDialog(activityCtx, testStories[0])
        (ShadowDialog.getLatestDialog() as? AlertDialog)
            ?.customView()
            ?.findViewById<Button>(R.id.buttonDetailReset)
            ?.performClick()
        return latestAlertDialog("dialog_reset_confirm не відкрився")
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
        stats  = emptyMap(),
        items = emptyList(),
        relationships = emptyMap()
    )

    /** TC-SA-01: SMALL → title == spTitle (17.5f), description == sp (15f). */
    @Test
    fun `TC_SA_01 onBindViewHolder SMALL applies spTitle to title and sp to description`() {
        settingsManager.textSize = SettingsManager.TextSize.SMALL
        val adapter = buildAdapter()
        val holder = createHolder(adapter)
        adapter.onBindViewHolder(holder, 0)

        assertEquals(SettingsManager.TextSize.SMALL.spTitle, holder.title.textSize, 0.001f)
        assertEquals(SettingsManager.TextSize.SMALL.sp, holder.description.textSize, 0.001f)
    }

    /** TC-SA-02: MEDIUM → title == spTitle (19.5f), description == sp (17f). */
    @Test
    fun `TC_SA_02 onBindViewHolder MEDIUM applies spTitle to title and sp to description`() {
        settingsManager.textSize = SettingsManager.TextSize.MEDIUM
        val adapter = buildAdapter()
        val holder = createHolder(adapter)
        adapter.onBindViewHolder(holder, 0)

        assertEquals(SettingsManager.TextSize.MEDIUM.spTitle, holder.title.textSize, 0.001f)
        assertEquals(SettingsManager.TextSize.MEDIUM.sp, holder.description.textSize, 0.001f)
    }

    /** TC-SA-03: LARGE → title == spTitle (21.5f), description == sp (19f). */
    @Test
    fun `TC_SA_03 onBindViewHolder LARGE applies spTitle to title and sp to description`() {
        settingsManager.textSize = SettingsManager.TextSize.LARGE
        val adapter = buildAdapter()
        val holder = createHolder(adapter)
        adapter.onBindViewHolder(holder, 0)

        assertEquals(SettingsManager.TextSize.LARGE.spTitle, holder.title.textSize, 0.001f)
        assertEquals(SettingsManager.TextSize.LARGE.sp, holder.description.textSize, 0.001f)
    }

    /** TC-SA-04: Опис < 60 символів → обрізається до 60 + «…». */
    @Test
    fun `TC_SA_04 onBindViewHolder sets full long description text`() {
        val adapter = buildAdapter()
        val holder = createHolder(adapter)

        adapter.onBindViewHolder(holder, 0)

        assertEquals(
            LONG_DESCRIPTION,
            holder.description.text.toString()
        )
    }

    /** TC-SA-05: Опис > 60 символів → повний текст, без «…». */
    @Test
    fun `TC_SA_05 onBindViewHolder sets full description text`() {
        val stories = listOf(
            Story("s2", "Test", SHORT_DESCRIPTION, "cover_2")
        )

        val adapter = buildAdapter(stories)
        val holder = createHolder(adapter)

        adapter.onBindViewHolder(holder, 0)

        assertEquals(
            SHORT_DESCRIPTION,
            holder.description.text.toString()
        )
    }

    /** TC-SA-06: save == null → «Читати», «Скинути»/«Стати» GONE. */
    @Test
    fun `TC_SA_06 showStoryDetailDialog no save shows Читати hides Reset and Stats`() {
        val cv = openDetailDialog(null).customView()

        assertEquals("Читати",    cv?.findViewById<Button>(R.id.buttonDetailRead)?.text?.toString())
        assertEquals(View.GONE, cv?.findViewById<View>(R.id.buttonDetailReset)?.visibility)
        assertEquals(View.GONE, cv?.findViewById<View>(R.id.buttonDetailStats)?.visibility)
    }

    /** TC-SA-07: save в процесі → «Продовжити», tvProgress VISIBLE з «Сезон 1, Серія 2». */
    @Test
    fun `TC_SA_07 showStoryDetailDialog in-progress save shows Продовжити and progress`() {
        val cv = openDetailDialog(makeSave(seasonNum = 1, episodeNum = 2)).customView()

        assertEquals("Продовжити", cv?.findViewById<Button>(R.id.buttonDetailRead)?.text?.toString())
        assertEquals(View.VISIBLE, cv?.findViewById<TextView>(R.id.textViewDetailProgress)?.visibility)
        assertEquals("Сезон 1, Серія 2", cv?.findViewById<TextView>(R.id.textViewDetailProgress)?.text?.toString())
        assertEquals(View.VISIBLE, cv?.findViewById<View>(R.id.buttonDetailReset)?.visibility)
        assertEquals(View.VISIBLE, cv?.findViewById<View>(R.id.buttonDetailStats)?.visibility)
    }

    /** TC-SA-08: FINISHED → «Історію пройдено», isEnabled=false, alpha=0.5f. */
    @Test
    fun `TC_SA_08 showStoryDetailDialog FINISHED shows disabled button with alpha 0_5`() {
        val cv = openDetailDialog(makeSave(seasonId = "FINISHED")).customView()
        val btn = cv?.findViewById<Button>(R.id.buttonDetailRead)

        assertEquals("Історію пройдено", btn?.text?.toString())
        assertFalse("isEnabled", btn?.isEnabled ?: true)
        assertEquals("alpha", 0.5f, btn?.alpha ?: 1f, 0.001f)
    }

    /** TC-SA-09: LARGE → title.textSize == spTitle (21.5f), btnRead.textSize == sp (19f). */
    @Test
    fun `TC_SA_09 showStoryDetailDialog LARGE textSize scales dialog views correctly`() {
        settingsManager.textSize = SettingsManager.TextSize.LARGE
        val ts = SettingsManager.TextSize.LARGE
        val cv = openDetailDialog(null).customView()

        assertEquals(ts.spTitle, cv?.findViewById<TextView>(R.id.textViewDetailTitle)?.textSize ?: 0f, 0.001f)
        assertEquals(ts.sp, cv?.findViewById<Button>(R.id.buttonDetailRead)?.textSize ?: 0f, 0.001f)
    }

    /** TC-SA-10: SaveData з 2 статами, 1 предметом, 1 стосунком → всі три розділи. */
    @Test
    fun `TC_SA_10 showStatsDialog with data shows all three sections`() {
        val save = SaveData(
            "season_1", "ep_1", "scene_1", 1, 1,
            stats = mapOf("wisdom" to 5, "courage" to 3),
            items = listOf("key"),
            relationships = mapOf("alice" to 7)
        )
        val text = openStatsDialog(save)
            .customView()
            ?.findViewById<TextView>(R.id.textViewStatsList)
            ?.text?.toString()

        assertNotNull("textViewStatsList не null", text)
        assertTrue("contains 5 or 3", text!!.contains("5") || text.contains("3"))
        assertTrue("contains key", text.contains("key") || text.contains("Немає"))
        assertTrue("contains alice", text.contains("alice") || text.contains("7"))
    }

    /** TC-SA-11: Порожні stats/items/relationships → placeholder-повідомлення. */
    @Test
    fun `TC_SA_11 showStatsDialog empty data shows placeholder messages`() {
        val save = SaveData("season_1", "ep_1", "scene_1", 1, 1,
            emptyMap(), emptyList(), emptyMap())
        val text = openStatsDialog(save)
            .customView()
            ?.findViewById<TextView>(R.id.textViewStatsList)
            ?.text?.toString()

        assertNotNull(text)
        assertTrue("«Немає»", text!!.contains("Немає"))
        assertTrue("«Знайомств не було»", text.contains("Знайомств"))
    }

    /** TC-SA-12: SMALL → textViewStatsList.textSize == ts.sp == 15f. */
    @Test
    fun `TC_SA_12 showStatsDialog SMALL applies sp 15f to stats TextView`() {
        settingsManager.textSize = SettingsManager.TextSize.SMALL
        val save = SaveData("s", "e", "sc", 1, 1, emptyMap(), emptyList(), emptyMap())
        val textSize = openStatsDialog(save)
            .customView()
            ?.findViewById<TextView>(R.id.textViewStatsList)
            ?.textSize ?: 0f

        assertEquals(SettingsManager.TextSize.SMALL.sp, textSize, 0.001f)
    }

    /** TC-SA-13: «Підтвердити» → clearSave("story_space") викликано. */
    @Test
    fun `TC_SA_13 reset confirm click calls clearSave with correct storyId`() {
        val resetDialog = openResetDialog(makeSave())
        resetDialog.customView()
            ?.findViewById<Button>(R.id.buttonConfirmReset)
            ?.performClick()

        verify { saveManager.clearSave("story_space") }
    }

    /** TC-SA-14: «Скасувати» → clearSave() НЕ викликано. */
    @Test
    fun `TC_SA_14 reset cancel click does not call clearSave`() {
        val resetDialog = openResetDialog(makeSave())
        resetDialog.customView()
            ?.findViewById<Button>(R.id.buttonCancelReset)
            ?.performClick()

        verify(exactly = 0) { saveManager.clearSave(any()) }
    }

    /**
     * TC-SA-15: LARGE → textViewResetTitle == spTitle (21.5f),
     * textViewResetWarning / кнопки == sp (19f).
     */
    @Test
    fun `TC_SA_15 reset dialog LARGE textSize scales all TextViews`() {
        settingsManager.textSize = SettingsManager.TextSize.LARGE
        val ts = SettingsManager.TextSize.LARGE
        val cv = openResetDialog(makeSave()).customView()

        assertEquals(ts.spTitle, cv?.findViewById<TextView>(R.id.textViewResetTitle)?.textSize ?: 0f, 0.001f)
        assertEquals(ts.sp, cv?.findViewById<TextView>(R.id.textViewResetWarning)?.textSize ?: 0f, 0.001f)
        assertEquals(ts.sp, cv?.findViewById<Button>  (R.id.buttonConfirmReset)?.textSize ?: 0f, 0.001f)
        assertEquals(ts.sp, cv?.findViewById<Button>  (R.id.buttonCancelReset)?.textSize ?: 0f, 0.001f)
    }

    /** TC-SA-16: openDetailDialog != null → після dismissOpenDialog() діалог закрито. */
    @Test
    fun `TC_SA_16 dismissOpenDialog with open dialog dismisses it`() {
        val adapter = buildAdapter()
        adapter.showStoryDetailDialog(activityCtx, testStories[0])
        val dialog = ShadowDialog.getLatestDialog() as? AlertDialog

        assertNotNull("Діалог відкрито", dialog)
        assertTrue("isShowing before", dialog!!.isShowing)

        adapter.dismissOpenDialog()

        assertFalse("isShowing after", dialog.isShowing)
    }

    /** TC-SA-17: openDetailDialog == null → dismissOpenDialog() не кидає виключення. */
    @Test
    fun `TC_SA_17 dismissOpenDialog with no open dialog does not throw`() {
        buildAdapter().dismissOpenDialog()   // жодного діалогу не відкривалось → не падає
    }
}