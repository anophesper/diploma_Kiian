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
import androidx.fragment.app.FragmentManager
import androidx.recyclerview.widget.RecyclerView
import com.example.novel.R
import com.example.novel.data.Story
import com.example.novel.save.ResetBottomSheet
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
        /** Показуємо лише перше речення опису */
        holder.description.text = story.description.substringBefore(".") + "."

        /** Завантажуємо обкладинку якщо є */
        val coverId = holder.itemView.context.resources.getIdentifier(
            story.coverImageName, "drawable", holder.itemView.context.packageName
        )
        if (coverId != 0) holder.cover.setImageResource(coverId)

        holder.itemView.setOnClickListener {
            showStoryDetailDialog(holder.itemView.context, story)
        }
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
    private fun showStoryDetailDialog(context: Context, story: Story) {
        val save = saveManager.loadGame(story.id)
        val isFinished = save?.currentSeasonId == "FINISHED"
        val isInProgress = save != null && !isFinished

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
            isFinished -> "Історію пройдено"
            isInProgress -> "Продовжити"
            else -> "Читати"
        }
        btnRead.isEnabled = !isFinished
        btnRead.alpha = if (isFinished) 0.5f else 1.0f

        /** Кнопки "Скинути" та "Стати" — лише якщо є збереження */
        if (save != null) {
            btnReset.visibility = View.VISIBLE
            btnStats.visibility = View.VISIBLE
        }

        btnRead.setOnClickListener {
            dialog.dismiss()
            onStoryClick(story)
        }

        btnReset.setOnClickListener {
            dialog.dismiss()
            showResetDialog(context, story, save!!, isInProgress)
        }

        btnStats.setOnClickListener {
            showStatsDialog(context, save!!)
        }

        dialog.show()
    }

    /**
     * Відкриває компактний діалог скидання прогресу з трьома опціями.
     *
     * Логіка активності:
     * - "Скинути серію"   — активна тільки якщо гра в процесі (не FINISHED)
     * - "Скинути сезон"   — завжди активна при наявності збереження
     * - "Скинути все"     — завжди активна при наявності збереження
     */
    private fun showResetDialog(
        context: Context,
        story: Story,
        save: SaveData,
        isInProgress: Boolean
    ) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_reset_ingame, null)
        val dialog = AlertDialog.Builder(context).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val btnEpisode = dialogView.findViewById<Button>(R.id.buttonResetEpisode)
        val btnSeason = dialogView.findViewById<Button>(R.id.buttonResetSeason)
        val btnAll = dialogView.findViewById<Button>(R.id.buttonResetAll)

        /** "Скинути серію" недоступна якщо гра завершена */
        btnEpisode.isEnabled = isInProgress
        btnEpisode.alpha = if (isInProgress) 1.0f else 0.4f

        btnEpisode.setOnClickListener {
            dialog.dismiss()
            handleReset(ResetBottomSheet.ResetType.EPISODE, story, save)
        }
        btnSeason.setOnClickListener {
            dialog.dismiss()
            handleReset(ResetBottomSheet.ResetType.SEASON, story, save)
        }
        btnAll.setOnClickListener {
            dialog.dismiss()
            handleReset(ResetBottomSheet.ResetType.ALL, story, save)
        }

        dialog.show()
    }

    /**
     * Показує вікно з поточними статами, предметами та стосунками гравця.
     */
    private fun showStatsDialog(context: Context, save: SaveData) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_stats, null)
        val dialog = AlertDialog.Builder(context).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val sb = StringBuilder()

        if (save.stats.isNotEmpty()) {
            sb.appendLine("Стати:")
            save.stats.forEach { (k, v) -> sb.appendLine("  $k: $v") }
        }
        if (save.items.isNotEmpty()) {
            sb.appendLine("\nПредмети:")
            save.items.forEach { sb.appendLine("  • $it") }
        }
        if (save.relationships.isNotEmpty()) {
            sb.appendLine("\nСтосунки:")
            save.relationships.forEach { (k, v) -> sb.appendLine("  $k: $v") }
        }
        if (sb.isEmpty()) sb.append("Ще нічого не зібрано.")

        dialogView.findViewById<TextView>(R.id.textViewStatsList).text = sb.toString().trimEnd()
        dialog.show()
    }

    /**
     * Виконує скидання прогресу відповідно до обраного типу.
     *
     * - EPISODE: відновлює стан зі знімку на початку поточної серії.
     *   Знімок лишається незмінним для можливості повторного скидання.
     * - SEASON:  відновлює стан зі знімку першої серії поточного сезону.
     *   Знімки решти серій сезону видаляються, перша лишається.
     * - ALL:     повністю видаляє збереження.
     */
    private fun handleReset(resetType: ResetBottomSheet.ResetType, story: Story, save: SaveData) {
        when (resetType) {
            ResetBottomSheet.ResetType.ALL -> {
                saveManager.clearSave(story.id)
            }

            ResetBottomSheet.ResetType.EPISODE -> {
                val key = "${save.currentSeasonId}/${save.currentEpisodeId}"
                val snapshot = save.episodeSnapshots[key] ?: return
                /** Знімок лишаємо — він потрібен для повторних скидань */
                saveManager.saveGame(
                    story.id,
                    SaveData(
                        currentSeasonId = save.currentSeasonId,
                        currentEpisodeId = save.currentEpisodeId,
                        currentSceneId = "RESET_TO_EPISODE_START",
                        stats = snapshot.stats,
                        items = snapshot.items,
                        relationships = snapshot.relationships,
                        episodeSnapshots = save.episodeSnapshots
                    )
                )
            }

            ResetBottomSheet.ResetType.SEASON -> {
                val firstKey = save.episodeSnapshots.keys
                    .filter { it.startsWith("${save.currentSeasonId}/") }
                    .minOrNull() ?: return
                val snapshot = save.episodeSnapshots[firstKey] ?: return

                /** Прибираємо знімки серій поточного сезону крім першої */
                val updatedSnapshots = save.episodeSnapshots.filterKeys {
                    !it.startsWith("${save.currentSeasonId}/") || it == firstKey
                }

                saveManager.saveGame(
                    story.id,
                    SaveData(
                        currentSeasonId = save.currentSeasonId,
                        currentEpisodeId = firstKey.substringAfter("/"),
                        currentSceneId = "RESET_TO_SEASON_START",
                        stats = snapshot.stats,
                        items = snapshot.items,
                        relationships = snapshot.relationships,
                        episodeSnapshots = updatedSnapshots
                    )
                )
            }
        }
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = stories.size
}