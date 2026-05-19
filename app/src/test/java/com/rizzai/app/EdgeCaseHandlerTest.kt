package com.rizzai.app

import com.rizzai.app.db.Profile
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for EdgeCaseHandler.
 */
class EdgeCaseHandlerTest {

    private fun createProfile(
        engagementScore: Int = 5,
        stage: String = "building",
        lastTimestamp: Long = System.currentTimeMillis()
    ) = Profile(
        id = "test_user",
        name = "TestUser",
        platform = "instagram",
        conversationStage = stage,
        engagementScore = engagementScore,
        lastMessageTimestamp = lastTimestamp
    )

    @Test
    fun `empty messages returns should not proceed with OCR failed`() {
        val result = EdgeCaseHandler.analyze(emptyList(), createProfile())
        assertFalse(result.shouldProceed)
        assertNotNull(result.warningMessage)
        assertTrue(result.warningMessage!!.contains("read"))
    }

    @Test
    fun `no her messages returns should not proceed`() {
        val messages = listOf(
            ChatMessage("me", "Hello there!", 100),
            ChatMessage("me", "Are you there?", 200),
        )
        val result = EdgeCaseHandler.analyze(messages, createProfile())
        assertFalse(result.shouldProceed)
        assertTrue(result.warningMessage!!.contains("Only your messages"))
    }

    @Test
    fun `emotional keywords trigger supportive mode`() {
        val messages = listOf(
            ChatMessage("her", "I'm so stressed about everything", 100),
            ChatMessage("me", "What happened?", 200),
        )
        val result = EdgeCaseHandler.analyze(messages, createProfile())
        assertTrue(result.shouldProceed)
        assertEquals("emotional", result.overrideStage)
    }

    @Test
    fun `cold conversation over 48 hours triggers revival`() {
        val oldTimestamp = System.currentTimeMillis() - 200_000_000L // > 48 hours
        val messages = listOf(
            ChatMessage("her", "Hey what's up", 100),
            ChatMessage("me", "Not much!", 200),
        )
        val result = EdgeCaseHandler.analyze(messages, createProfile(lastTimestamp = oldTimestamp))
        assertTrue(result.shouldProceed)
        assertEquals("revival", result.overrideStage)
    }

    @Test
    fun `low engagement score triggers revival`() {
        val messages = listOf(
            ChatMessage("her", "Hey what's up", 100),
            ChatMessage("me", "Not much!", 200),
        )
        val result = EdgeCaseHandler.analyze(messages, createProfile(engagementScore = 2))
        assertTrue(result.shouldProceed)
        assertEquals("revival", result.overrideStage)
    }

    @Test
    fun `short her reply adds context note`() {
        val messages = listOf(
            ChatMessage("her", "Yeah sure", 100),
            ChatMessage("me", "Want to go for coffee this weekend?", 200),
        )
        // Need high engagement and recent timestamp to avoid earlier checks
        val result = EdgeCaseHandler.analyze(messages, createProfile(engagementScore = 5))
        assertTrue(result.shouldProceed)
        assertNotNull(result.contextNote)
        assertTrue(result.contextNote!!.contains("short"))
    }

    @Test
    fun `ready to close adds meeting suggestion context`() {
        val messages = listOf(
            ChatMessage("her", "That sounds really fun! I'd love to hear more", 100),
            ChatMessage("me", "Definitely! We should plan something", 200),
        )
        val result = EdgeCaseHandler.analyze(
            messages,
            createProfile(engagementScore = 9, stage = "escalating")
        )
        assertTrue(result.shouldProceed)
        assertNotNull(result.contextNote)
        assertTrue(result.contextNote!!.contains("meeting up"))
    }

    @Test
    fun `normal conversation proceeds without overrides`() {
        val messages = listOf(
            ChatMessage("her", "Hey how are you doing today?", 100),
            ChatMessage("me", "Pretty good, just got back from the gym", 200),
            ChatMessage("her", "Nice! I've been meaning to start going again", 300),
        )
        val result = EdgeCaseHandler.analyze(messages, createProfile(engagementScore = 6))
        assertTrue(result.shouldProceed)
        assertNull(result.warningMessage)
        assertNull(result.overrideStage)
    }
}
