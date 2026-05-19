package com.rizzai.app

import com.rizzai.app.db.Profile

/**
 * Result of edge case analysis.
 * @param shouldProceed Whether to proceed with API call
 * @param warningMessage User-facing warning to display (null if none)
 * @param overrideStage Forces a specific conversation stage if not null
 * @param contextNote Additional context to append to the prompt
 */
data class EdgeCaseResult(
    val shouldProceed: Boolean,
    val warningMessage: String? = null,
    val overrideStage: String? = null,
    val contextNote: String? = null
)

/**
 * Handles all edge cases and special scenarios before calling the Grok API.
 * Checks are ordered by priority — first match returns.
 */
object EdgeCaseHandler {

    private val EMOTIONAL_KEYWORDS = listOf(
        "sad", "stressed", "crying", "miss", "hurt",
        "anxiety", "depressed", "family", "funeral",
        "worried", "scared", "lonely", "broken"
    )

    /**
     * Analyze the parsed conversation and profile for edge cases.
     * Returns an EdgeCaseResult that determines how to proceed.
     */
    fun analyze(messages: List<ChatMessage>, profile: Profile): EdgeCaseResult {
        // 1. OCR_FAILED: No messages detected
        if (messages.isEmpty()) {
            return EdgeCaseResult(
                shouldProceed = false,
                warningMessage = "Couldn't read the chat clearly. Try again or paste manually."
            )
        }

        // 2. NO_HER_MESSAGES: Only user's messages detected
        if (messages.none { it.sender == "her" }) {
            return EdgeCaseResult(
                shouldProceed = false,
                warningMessage = "Only your messages detected. Make sure the chat is visible on screen."
            )
        }

        // 3. GROUP_CHAT: Multiple distinct senders detected
        val herMessages = messages.filter { it.sender == "her" }
        if (isLikelyGroupChat(herMessages)) {
            return EdgeCaseResult(
                shouldProceed = false,
                warningMessage = "Looks like a group chat. Switch to a DM for better suggestions."
            )
        }

        // 4. EMOTIONAL_CONVO: Sensitive topic detected
        val herText = herMessages.joinToString(" ") { it.text.lowercase() }
        if (EMOTIONAL_KEYWORDS.any { herText.contains(it) }) {
            return EdgeCaseResult(
                shouldProceed = true,
                warningMessage = "Switching to supportive mode.",
                overrideStage = "emotional"
            )
        }

        // 5. COLD_CONVO_REVIVAL: No interaction for 48+ hours
        val hoursSinceLastMessage = (System.currentTimeMillis() - profile.lastMessageTimestamp)
        val fortyEightHours = 172_800_000L
        val oneWeek = 604_800_000L

        if (hoursSinceLastMessage > oneWeek) {
            // Gone cold for a week+ — needs a strong pattern interrupt
            return EdgeCaseResult(
                shouldProceed = true,
                overrideStage = "revival",
                contextNote = "She hasn't replied in over a week. Open with something unexpected — an observation, a callback to a shared memory, or a genuine question. No 'hey' openers."
            )
        } else if (hoursSinceLastMessage > fortyEightHours) {
            return EdgeCaseResult(
                shouldProceed = true,
                overrideStage = "revival"
            )
        }

        // 6. LOW_ENGAGEMENT: Engagement score critically low
        if (profile.engagementScore <= 3) {
            return EdgeCaseResult(
                shouldProceed = true,
                overrideStage = "revival"
            )
        }

        // 7. SHORT_REPLY: Her last message was very brief
        val lastHerMessage = herMessages.lastOrNull()
        if (lastHerMessage != null && lastHerMessage.text.split(" ").size < 5) {
            return EdgeCaseResult(
                shouldProceed = true,
                contextNote = "Her last reply was very short — ask one good question, don't overload."
            )
        }

        // 8. READY_TO_CLOSE: High engagement + escalating stage
        if (profile.engagementScore >= 8 && profile.conversationStage == "escalating") {
            return EdgeCaseResult(
                shouldProceed = true,
                contextNote = "Engagement is high. One of the 3 replies should naturally suggest meeting up or exchanging numbers."
            )
        }

        // No edge case — proceed normally
        return EdgeCaseResult(shouldProceed = true)
    }

    /**
     * Heuristic to detect group chats.
     * If "her" messages have widely varying X positions, it's likely multiple people.
     */
    private fun isLikelyGroupChat(herMessages: List<ChatMessage>): Boolean {
        if (herMessages.size < 3) return false

        // In a group chat, messages from different people will have
        // noticeably different Y-gap patterns and text style variations
        // Simple heuristic: check if there are significantly different
        // vertical gaps suggesting multiple conversation threads
        val yPositions = herMessages.map { it.yPosition }
        val gaps = yPositions.zipWithNext { a, b -> b - a }

        if (gaps.isEmpty()) return false

        val avgGap = gaps.average()
        val largeGaps = gaps.count { it > avgGap * 3 }

        // If there are multiple large gaps with many messages, might be group
        return largeGaps >= 2 && herMessages.size > 6
    }
}
