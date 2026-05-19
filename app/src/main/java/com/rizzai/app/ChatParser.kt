package com.rizzai.app

import com.google.mlkit.vision.text.Text

/**
 * Represents a single chat message detected from OCR.
 * @param sender Either "her" (left-aligned) or "me" (right-aligned)
 * @param text The message content
 * @param yPosition The vertical position on screen for chronological ordering
 */
data class ChatMessage(
    val sender: String,
    val text: String,
    val yPosition: Int
)

/**
 * Converts ML Kit VisionText output into a structured conversation.
 * Uses horizontal position to determine message sender (left = her, right = me).
 */
object ChatParser {

    // UI chrome and noise patterns to filter out (case insensitive)
    private val NOISE_PATTERNS = listOf(
        "send", "type a message", "message…", "message...",
        "active now", "online", "delivered", "seen", "read",
        "yesterday", "today", "typing", "last seen",
        "replying to", "forwarded", "edited",
        // Instagram DM chrome
        "send message", "react", "reply", "more",
        // WhatsApp chrome
        "voice message", "audio", "photo", "video",
        // Tinder / Bumble
        "keep the conversation going", "say something",
        "match", "super like", "boost",
        // Generic status
        "muted", "blocked", "follow", "following"
    )

    // Regex for purely numeric/time strings like "2:34", "12:00 PM", "Yesterday"
    private val TIME_PATTERN = Regex(
        "^\\d{1,2}(:\\d{2})?\\s*(am|pm|AM|PM)?$|^\\d+$|^\\d+\\s*(min|hr|sec|m|h|s)\\s*ago$",
        RegexOption.IGNORE_CASE
    )

    /**
     * Parse VisionText into structured chat messages.
     *
     * @param visionText The ML Kit text recognition result
     * @param screenWidth The device screen width in pixels
     * @return Chronologically sorted list of ChatMessage objects
     */
    fun parse(visionText: Text, screenWidth: Int): List<ChatMessage> {
        val messages = mutableListOf<ChatMessage>()

        for (block in visionText.textBlocks) {
            val boundingBox = block.boundingBox ?: continue
            val text = block.text.trim()

            // Filter: skip text under 4 characters
            if (text.length < 4) continue

            // Filter: skip UI chrome and noise
            if (isNoiseText(text)) continue

            // Determine sender based on horizontal position
            val centerX = boundingBox.centerX().toFloat()
            val ratio = centerX / screenWidth.toFloat()

            val sender = when {
                ratio < 0.45f -> "her"   // Left side = her messages
                ratio > 0.55f -> "me"    // Right side = my messages
                else -> continue         // Center = UI element, skip
            }

            messages.add(
                ChatMessage(
                    sender = sender,
                    text = text,
                    yPosition = boundingBox.top
                )
            )
        }

        // Sort by vertical position for chronological order
        return messages.sortedBy { it.yPosition }
    }

    /**
     * Format parsed messages into a prompt-friendly string.
     * Output: "Her: [message]\nMe: [message]\n..."
     */
    fun formatForPrompt(messages: List<ChatMessage>): String {
        return messages.joinToString("\n") { msg ->
            val label = if (msg.sender == "her") "Her" else "Me"
            "$label: ${msg.text}"
        }
    }

    /**
     * Check if text is UI noise that should be filtered out.
     */
    private fun isNoiseText(text: String): Boolean {
        val lower = text.lowercase().trim()

        // Check against known noise patterns
        if (NOISE_PATTERNS.any { lower == it || lower.startsWith(it) }) {
            return true
        }

        // Check if purely numeric or timestamp
        if (TIME_PATTERN.matches(lower)) {
            return true
        }

        return false
    }
}
