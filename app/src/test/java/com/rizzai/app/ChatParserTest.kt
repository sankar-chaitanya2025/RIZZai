package com.rizzai.app

import android.graphics.Rect
import com.google.mlkit.vision.text.Text
import org.junit.Assert.*
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/**
 * Unit tests for ChatParser covering all specified scenarios.
 */
class ChatParserTest {

    private val screenWidth = 1080 // Typical Android screen width

    /**
     * Helper to create a mock Text.TextBlock with specified position and text.
     */
    private fun mockTextBlock(text: String, centerX: Int, top: Int): Text.TextBlock {
        val block = mock(Text.TextBlock::class.java)
        val rect = Rect(centerX - 100, top, centerX + 100, top + 50)
        `when`(block.text).thenReturn(text)
        `when`(block.boundingBox).thenReturn(rect)
        return block
    }

    /**
     * Helper to create a mock VisionText with given blocks.
     */
    private fun mockVisionText(blocks: List<Text.TextBlock>): Text {
        val visionText = mock(Text::class.java)
        `when`(visionText.textBlocks).thenReturn(blocks)
        return visionText
    }

    // ───────────────────────────────────────────────
    // Test 1: Normal Instagram conversation
    // ───────────────────────────────────────────────

    @Test
    fun `parse normal conversation with alternating left-right messages`() {
        val blocks = listOf(
            mockTextBlock("Hey how are you?", 200, 100),     // her (left)
            mockTextBlock("I'm good! You?", 900, 200),       // me (right)
            mockTextBlock("Doing great thanks", 200, 300),   // her (left)
            mockTextBlock("Want to grab coffee?", 900, 400), // me (right)
            mockTextBlock("Sure! When are you free?", 200, 500), // her
            mockTextBlock("How about Saturday?", 900, 600),  // me (right)
        )

        val visionText = mockVisionText(blocks)
        val result = ChatParser.parse(visionText, screenWidth)

        assertEquals(6, result.size)
        assertEquals("her", result[0].sender)
        assertEquals("me", result[1].sender)
        assertEquals("her", result[2].sender)
        assertEquals("me", result[3].sender)
        assertEquals("her", result[4].sender)
        assertEquals("me", result[5].sender)
    }

    // ───────────────────────────────────────────────
    // Test 2: UI chrome filtering
    // ───────────────────────────────────────────────

    @Test
    fun `parse filters out UI chrome elements`() {
        val blocks = listOf(
            mockTextBlock("Hey what's up?", 200, 100),   // her
            mockTextBlock("Send", 540, 200),              // UI chrome (center)
            mockTextBlock("Active now", 540, 50),         // UI chrome
            mockTextBlock("Not much, you?", 900, 300),    // me
            mockTextBlock("2:34 PM", 540, 350),           // timestamp
        )

        val visionText = mockVisionText(blocks)
        val result = ChatParser.parse(visionText, screenWidth)

        assertEquals(2, result.size)
        assertEquals("Hey what's up?", result[0].text)
        assertEquals("Not much, you?", result[1].text)
    }

    // ───────────────────────────────────────────────
    // Test 3: Short text filtering
    // ───────────────────────────────────────────────

    @Test
    fun `parse filters out text under 4 characters`() {
        val blocks = listOf(
            mockTextBlock("Hello there!", 200, 100),  // her - kept
            mockTextBlock("Hi", 900, 200),            // me - filtered (< 4 chars)
            mockTextBlock("Yes", 200, 300),           // her - filtered (< 4 chars)
            mockTextBlock("Sounds great!", 900, 400), // me - kept
            mockTextBlock("Ok", 200, 500),            // her - filtered
        )

        val visionText = mockVisionText(blocks)
        val result = ChatParser.parse(visionText, screenWidth)

        assertEquals(2, result.size)
        assertEquals("Hello there!", result[0].text)
        assertEquals("Sounds great!", result[1].text)
    }

    // ───────────────────────────────────────────────
    // Test 4: Single side only (no reply yet)
    // ───────────────────────────────────────────────

    @Test
    fun `parse all messages from one side assigns correct sender`() {
        val blocks = listOf(
            mockTextBlock("Hey are you there?", 200, 100),
            mockTextBlock("I saw your story", 200, 200),
            mockTextBlock("That place looks amazing", 200, 300),
        )

        val visionText = mockVisionText(blocks)
        val result = ChatParser.parse(visionText, screenWidth)

        assertEquals(3, result.size)
        assertTrue(result.all { it.sender == "her" })
    }

    // ───────────────────────────────────────────────
    // Test 5: Empty VisionText
    // ───────────────────────────────────────────────

    @Test
    fun `parse empty VisionText returns empty list without crash`() {
        val visionText = mockVisionText(emptyList())
        val result = ChatParser.parse(visionText, screenWidth)

        assertTrue(result.isEmpty())
    }

    // ───────────────────────────────────────────────
    // Test 6: Mixed language text
    // ───────────────────────────────────────────────

    @Test
    fun `parse includes multi-language text with correct sender`() {
        val blocks = listOf(
            mockTextBlock("कैसे हो तुम?", 200, 100),           // Hindi - her
            mockTextBlock("I'm doing well!", 900, 200),         // English - me
            mockTextBlock("बहुत अच्छा! Let's meet", 200, 300), // Mixed - her
            mockTextBlock("Sure, where?", 900, 400),            // English - me
        )

        val visionText = mockVisionText(blocks)
        val result = ChatParser.parse(visionText, screenWidth)

        assertEquals(4, result.size)
        assertEquals("her", result[0].sender)
        assertEquals("me", result[1].sender)
        assertEquals("her", result[2].sender)
        assertEquals("me", result[3].sender)
    }

    // ───────────────────────────────────────────────
    // Test: formatForPrompt
    // ───────────────────────────────────────────────

    @Test
    fun `formatForPrompt produces correct output`() {
        val messages = listOf(
            ChatMessage("her", "Hey!", 100),
            ChatMessage("me", "What's up?", 200),
            ChatMessage("her", "Not much, you?", 300),
        )

        val result = ChatParser.formatForPrompt(messages)

        assertEquals("Her: Hey!\nMe: What's up?\nHer: Not much, you?", result)
    }

    // ───────────────────────────────────────────────
    // Test: Chronological ordering
    // ───────────────────────────────────────────────

    @Test
    fun `parse sorts messages by vertical position`() {
        // Blocks intentionally out of order
        val blocks = listOf(
            mockTextBlock("Third message", 200, 300),
            mockTextBlock("First message", 200, 100),
            mockTextBlock("Second message", 900, 200),
        )

        val visionText = mockVisionText(blocks)
        val result = ChatParser.parse(visionText, screenWidth)

        assertEquals("First message", result[0].text)
        assertEquals("Second message", result[1].text)
        assertEquals("Third message", result[2].text)
    }
}
