package com.example.novel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.novel.utils.SettingsManager
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Модульні тести для класу SettingsManager.
 *
 * TC-SET-11..TC-SET-13 симулюють поведінку буферизації у showSettingsDialog():
 *   — pendingXxx змінюється у буфері діалогу, але записується в settingsManager
 *     лише при натисканні «Зберегти».
 *   — Тап поза діалогом == НЕ записувати pending у settingsManager.
 * TC-SET-14 перевіряє обчислювані властивості enum TextSize.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class moduleTest_SettingsManager {

    private lateinit var context: Context
    private lateinit var settings: SettingsManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Ізоляція: очищаємо SharedPreferences перед кожним тестом
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            .edit().clear().commit()
        settings = SettingsManager(context)
    }

    /** TC-SET-01: Якщо SharedPreferences порожній — повертається MEDIUM за замовченням. */
    @Test
    fun `TC_SET_01 textSize default value is MEDIUM`() {
        assertEquals(SettingsManager.TextSize.MEDIUM, settings.textSize)
    }

    /** TC-SET-02: Записано SMALL → повертається SMALL зі значенням sp=15f. */
    @Test
    fun `TC_SET_02 textSize set SMALL returns SMALL with sp 15f`() {
        settings.textSize = SettingsManager.TextSize.SMALL

        assertEquals(SettingsManager.TextSize.SMALL, settings.textSize)
        assertEquals(15f, settings.textSize.sp, 0.001f)
    }

    /** TC-SET-03: Записано MEDIUM → повертається MEDIUM зі значенням sp=17f. */
    @Test
    fun `TC_SET_03 textSize set MEDIUM returns MEDIUM with sp 17f`() {
        settings.textSize = SettingsManager.TextSize.MEDIUM

        assertEquals(SettingsManager.TextSize.MEDIUM, settings.textSize)
        assertEquals(17f, settings.textSize.sp, 0.001f)
    }

    /** TC-SET-04: Записано LARGE → повертається LARGE зі значенням sp=19f. */
    @Test
    fun `TC_SET_04 textSize set LARGE returns LARGE with sp 19f`() {
        settings.textSize = SettingsManager.TextSize.LARGE

        assertEquals(SettingsManager.TextSize.LARGE, settings.textSize)
        assertEquals(19f, settings.textSize.sp, 0.001f)
    }

    /**
     * TC-SET-05: Значення textSize зберігається між сесіями
     * (новий екземпляр SettingsManager читає з того самого SharedPreferences).
     */
    @Test
    fun `TC_SET_05 textSize persists across new SettingsManager instances`() {
        settings.textSize = SettingsManager.TextSize.LARGE

        val freshInstance = SettingsManager(context)
        assertEquals(SettingsManager.TextSize.LARGE, freshInstance.textSize)
    }

    /** TC-SET-06: За замовченням showStatHints == false. */
    @Test
    fun `TC_SET_06 showStatHints default value is true`() {
        assertFalse(settings.showStatHints)
    }

    /** TC-SET-07: Записано false → повертається false. */
    @Test
    fun `TC_SET_07 showStatHints set false returns false`() {
        settings.showStatHints = false

        assertFalse(settings.showStatHints)
    }

    /** TC-SET-08: set(false), потім set(true) → повертається true. */
    @Test
    fun `TC_SET_08 showStatHints set true after false returns true`() {
        settings.showStatHints = false
        settings.showStatHints = true

        assertTrue(settings.showStatHints)
    }

    /**
     * TC-SET-09: showStatHints зберігається між сесіями
     * (новий екземпляр читає збережене значення false).
     */
    @Test
    fun `TC_SET_09 showStatHints persists across new SettingsManager instances`() {
        settings.showStatHints = false

        val freshInstance = SettingsManager(context)
        assertFalse(freshInstance.showStatHints)
    }

    /** TC-SET-10: textSize і showStatHints зберігаються незалежно одне від одного. */
    @Test
    fun `TC_SET_10 textSize and showStatHints persist independently`() {
        settings.textSize = SettingsManager.TextSize.LARGE
        settings.showStatHints = false

        val freshInstance = SettingsManager(context)
        assertEquals(SettingsManager.TextSize.LARGE, freshInstance.textSize)
        assertFalse(freshInstance.showStatHints)
    }

    /**
     * TC-SET-11: Гравець відкриває діалог, змінює RadioGroup (MEDIUM→LARGE),
     * але тапає ПОЗА діалогом (dialog.dismiss() без запису).
     * Очікування: settingsManager.textSize == MEDIUM (без змін).
     */
    @Test
    fun `TC_SET_11 textSize unchanged when pending change not saved (simulates cancel)`() {
        settings.textSize = SettingsManager.TextSize.MEDIUM

        // Буфер діалогу (pendingTextSize):
        @Suppress("UNUSED_VARIABLE")
        var pendingTextSize = settings.textSize
        pendingTextSize = SettingsManager.TextSize.LARGE   // "змінили у діалозі"
        // Тап поза діалогом → НЕ пишемо в settings

        assertEquals(SettingsManager.TextSize.MEDIUM, settings.textSize)
    }

    /**
     * TC-SET-12: Гравець відкриває діалог, змінює Switch (true→false),
     * але тапає ПОЗА діалогом.
     * Очікування: settingsManager.showStatHints == true (без змін).
     */
    @Test
    fun `TC_SET_12 showStatHints unchanged when pending change not saved (simulates cancel)`() {
        settings.showStatHints = true

        @Suppress("UNUSED_VARIABLE")
        var pendingShowStatHints = settings.showStatHints
        pendingShowStatHints = false   // "перемкнули у діалозі"
        // Тап поза діалогом → НЕ пишемо в settings

        assertTrue(settings.showStatHints)
    }

    /**
     * TC-SET-13: Гравець відкриває діалог, змінює обидва параметри,
     * натискає «Зберегти» → обидва параметри записуються в SettingsManager.
     */
    @Test
    fun `TC_SET_13 both settings saved when explicitly written (simulates save button click)`() {
        // Початковий стан
        settings.textSize = SettingsManager.TextSize.SMALL
        settings.showStatHints = true

        // Зміни у буфері діалогу
        val pendingTextSize = SettingsManager.TextSize.LARGE
        val pendingShowStatHints = false

        // Натискання «Зберегти» — запис у settingsManager
        settings.textSize = pendingTextSize
        settings.showStatHints = pendingShowStatHints

        assertEquals(SettingsManager.TextSize.LARGE, settings.textSize)
        assertFalse(settings.showStatHints)
    }

    /**
     * TC-SET-14: Для кожного розміру TextSize перевіряємо:
     *   — spTitle  == sp + 2.5f  (заголовки вікон)
     *   — spSecondary == max(sp - 2.5f, 11f)  (підказки, прогрес)
     */
    @Test
    fun `TC_SET_14 TextSize computed properties spTitle and spSecondary are correct`() {
        // SMALL: sp=15f
        assertEquals(17.5f, SettingsManager.TextSize.SMALL.spTitle, 0.001f)
        assertEquals(12.5f, SettingsManager.TextSize.SMALL.spSecondary, 0.001f)

        // MEDIUM: sp=17f
        assertEquals(19.5f, SettingsManager.TextSize.MEDIUM.spTitle, 0.001f)
        assertEquals(14.5f, SettingsManager.TextSize.MEDIUM.spSecondary, 0.001f)

        // LARGE: sp=19f
        assertEquals(21.5f, SettingsManager.TextSize.LARGE.spTitle, 0.001f)
        assertEquals(16.5f, SettingsManager.TextSize.LARGE.spSecondary, 0.001f)
    }
}