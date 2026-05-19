package com.rizzai.app.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity representing a person the user is chatting with.
 * Each profile stores context that helps generate better, more personalized reply suggestions.
 */
@Entity(tableName = "profiles")
data class Profile(
    @PrimaryKey val id: String,                // format: "platform_username" e.g. "instagram_sarah"
    val name: String,
    val platform: String,                      // "instagram" | "whatsapp" | "tinder" | "bumble" | "other"
    val howMet: String = "",
    val herInterests: String = "",             // comma-separated e.g. "gym,travel,coffee"
    val insideJokes: String = "",              // e.g. "pizza joke, she hates mornings"
    val conversationStage: String = "opener",  // "opener" | "building" | "escalating" | "close" | "revival"
    val engagementScore: Int = 5,              // 1 to 10
    val lastMessageTimestamp: Long = System.currentTimeMillis(),
    val messagesSentLog: String = "[]",        // JSON array of strings — messages already sent
    val userStyleBaseline: String = "casual"   // "casual" | "witty" | "direct" | "deep"
)
