package com.rizzai.app

import com.rizzai.app.db.Profile
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for PromptBuilder.
 */
class PromptBuilderTest {

    private fun createTestProfile() = Profile(
        id = "instagram_sarah",
        name = "Sarah",
        platform = "instagram",
        howMet = "matched on Tinder",
        herInterests = "gym,travel,coffee",
        insideJokes = "pizza joke, she hates mornings",
        conversationStage = "building",
        engagementScore = 7,
        lastMessageTimestamp = System.currentTimeMillis(),
        messagesSentLog = """["Hey there!","Love your travel pics","What's your favorite city?"]""",
        userStyleBaseline = "witty"
    )

    @Test
    fun `buildSystemPrompt contains all profile fields`() {
        val profile = createTestProfile()
        val prompt = PromptBuilder.buildSystemPrompt(profile)

        // Assert platform is present
        assertTrue("Platform missing", prompt.contains("instagram"))

        // Assert name is present
        assertTrue("Name missing", prompt.contains("Sarah"))

        // Assert engagement score is present
        assertTrue("Engagement score missing", prompt.contains("7/10"))

        // Assert interests are present
        assertTrue("Interests missing", prompt.contains("gym,travel,coffee"))

        // Assert inside jokes are present
        assertTrue("Inside jokes missing", prompt.contains("pizza joke"))

        // Assert how met is present
        assertTrue("How met missing", prompt.contains("matched on Tinder"))

        // Assert conversation stage is present
        assertTrue("Stage missing", prompt.contains("building"))

        // Assert user style is present
        assertTrue("Style missing", prompt.contains("witty"))

        // Assert sent messages are included
        assertTrue("Sent log missing", prompt.contains("Hey there!"))
        assertTrue("Sent log missing", prompt.contains("Love your travel pics"))
        assertTrue("Sent log missing", prompt.contains("What's your favorite city?"))
    }

    @Test
    fun `buildSystemPrompt contains all 10 rules`() {
        val profile = createTestProfile()
        val prompt = PromptBuilder.buildSystemPrompt(profile)

        // Check all 10 rules are present
        assertTrue(prompt.contains("[Playful]"))
        assertTrue(prompt.contains("[Direct]"))
        assertTrue(prompt.contains("[Chill]"))
        assertTrue(prompt.contains("maximum 2 sentences"))
        assertTrue(prompt.contains("pattern interrupt"))
        assertTrue(prompt.contains("asking her out"))
        assertTrue(prompt.contains("revival"))
        assertTrue(prompt.contains("re-engage"))
        assertTrue(prompt.contains("Why:"))

        // Count numbered rules
        for (i in 1..10) {
            assertTrue("Rule $i missing", prompt.contains("$i."))
        }
    }

    @Test
    fun `buildSystemPrompt has no unresolved placeholders`() {
        val profile = createTestProfile()
        val prompt = PromptBuilder.buildSystemPrompt(profile)

        assertFalse("Contains {profile.", prompt.contains("{profile."))
        assertFalse("Contains unresolved {", prompt.contains("{profile"))
    }

    @Test
    fun `buildSystemPrompt handles empty optional fields gracefully`() {
        val profile = createTestProfile().copy(
            herInterests = "",
            insideJokes = "",
            howMet = ""
        )
        val prompt = PromptBuilder.buildSystemPrompt(profile)

        assertTrue(prompt.contains("Unknown")) // herInterests fallback
        assertTrue(prompt.contains("None yet")) // insideJokes fallback
        assertTrue(prompt.contains("Not specified")) // howMet fallback
    }

    @Test
    fun `buildSystemPrompt handles empty sent log`() {
        val profile = createTestProfile().copy(messagesSentLog = "[]")
        val prompt = PromptBuilder.buildSystemPrompt(profile)

        assertTrue(prompt.contains("None yet"))
    }

    // ───────────────────────────────────────────────
    // updateProfileAfterSession tests
    // ───────────────────────────────────────────────

    @Test
    fun `updateProfileAfterSession decreases score for short messages`() {
        val profile = createTestProfile().copy(engagementScore = 5)
        val updated = PromptBuilder.updateProfileAfterSession(profile, "yeah")

        assertEquals(4, updated.engagementScore)
    }

    @Test
    fun `updateProfileAfterSession increases score for questions`() {
        val profile = createTestProfile().copy(engagementScore = 5)
        val updated = PromptBuilder.updateProfileAfterSession(
            profile, "What are you doing this weekend?"
        )

        assertEquals(7, updated.engagementScore) // +2 for question
    }

    @Test
    fun `updateProfileAfterSession clamps score to valid range`() {
        val profileLow = createTestProfile().copy(engagementScore = 1)
        val updatedLow = PromptBuilder.updateProfileAfterSession(profileLow, "ok")
        assertEquals(1, updatedLow.engagementScore) // Can't go below 1

        val profileHigh = createTestProfile().copy(engagementScore = 9)
        val updatedHigh = PromptBuilder.updateProfileAfterSession(
            profileHigh, "That sounds amazing, right?"
        )
        assertEquals(10, updatedHigh.engagementScore) // Capped at 10
    }

    @Test
    fun `updateProfileAfterSession updates timestamp`() {
        val oldTimestamp = System.currentTimeMillis() - 100000
        val profile = createTestProfile().copy(lastMessageTimestamp = oldTimestamp)
        val updated = PromptBuilder.updateProfileAfterSession(profile, "hello there")

        assertTrue(updated.lastMessageTimestamp > oldTimestamp)
    }

    // ───────────────────────────────────────────────
    // addToSentLog tests
    // ───────────────────────────────────────────────

    @Test
    fun `addToSentLog appends message to existing log`() {
        val log = """["first","second"]"""
        val updated = PromptBuilder.addToSentLog(log, "third")

        assertTrue(updated.contains("first"))
        assertTrue(updated.contains("second"))
        assertTrue(updated.contains("third"))
    }

    @Test
    fun `addToSentLog handles empty log`() {
        val updated = PromptBuilder.addToSentLog("[]", "hello")
        assertTrue(updated.contains("hello"))
    }

    @Test
    fun `addToSentLog handles malformed JSON`() {
        val updated = PromptBuilder.addToSentLog("not json", "hello")
        assertTrue(updated.contains("hello"))
    }
}
