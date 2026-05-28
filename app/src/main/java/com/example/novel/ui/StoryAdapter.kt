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
import com.example.novel.data.Story
import com.example.novel.data.StoryRepository
import com.example.novel.save.SaveData
import com.example.novel.save.SaveManager

/**
 * Adapter для відображення компактного списку історій у RecyclerView.
 * Натискання на картку відкриває діалог з деталями: повним описом, кнопками "Читати/Продовжити", "Скинути" і "Стати".
 */
class StoryAdapter(
    private val stories: List<Story>,
    private val saveManager: SaveManager,
    private val onStoryClick: (Story) -> Unit) : RecyclerView.Adapter<StoryAdapter.StoryViewHolder>() {
    private var openDetailDialog: AlertDialog? = null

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
        holder.title.text = story.title
        /** Показуємо лише першу частину опису */
        holder.description.text = story.description.take(60).trimEnd().let {
            if (story.description.length > 60) "$it…" else it
        }

        /** Завантажуємо обкладинку якщо є */
        val coverId = holder.itemView.context.resources.getIdentifier(
            story.coverImageName, "drawable", holder.itemView.context.packageName
        )
        if (coverId != 0) holder.cover.setImageResource(coverId)

        holder.itemView.setOnClickListener {
            showStoryDetailDialog(holder.itemView.context, story)
        }
    }

    override fun getItemCount(): Int { return stories.size }

    /**
     * Закриває відкритий діалог деталей, якщо він існує.
     */
    fun dismissOpenDialog() {
        openDetailDialog?.dismiss()
        openDetailDialog = null
    }

    /**
     * Відкриває діалог з деталями обраної історії.
     *
     * Стан кнопок залежить від наявності збереження:
     * - Збереження немає          → "Читати", кнопки "Скинути" і "Стати" приховані
     * - Гра в процесі             → "Продовжити (сезон, серія)", всі кнопки видимі
     * - Гру повністю завершено    → "Історію пройдено" (вимкнена), всі кнопки видимі
     */
    @SuppressLint("DiscouragedApi")
    fun showStoryDetailDialog(context: Context, story: Story) {
        val save = saveManager.loadGame(story.id)
        val isFinished = save?.currentSeasonId == "FINISHED"

        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_story_detail, null)
        val dialog = AlertDialog.Builder(context).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        /** Обкладинка у діалозі */
        val coverId = context.resources.getIdentifier(
            story.coverImageName, "drawable", context.packageName
        )
        dialogView.findViewById<ImageView>(R.id.imageViewDetailCover)
            .also { if (coverId != 0) it.setImageResource(coverId) }

        dialogView.findViewById<TextView>(R.id.textViewDetailTitle).text = story.title
        dialogView.findViewById<TextView>(R.id.textViewDetailDescription).text = story.description

        val btnRead = dialogView.findViewById<Button>(R.id.buttonDetailRead)
        val btnReset = dialogView.findViewById<Button>(R.id.buttonDetailReset)
        val btnStats = dialogView.findViewById<Button>(R.id.buttonDetailStats)

        /** Текст і стан кнопки читання */
        btnRead.text = when {
            save == null -> "Читати"
            isFinished -> "Історію пройдено"
            else -> "Продовжити (Сезон ${save.currentSeasonNumber}, Серія ${save.currentEpisodeNumber})"
        }
        btnRead.isEnabled = !isFinished
        btnRead.alpha = if (isFinished) 0.5f else 1.0f

        /** Кнопки "Скинути" та "Стати" — лише якщо є збереження */
        if (save != null) {
            btnReset.visibility = View.VISIBLE
            btnStats.visibility = View.VISIBLE
        }

        btnRead.setOnClickListener { dialog.dismiss(); onStoryClick(story) }
        btnReset.setOnClickListener { dialog.dismiss(); showResetConfirmDialog(context, story) }
        btnStats.setOnClickListener { showStatsDialog(context, save!!, story.id) }

        openDetailDialog = dialog
        dialog.show()
    }

    /**
     * Діалог підтвердження скидання всього прогресу.
     * Показує попередження і кнопку підтвердження.
     */
    private fun showResetConfirmDialog(context: Context, story: Story) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_reset_confirm, null)
        val dialog = AlertDialog.Builder(context).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogView.findViewById<Button>(R.id.buttonConfirmReset).setOnClickListener {
            saveManager.clearSave(story.id)
            dialog.dismiss()
            @Suppress("NotifyDataSetChanged")
            notifyDataSetChanged()
        }
        dialogView.findViewById<Button>(R.id.buttonCancelReset).setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    /**
     * Показує вікно з поточними статами, предметами та стосунками гравця.
     */
    private fun showStatsDialog(context: Context, save: SaveData, storyId: String) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_stats, null)
        val dialog = AlertDialog.Builder(context).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        // Завантажуємо повні налаштування історії, щоб знайти базові стати та персонажів
        val storyRepository = StoryRepository(context)
        val storyContent = storyRepository.loadStoryContent(storyId)
        val settings = storyContent?.storySettings

        // Складаємо список ID усіх зареєстрованих персонажів
        val characterIds = settings?.characters?.map { it.id } ?: emptyList()

        // Усі ключі з passingScores, які не є персонажами, вважаються загальними статами (напр. "природа", "скаут")
        val allPossibleStats = settings?.passingScores?.keys?.filter { it !in characterIds } ?: emptyList()

        val text = buildString {
            // 1. Виведення ігрових статів
            appendLine("Стати:")
            if (allPossibleStats.isNotEmpty()) {
                allPossibleStats.forEach { stat ->
                    val currentScore = save.stats[stat] ?: 0
                    appendLine("  $stat: $currentScore")
                }
            } else {
                // Резервний варіант, якщо JSON не завантажився
                if (save.stats.isNotEmpty()) {
                    save.stats.forEach { (k, v) -> appendLine("  $k: $v") }
                } else {
                    appendLine("  Немає доступних статів")
                }
            }

            // 2. Виведення інвентарю предметів
            appendLine("\nПредмети:")
            if (save.items.isNotEmpty()) {
                save.items.forEach { appendLine("  • $it") }
            } else {
                appendLine("  Немає")
            }

            // 3. Виведення рівнів стосунків з компаньйонами/NPC
            appendLine("\nСтосунки:")
            if (settings?.characters != null && settings.characters.isNotEmpty()) {
                settings.characters.forEach { character ->
                    val currentRelationship = save.relationships[character.id] ?: 0
                    appendLine("  ${character.name}: $currentRelationship")
                }
            } else {
                // Резервний варіант
                if (save.relationships.isNotEmpty()) {
                    save.relationships.forEach { (k, v) -> appendLine("  $k: $v") }
                } else {
                    appendLine("  Знайомств ще не відбулося")
                }
            }
        }.trimEnd()

        dialogView.findViewById<TextView>(R.id.textViewStatsList).text = text
        dialog.show()
    }
}