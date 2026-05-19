package com.rizzai.app

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rizzai.app.db.Profile

/**
 * RecyclerView adapter for profile list items.
 * Shows avatar, name, platform badge, engagement bar, stage, and last active time.
 */
class ProfileAdapter(
    private val onItemClick: (Profile) -> Unit,
    private val onSetActive: (Profile) -> Unit
) : ListAdapter<Profile, ProfileAdapter.ProfileViewHolder>(ProfileDiffCallback()) {

    fun getProfileAt(position: Int): Profile = getItem(position)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProfileViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_profile, parent, false)
        return ProfileViewHolder(view)
    }

    override fun onBindViewHolder(holder: ProfileViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ProfileViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val avatarLetter: TextView = view.findViewById(R.id.avatar_letter)
        private val profileName: TextView = view.findViewById(R.id.profile_name)
        private val platformBadge: TextView = view.findViewById(R.id.platform_badge)
        private val engagementBar: ProgressBar = view.findViewById(R.id.engagement_bar)
        private val stageLabel: TextView = view.findViewById(R.id.stage_label)
        private val lastActive: TextView = view.findViewById(R.id.last_active)

        fun bind(profile: Profile) {
            // Avatar letter
            avatarLetter.text = profile.name.firstOrNull()?.uppercase() ?: "?"

            // Name
            profileName.text = profile.name

            // Platform badge
            platformBadge.text = profile.platform.replaceFirstChar { it.uppercase() }
            val badgeColor = when (profile.platform.lowercase()) {
                "instagram" -> R.color.instagram_purple
                "whatsapp" -> R.color.whatsapp_green
                "tinder" -> R.color.tinder_coral
                "bumble" -> R.color.bumble_yellow
                else -> R.color.grey_dark
            }
            val badgeBg = platformBadge.background as? GradientDrawable
                ?: GradientDrawable().also { platformBadge.background = it }
            badgeBg.setColor(ContextCompat.getColor(itemView.context, badgeColor))
            badgeBg.cornerRadius = 40f

            // Engagement bar
            engagementBar.progress = profile.engagementScore
            val progressColor = when {
                profile.engagementScore <= 3 -> R.color.engagement_low
                profile.engagementScore <= 6 -> R.color.engagement_mid
                else -> R.color.engagement_high
            }
            engagementBar.progressTintList = ContextCompat.getColorStateList(
                itemView.context, progressColor
            )

            // Stage label
            stageLabel.text = when (profile.conversationStage) {
                "opener" -> itemView.context.getString(R.string.stage_opener)
                "building" -> itemView.context.getString(R.string.stage_building)
                "escalating" -> itemView.context.getString(R.string.stage_escalating)
                "close" -> itemView.context.getString(R.string.stage_close)
                "revival" -> itemView.context.getString(R.string.stage_revival)
                else -> profile.conversationStage
            }

            // Last active (relative time)
            lastActive.text = getRelativeTime(profile.lastMessageTimestamp)

            // Click handlers
            itemView.setOnClickListener { onItemClick(profile) }
            itemView.setOnLongClickListener {
                onSetActive(profile)
                true
            }
        }

        private fun getRelativeTime(timestamp: Long): String {
            val diff = System.currentTimeMillis() - timestamp
            val minutes = diff / 60_000
            val hours = minutes / 60
            val days = hours / 24

            return when {
                minutes < 1 -> "Just now"
                minutes < 60 -> "${minutes}m ago"
                hours < 24 -> "${hours}h ago"
                days < 7 -> "${days}d ago"
                else -> "${days / 7}w ago"
            }
        }
    }

    class ProfileDiffCallback : DiffUtil.ItemCallback<Profile>() {
        override fun areItemsTheSame(old: Profile, new: Profile) = old.id == new.id
        override fun areContentsTheSame(old: Profile, new: Profile) = old == new
    }
}
