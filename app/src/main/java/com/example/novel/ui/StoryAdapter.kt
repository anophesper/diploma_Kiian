package com.example.novel.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import com.example.novel.R
import com.example.novel.data.CharacterType
import com.example.novel.data.Story
import com.example.novel.data.StoryRepository
import com.example.novel.data.StorySettings
import com.example.novel.save.SaveData
import com.example.novel.save.SaveManager
import com.example.novel.utils.SettingsManager

/**
 * Adapter для відображення компактного списку історій у RecyclerView.
 * Натискання на картку відкриває діалог з деталями: повним описом, кнопками "Читати/Продовжити", "Скинути" і "Стати".
 */
class StoryAdapter(
    private val stories: List<Story>,
    private val saveManager: SaveManager,
    private val settingsManager: SettingsManager,
    private val onStoryClick: (Story) -> Unit) : RecyclerView.Adapter<StoryAdapter.StoryViewHolder>() {
    private var openDetailDialog: AlertDialog? = null

    /** Вкладений діалог "Стати"/"Скинути", відкритий над діалогом деталей (якщо є). */
    private var openNestedDialog: AlertDialog? = null

    /** Кеш storySettings за storyId — щоб не парсити повний JSON історії повторно при кожному "Стати". */
    private val storySettingsCache = mutableMapOf<String, StorySettings?>()

    /**
     * Повертає об'єкт Story за його ID, якщо він є у списку.
     * Це дозволяє уникнути повторного читання JSON з папки assets.
     */
    fun getStoryById(storyId: String): Story? {
        return stories.find { it.id == storyId }
    }

    /**
     * ViewHolder для одного елемента списку історій.
     */
    class StoryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cover: ImageView = view.findViewById(R.id.imageViewStoryCover)
        val title: TextView = view.findViewById(R.id.textViewStoryTitle)
        val description: TextView = view.findViewById(R.id.textViewStoryDescription)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StoryViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_story, parent, false)
        return StoryViewHolder(view)
    }

    @SuppressLint("DiscouragedApi")
    override fun onBindViewHolder(holder: StoryViewHolder, position: Int) {
        val story = stories[position]
        val ts = settingsManager.textSize
        holder.title.textSize = ts.spTitle
        holder.description.textSize = ts.sp
        holder.title.text = story.title
        holder.description.text = story.description

        /** Обкладинка. Якщо drawable не знайдено — очищуємо зображення, інакше
         *  через перевикористання ViewHolder'а могла б лишитись обкладинка іншої історії. */
        val coverId = holder.itemView.context.resources.getIdentifier(
            story.coverImageName, "drawable", holder.itemView.context.packageName
        )
        if (coverId != 0) holder.cover.setImageResource(coverId) else holder.cover.setImageDrawable(null)

        holder.itemView.setOnClickListener {
            showStoryDetailDialog(holder.itemView.context, story)
        }
    }

    override fun getItemCount(): Int { return stories.size }

    /**
     * Закриває верхній відкритий діалог.
     * Якщо відкритий вкладений діалог ("Стати"/"Скинути") — закриває лише його,
     * залишаючи діалог деталей історії видимим (крок назад).
     * Інакше закриває діалог деталей.
     */
    fun dismissOpenDialog() {
        val nested = openNestedDialog
        if (nested != null) {
            nested.dismiss()
        } else {
            openDetailDialog?.dismiss()
            openDetailDialog = null
        }
    }

    /**
     * Відкриває діалог з деталями обраної історії.
     *
     * Стан кнопок залежить від наявності збереження:
     * - Збереження немає → "Читати", кнопки "Скинути" і "Стати" приховані
     * - Гра в процесі → "Продовжити (сезон, серія)", всі кнопки видимі
     * - Гру повністю завершено → "Історію пройдено" (вимкнена), всі кнопки видимі
     */
    @SuppressLint("DiscouragedApi")
    fun showStoryDetailDialog(context: Context, story: Story) {
        val save = saveManager.loadGame(story.id)
        val isFinished = save?.currentSeasonId == "FINISHED"

        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_story_detail, null)
        val dialog = AlertDialog.Builder(context).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        /** Обкладинка у діалозі (та ж логіка fallback, що і в onBindViewHolder) */
        val coverId = context.resources.getIdentifier(
            story.coverImageName, "drawable", context.packageName
        )
        dialogView.findViewById<ImageView>(R.id.imageViewDetailCover).apply {
            if (coverId != 0) setImageResource(coverId) else setImageDrawable(null)
        }

        val ts = settingsManager.textSize
        dialogView.findViewById<TextView>(R.id.textViewDetailTitle).apply {
            text = story.title
            textSize = ts.spTitle
        }
        dialogView.findViewById<TextView>(R.id.textViewDetailDescription).apply {
            text = story.description
            textSize = ts.sp
        }

        val btnRead = dialogView.findViewById<Button>(R.id.buttonDetailRead)
        val btnReset = dialogView.findViewById<Button>(R.id.buttonDetailReset)
        val btnStats = dialogView.findViewById<Button>(R.id.buttonDetailStats)
        btnRead.textSize = ts.sp
        btnStats.textSize = ts.sp
        // btnReset — кнопка-іконка ("↺"), її розмір заданий у XML (34sp) і не масштабується

        val tvProgress = dialogView.findViewById<TextView>(R.id.textViewDetailProgress).also {
            it.textSize = ts.spSecondary
        }

        /** Текст, стан кнопки та відображення поточного прогресу */
        when {
            save == null -> {
                btnRead.text = "Читати"
                tvProgress.visibility = View.GONE
            }
            isFinished -> {
                btnRead.text = "Історію пройдено"
                tvProgress.text = "Всі епізоди завершено"
                tvProgress.visibility = View.VISIBLE
            }
            else -> {
                btnRead.text = "Продовжити"
                tvProgress.text = "Сезон ${save.currentSeasonNumber}, Серія ${save.currentEpisodeNumber}"
                tvProgress.visibility = View.VISIBLE
            }
        }

        btnRead.isEnabled = !isFinished
        btnRead.alpha = if (isFinished) 0.5f else 1.0f

        /** Кнопки "Скинути" та "Стати" — лише якщо є збереження */
        if (save != null) {
            btnReset.visibility = View.VISIBLE
            btnStats.visibility = View.VISIBLE
            btnStats.setOnClickListener { showStatsDialog(context, save, story.id) }
        }

        btnRead.setOnClickListener { dialog.dismiss(); onStoryClick(story) }
        btnReset.setOnClickListener {
            showResetConfirmDialog(context, story, btnRead, btnReset, btnStats, tvProgress)
        }

        openDetailDialog = dialog
        dialog.show()
    }

    /**
     * Діалог підтвердження скидання всього прогресу.
     * Показує попередження і кнопку підтвердження.
     */
    private fun showResetConfirmDialog(context: Context, story: Story, btnRead: Button, btnReset: Button, btnStats: Button, tvProgress: TextView) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_reset_confirm, null)
        val dialog = AlertDialog.Builder(context).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        openNestedDialog = dialog
        dialog.setOnDismissListener { openNestedDialog = null }

        val ts = settingsManager.textSize
        dialogView.findViewById<TextView>(R.id.textViewResetTitle).textSize = ts.spTitle
        dialogView.findViewById<TextView>(R.id.textViewResetWarning).textSize = ts.sp
        dialogView.findViewById<Button>(R.id.buttonConfirmReset).textSize = ts.sp
        dialogView.findViewById<Button>(R.id.buttonCancelReset).textSize = ts.sp

        dialogView.findViewById<Button>(R.id.buttonConfirmReset).setOnClickListener {
            saveManager.clearSave(story.id)
            dialog.dismiss()

            // Оновлюємо діалог деталей прямо зсередини — без закривання і перевідкривання
            btnRead.text = "Читати"
            btnRead.isEnabled = true
            btnRead.alpha = 1.0f
            btnReset.visibility = View.GONE
            btnStats.visibility = View.GONE
            tvProgress.visibility = View.GONE
        }
        dialogView.findViewById<Button>(R.id.buttonCancelReset).setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    /** Вікно поточних статів, предметів та стосунків гравця. */
    private fun showStatsDialog(context: Context, save: SaveData, storyId: String) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_stats, null)
        val dialog = AlertDialog.Builder(context).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        openNestedDialog = dialog
        dialog.setOnDismissListener { openNestedDialog = null }

        val settings = getStorySettings(context, storyId)

        val text = buildString {
            // 1. Стати
            appendLine("Стати:")
            val statsList = settings?.stats
            if (!statsList.isNullOrEmpty()) {
                statsList.forEach { stat ->
                    val score = save.stats[stat.id] ?: 0
                    appendLine("  ${stat.displayName}: $score")
                }
            } else {
                if (save.stats.isNotEmpty()) save.stats.forEach { (k, v) -> appendLine("  $k: $v") }
                else appendLine("  Немає доступних статів")
            }

            // 2. Предмети
            appendLine("\nПредмети:")
            if (save.items.isNotEmpty()) {
                save.items.forEach { itemId ->
                    val displayName = settings?.items?.find { it.id == itemId }?.displayName ?: itemId
                    appendLine("  • $displayName")
                }
            } else {
                appendLine("  Немає")
            }

            // 3. Стосунки
            appendLine("\nСтосунки:")
            val companionCharacters = settings?.characters?.filter { it.type == CharacterType.COMPANION }
            if (!companionCharacters.isNullOrEmpty()) {
                companionCharacters.forEach { character ->
                    val score = save.relationships[character.id] ?: 0
                    appendLine("  ${character.name}: $score")
                }
            } else {
                if (save.relationships.isNotEmpty()) save.relationships.forEach { (k, v) -> appendLine("  $k: $v") }
                else appendLine("  Знайомств ще не відбулося")
            }
        }.trimEnd()

        val ts = settingsManager.textSize
        dialogView.findViewById<TextView>(R.id.textViewStatsTitle).textSize = ts.spTitle
        dialogView.findViewById<TextView>(R.id.textViewStatsList).apply {
            this.text = text
            textSize = ts.sp
        }
        dialog.show()
    }

    /**
     * Повертає storySettings історії, завантажуючи повний JSON лише один раз
     * за весь час життя адаптера (результат, включно з null, кешується).
     */
    private fun getStorySettings(context: Context, storyId: String): StorySettings? {
        if (!storySettingsCache.containsKey(storyId)) {
            storySettingsCache[storyId] = StoryRepository(context).loadStoryContent(storyId)?.storySettings
        }
        return storySettingsCache[storyId]
    }
}