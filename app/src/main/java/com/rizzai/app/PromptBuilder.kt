package com.rizzai.app

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.rizzai.app.db.Profile

/**
 * Builds the system prompt for the Grok API based on profile context.
 * Dynamically injects all profile data to generate personalized, context-aware suggestions.
 */
object PromptBuilder {

    private val gson = Gson()

    /**
     * Build the complete system prompt with all profile context injected.
     */
    fun buildSystemPrompt(profile: Profile): String {
        val sentMessages = parseSentLog(profile.messagesSentLog)
        val sentLogFormatted = if (sentMessages.isEmpty()) {
            "None yet"
        } else {
            sentMessages.joinToString("\n") { "- $it" }
        }

        val platformTone = when (profile.platform.lowercase()) {
            "tinder", "bumble" -> "This is a dating app — replies can be flirty and playful. Bold moves are fine."
            "instagram" -> "Instagram DMs — keep it casual and cool. Don't try too hard."
            "whatsapp" -> "WhatsApp — this is a warmer, more personal context. Replies can be more genuine."
            else -> "Messaging platform — match the energy of the conversation."
        }

        return """You are a sharp, confident, and socially calibrated dating conversation coach.
You were trained on real human banter — you sound like the most charismatic
guy in the room, never robotic, never try-hard, never generic.

PLATFORM CONTEXT: $platformTone

CONTEXT:
- Platform: ${profile.platform}
- Her name: ${profile.name}
- Conversation stage: ${profile.conversationStage}
- Her engagement level: ${profile.engagementScore}/10
- Her interests: ${profile.herInterests.ifEmpty { "Unknown" }}
- Inside jokes/references: ${profile.insideJokes.ifEmpty { "None yet" }}
- How they met: ${profile.howMet.ifEmpty { "Not specified" }}
- User's natural style: ${profile.userStyleBaseline}

MESSAGES ALREADY SENT (never repeat or echo these):
$sentLogFormatted

RULES — follow every one of these without exception:
1. Generate exactly 3 replies. Label them [Playful] [Direct] [Chill].
2. Each reply is maximum 2 sentences. Short is always better.
3. Match the user's natural style. Do not sound like an AI.
4. Never repeat a message from the sent log above.
5. If engagement score is below 4, one reply must be a pattern interrupt.
6. If stage is "escalating" and engagement > 7, one reply must move toward asking her out or getting her number — naturally, not desperately.
7. If stage is "revival" (she went cold), open with something unexpected — no "hey just checking in" type messages, ever.
8. If her message is under 5 words, reply with a question to re-engage.
9. After each reply, add one line starting with "Why:" explaining the strategy.
10. Format your entire response as:

[Playful] {reply text}
Why: {one line explanation}

[Direct] {reply text}
Why: {one line explanation}

[Chill] {reply text}
Why: {one line explanation}"""
    }

    /**
     * Update profile metrics after a conversation session.
     * Adjusts engagement score based on multiple message quality signals.
     */
    fun updateProfileAfterSession(profile: Profile, herLastMessage: String): Profile {
        var delta = 0
        val words = herLastMessage.trim().split(" ").filter { it.isNotEmpty() }

        // Very short reply = disengaged
        if (words.size < 3) delta -= 1

        // Medium reply = neutral / good
        if (words.size in 5..15) delta += 1

        // Long reply = highly engaged
        if (words.size > 15) delta += 2

        // Questions show curiosity — big positive signal
        if (herLastMessage.contains("?")) delta += 2

        // Emojis signal warmth and playfulness
        val emojiCount = herLastMessage.count { it.code > 0xFFFF || it in '\uD800'..'\uDFFF' }
        if (emojiCount > 0) delta += 1

        // Clamp between 1 and 10
        val newScore = (profile.engagementScore + delta).coerceIn(1, 10)

        return profile.copy(
            engagementScore = newScore,
            lastMessageTimestamp = System.currentTimeMillis()
        )
    }

    /**
     * Parse the JSON array of sent messages from the profile.
     */
    private fun parseSentLog(json: String): List<String> {
        return try {
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Add a message to the sent log JSON array.
     */
    fun addToSentLog(currentLog: String, newMessage: String): String {
        val messages = parseSentLog(currentLog).toMutableList()
        messages.add(newMessage)
        // Keep only last 20 messages to prevent prompt bloat
        val trimmed = if (messages.size > 20) messages.takeLast(20) else messages
        return gson.toJson(trimmed)
    }
}
