package com.rizzai.app

import android.content.Context
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson
import com.google.gson.JsonParser
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Client for the Grok API (xAI).
 * Handles API key management via EncryptedSharedPreferences and
 * makes async HTTP requests to get reply suggestions.
 */
class GrokApiClient(private val context: Context) {

    companion object {
        private const val TAG = "GrokApiClient"
        private const val BASE_URL = "https://api.x.ai/v1/chat/completions"
        private const val MODEL = "grok-3-mini"
        private const val MODEL_FAST = "grok-3-mini"
        private const val MODEL_FULL = "grok-3"
        private const val MAX_TOKENS = 400  // Increased from 350 for richer replies
        private const val ENCRYPTED_PREFS_FILE = "rizzai_secure_prefs"
        private const val KEY_API_KEY = "grok_api_key"
        private const val KEY_USE_FULL_MODEL = "use_full_model"
    }

    private val gson = Gson()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Get suggestions from Grok API with one automatic retry on network failure.
     *
     * @param systemPrompt The system prompt with profile context
     * @param chatText The formatted chat conversation
     * @param callback Result callback — success returns the raw response text
     */
    fun getSuggestions(
        systemPrompt: String,
        chatText: String,
        callback: (Result<String>) -> Unit
    ) {
        getSuggestionsInternal(systemPrompt, chatText, retryCount = 0, callback)
    }

    private fun getSuggestionsInternal(
        systemPrompt: String,
        chatText: String,
        retryCount: Int,
        callback: (Result<String>) -> Unit
    ) {
        val apiKey = getApiKey()
        if (apiKey == null) {
            callback(Result.failure(IllegalStateException(
                "API key not configured. Add it in RizzAI settings."
            )))
            return
        }

        val requestBody = buildRequestBody(systemPrompt, chatText)
        val requestJson = gson.toJson(requestBody)

        val request = Request.Builder()
            .url(BASE_URL)
            .addHeader("Content-Type", "application/json")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(requestJson.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e(TAG, "API call failed (attempt ${retryCount + 1})", e)
                if (retryCount < 1) {
                    Log.d(TAG, "Retrying after network failure...")
                    getSuggestionsInternal(systemPrompt, chatText, retryCount + 1, callback)
                } else {
                    callback(Result.failure(
                        IOException("Network error. Check your connection and try again.")
                    ))
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    val body = resp.body?.string()

                    if (!resp.isSuccessful) {
                        val errorMsg = when (resp.code) {
                            401 -> "Invalid API key. Check your key in Settings."
                            429 -> "Rate limited. Wait a moment and try again."
                            500, 502, 503 -> "Grok servers are busy. Try again shortly."
                            else -> "API error (${resp.code}). Try again."
                        }
                        Log.e(TAG, "API error ${resp.code}: $body")
                        callback(Result.failure(IOException(errorMsg)))
                        return
                    }

                    if (body == null) {
                        callback(Result.failure(IOException("Empty response from server.")))
                        return
                    }

                    try {
                        val content = parseResponseContent(body)
                        if (content != null) {
                            callback(Result.success(content))
                        } else {
                            callback(Result.failure(IOException("Couldn't parse API response.")))
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Parse error", e)
                        callback(Result.failure(IOException("Couldn't parse API response.")))
                    }
                }
            }
        })
    }

    /**
     * Build the JSON request body for the Grok API.
     */
    private fun buildRequestBody(systemPrompt: String, chatText: String): Map<String, Any> {
        return mapOf(
            "model" to MODEL,
            "max_tokens" to MAX_TOKENS,
            "messages" to listOf(
                mapOf("role" to "system", "content" to systemPrompt),
                mapOf("role" to "user", "content" to chatText)
            )
        )
    }

    /**
     * Parse the API response JSON to extract the assistant's message content.
     */
    private fun parseResponseContent(responseBody: String): String? {
        return try {
            val json = JsonParser.parseString(responseBody).asJsonObject
            val choices = json.getAsJsonArray("choices")
            if (choices != null && choices.size() > 0) {
                val message = choices[0].asJsonObject.getAsJsonObject("message")
                message?.get("content")?.asString
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "JSON parse error", e)
            null
        }
    }

    // ──────────────────────────────────────────────
    // API Key Management (EncryptedSharedPreferences)
    // ──────────────────────────────────────────────

    /**
     * Get the stored API key, or null if not configured.
     */
    fun getApiKey(): String? {
        return try {
            val prefs = getEncryptedPrefs()
            val key = prefs.getString(KEY_API_KEY, null)
            if (key.isNullOrBlank()) null else key
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read API key", e)
            null
        }
    }

    /**
     * Save API key to encrypted storage.
     */
    fun saveApiKey(apiKey: String) {
        try {
            val prefs = getEncryptedPrefs()
            prefs.edit().putString(KEY_API_KEY, apiKey).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save API key", e)
        }
    }

    /**
     * Check if an API key is configured.
     */
    fun hasApiKey(): Boolean = getApiKey() != null

    /**
     * Get the masked version of the API key for display.
     */
    fun getMaskedApiKey(): String {
        val key = getApiKey() ?: return "Not configured"
        if (key.length < 8) return "sk-••••••••"
        return "${key.take(3)}••••••••••••••••${key.takeLast(4)}"
    }

    private fun getEncryptedPrefs() = EncryptedSharedPreferences.create(
        context,
        ENCRYPTED_PREFS_FILE,
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    /**
     * Increment the monthly suggestion counter.
     */
    fun incrementSuggestionCount() {
        val prefs = context.getSharedPreferences("rizzai_stats", Context.MODE_PRIVATE)
        val currentMonth = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US)
            .format(java.util.Date())
        val storedMonth = prefs.getString("stats_month", "")
        val count = if (storedMonth == currentMonth) {
            prefs.getInt("suggestion_count", 0)
        } else {
            0 // Reset for new month
        }
        prefs.edit()
            .putString("stats_month", currentMonth)
            .putInt("suggestion_count", count + 1)
            .apply()
    }

    /**
     * Get the current month's suggestion count.
     */
    fun getSuggestionCount(): Int {
        val prefs = context.getSharedPreferences("rizzai_stats", Context.MODE_PRIVATE)
        val currentMonth = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US)
            .format(java.util.Date())
        val storedMonth = prefs.getString("stats_month", "")
        return if (storedMonth == currentMonth) {
            prefs.getInt("suggestion_count", 0)
        } else {
            0
        }
    }
}
