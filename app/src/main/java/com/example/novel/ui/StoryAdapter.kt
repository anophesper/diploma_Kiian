package com.example.novel.ui

import android.app.AlertDialog
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.example.novel.R
import com.example.novel.data.Story
import com.example.novel.data.StoryContent
import com.example.novel.save.SaveManager

/**
 * Adapter для відображення списку історій у RecyclerView.
 */
class StoryAdapter(
    private val stories: List<Story>,
    private val saveManager: SaveManager,
    private val onStoryClick: (Story) -> Unit) : RecyclerView.Adapter<StoryAdapter.StoryViewHolder>() {

    /**
     * ViewHolder для одного елемента списку історій.
     */
    class StoryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.textViewStoryTitle)
        val description: TextView = view.findViewById(R.id.textViewStoryDescription)
        val buttonRead: Button = view.findViewById(R.id.buttonRead)
        val buttonRestart: Button = view.findViewById(R.id.buttonRestart)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StoryViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_story, parent, false)
        return StoryViewHolder(view)
    }

    override fun onBindViewHolder(holder: StoryViewHolder, position: Int) {
        val story = stories[position]
        holder.title.text = story.title
        holder.description.text = story.description

        fun updateButtonsState() {
            val save = saveManager.loadGame(story.id)
            if (save != null) {
                holder.buttonRead.text = "Продовжити (${save.currentSeasonId},${save.currentEpisodeId})"

                if (save.currentSeasonId != null && save.currentEpisodeId != null){
                    holder.buttonRead.isEnabled = true
                    holder.buttonRead.alpha = 1.0f
                } else {
                    holder.buttonRead.text = "Історію пройдено"
                    holder.buttonRead.isEnabled = false
                    holder.buttonRead.alpha = 0.5f
                }
                holder.buttonRestart.visibility = View.VISIBLE
            } else {
                holder.buttonRead.text = "Читати"
                holder.buttonRead.isEnabled = true
                holder.buttonRead.alpha = 1.0f
                holder.buttonRestart.visibility = View.GONE
            }
        }

        updateButtonsState()

        holder.buttonRead.setOnClickListener {
            onStoryClick(story)
        }

        holder.buttonRestart.setOnClickListener {
            saveManager.clearSave(story.id)
            updateButtonsState()
        }
    }
    override fun getItemCount(): Int = stories.size
}