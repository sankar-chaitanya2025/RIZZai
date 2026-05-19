package com.rizzai.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.rizzai.app.db.Profile
import com.rizzai.app.db.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Orchestrates the complete suggestion flow from screenshot to displayed results.
 * Keeps OverlayService clean by handling the multi-step pipeline:
 * capture → OCR → parse → edge case check → prompt build → API call → display
 */
class FlowCoordinator(
    private val context: Context,
    private val scope: CoroutineScope
) {

    companion object {
        private const val TAG = "FlowCoordinator"
    }

    private val profileRepository = ProfileRepository(context)
    private val grokClient = GrokApiClient(context)
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Callback interface for flow events.
     */
    interface FlowCallback {
        fun onShowLoading()
        fun onShowProfileCreation()
        fun onShowSuggestions(suggestions: List<Suggestion>)
        fun onShowError(message: String)
        fun onShowWarning(message: String)
        fun onShowManualPaste()
        fun onResetButton()
    }

    /**
     * Represents a parsed suggestion from the API response.
     */
    data class Suggestion(
        val type: String,       // "Playful", "Direct", or "Chill"
        val replyText: String,
        val whyText: String
    )

    /**
     * Execute the complete suggestion flow.
     *
     * @param bitmap The captured screenshot
     * @param screenWidth Device screen width for chat parsing
     * @param callback UI callbacks for different flow states
     */
    fun executeSuggestionFlow(
        bitmap: Bitmap,
        screenWidth: Int,
        callback: FlowCallback
    ) {
        mainHandler.post { callback.onShowLoading() }

        // Step 1: OCR
        OcrProcessor.processImage(
            bitmap = bitmap,
            onSuccess = { visionText ->
                scope.launch {
                    try {
                        // Step 2: Parse chat
                        val messages = ChatParser.parse(visionText, screenWidth)

                        // Step 3: Get profile
                        val profileId = getCurrentProfileId()
                        val profile = if (profileId != null) {
                            profileRepository.getById(profileId)
                        } else {
                            null
                        }

                        if (profile == null) {
                            withContext(Dispatchers.Main) {
                                callback.onShowProfileCreation()
                            }
                            return@launch
                        }

                        // Step 4: Edge case analysis
                        val edgeCaseResult = EdgeCaseHandler.analyze(messages, profile)

                        if (!edgeCaseResult.shouldProceed) {
                            withContext(Dispatchers.Main) {
                                if (messages.isEmpty()) {
                                    callback.onShowManualPaste()
                                } else {
                                    callback.onShowError(
                                        edgeCaseResult.warningMessage ?: "Something went wrong."
                                    )
                                }
                            }
                            return@launch
                        }

                        // Show warning if present but still proceeding
                        edgeCaseResult.warningMessage?.let { warning ->
                            withContext(Dispatchers.Main) {
                                callback.onShowWarning(warning)
                            }
                        }

                        // Step 5: Apply overrides
                        val effectiveProfile = if (edgeCaseResult.overrideStage != null) {
                            profile.copy(conversationStage = edgeCaseResult.overrideStage)
                        } else {
                            profile
                        }

                        // Step 6: Build prompt
                        var systemPrompt = PromptBuilder.buildSystemPrompt(effectiveProfile)
                        edgeCaseResult.contextNote?.let { note ->
                            systemPrompt += "\n\nADDITIONAL CONTEXT: $note"
                        }

                        // Step 7: Format chat for API
                        val chatText = ChatParser.formatForPrompt(messages)

                        // Step 8: Call Grok API
                        grokClient.getSuggestions(systemPrompt, chatText) { result ->
                            result.onSuccess { responseText ->
                                val suggestions = parseSuggestions(responseText)
                                grokClient.incrementSuggestionCount()

                                // Update profile with her last message
                                val herLastMessage = messages
                                    .lastOrNull { it.sender == "her" }?.text ?: ""
                                scope.launch {
                                    val updatedProfile = PromptBuilder
                                        .updateProfileAfterSession(profile, herLastMessage)
                                    profileRepository.update(updatedProfile)
                                }

                                mainHandler.post { callback.onShowSuggestions(suggestions) }
                            }

                            result.onFailure { error ->
                                Log.e(TAG, "API call failed", error)
                                mainHandler.post {
                                    callback.onShowError(
                                        error.message ?: "Couldn't get suggestions."
                                    )
                                }
                            }
                        }

                    } catch (e: Exception) {
                        Log.e(TAG, "Flow error", e)
                        withContext(Dispatchers.Main) {
                            callback.onShowError("Something went wrong. Try again.")
                            callback.onResetButton()
                        }
                    }
                }
            },
            onFailure = { error ->
                Log.e(TAG, "OCR failed", error)
                mainHandler.post {
                    callback.onShowManualPaste()
                }
            }
        )
    }

    /**
     * Execute flow with manually pasted text (bypasses OCR).
     */
    fun executeManualFlow(
        pastedText: String,
        callback: FlowCallback
    ) {
        mainHandler.post { callback.onShowLoading() }

        scope.launch {
            try {
                val profileId = getCurrentProfileId()
                val profile = if (profileId != null) {
                    profileRepository.getById(profileId)
                } else {
                    null
                }

                if (profile == null) {
                    withContext(Dispatchers.Main) { callback.onShowProfileCreation() }
                    return@launch
                }

                val systemPrompt = PromptBuilder.buildSystemPrompt(profile)
                val chatText = "Her: $pastedText"

                grokClient.getSuggestions(systemPrompt, chatText) { result ->
                    result.onSuccess { responseText ->
                        val suggestions = parseSuggestions(responseText)
                        grokClient.incrementSuggestionCount()
                        mainHandler.post { callback.onShowSuggestions(suggestions) }
                    }
                    result.onFailure { error ->
                        mainHandler.post {
                            callback.onShowError(
                                error.message ?: "Couldn't get suggestions."
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Manual flow error", e)
                withContext(Dispatchers.Main) {
                    callback.onShowError("Something went wrong. Try again.")
                }
            }
        }
    }

    /**
     * Auto-promote conversation stage based on engagement score.
     * Stages: opener -> building -> escalating -> close
     * Called after each successful suggestion generation to keep AI context fresh.
     */
    fun maybePromoteStage(profile: com.rizzai.app.db.Profile): com.rizzai.app.db.Profile {
        val currentStage = profile.conversationStage
        val score = profile.engagementScore
        val newStage = when (currentStage) {
            "opener"     -> if (score >= 6) "building" else currentStage
            "building"   -> if (score >= 7) "escalating" else currentStage
            "escalating" -> if (score >= 9) "close" else currentStage
            else         -> currentStage
        }
        return if (newStage != currentStage) {
            Log.d(TAG, "Stage promoted: $currentStage -> $newStage (score=$score)")
            profile.copy(conversationStage = newStage)
        } else profile
    }

    /**
     * Copy a suggestion to clipboard and update profile sent log.
     */
    fun copySuggestion(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("RizzAI Reply", text))

        scope.launch {
            val profileId = getCurrentProfileId() ?: return@launch
            val profile = profileRepository.getById(profileId) ?: return@launch
            val updatedLog = PromptBuilder.addToSentLog(profile.messagesSentLog, text)
            profileRepository.update(profile.copy(messagesSentLog = updatedLog))
        }

        mainHandler.post {
            Toast.makeText(context, "Copied — now go get her.", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Parse the API response into 3 suggestion objects.
     */
    private fun parseSuggestions(responseText: String): List<Suggestion> {
        val suggestions = mutableListOf<Suggestion>()
        val types = listOf("Playful", "Direct", "Chill")

        for (i in types.indices) {
            val type = types[i]
            val tag = "[${type}]"
            val nextTag = if (i < types.lastIndex) "[${types[i + 1]}]" else null

            val startIdx = responseText.indexOf(tag)
            if (startIdx == -1) continue

            val contentStart = startIdx + tag.length
            val contentEnd = if (nextTag != null) {
                val idx = responseText.indexOf(nextTag, contentStart)
                if (idx != -1) idx else responseText.length
            } else {
                responseText.length
            }

            val content = responseText.substring(contentStart, contentEnd).trim()

            // Split into reply text and "Why:" explanation
            val whyIndex = content.indexOf("Why:", ignoreCase = true)
            val replyText: String
            val whyText: String

            if (whyIndex != -1) {
                replyText = content.substring(0, whyIndex).trim()
                whyText = content.substring(whyIndex + 4).trim()
            } else {
                replyText = content.trim()
                whyText = ""
            }

            suggestions.add(Suggestion(type = type, replyText = replyText, whyText = whyText))
        }

        // Ensure we always return 3 suggestions, even if parsing was partial
        while (suggestions.size < 3) {
            val fallbackType = types.getOrElse(suggestions.size) { "Chill" }
            suggestions.add(
                Suggestion(
                    type = fallbackType,
                    replyText = "Hmm, I couldn't generate this one. Try again?",
                    whyText = "Parsing issue with the response."
                )
            )
        }

        return suggestions.take(3)
    }

    /**
     * Get current profile ID from SharedPreferences.
     */
    private fun getCurrentProfileId(): String? {
        val prefs = context.getSharedPreferences("rizzai_session", Context.MODE_PRIVATE)
        return prefs.getString("current_profile_id", null)
    }

    /**
     * Set current profile ID in SharedPreferences.
     */
    fun setCurrentProfileId(id: String) {
        val prefs = context.getSharedPreferences("rizzai_session", Context.MODE_PRIVATE)
        prefs.edit().putString("current_profile_id", id).apply()
    }
}
