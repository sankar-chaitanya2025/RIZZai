package com.rizzai.app

import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.rizzai.app.db.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Settings screen with API key management, style selection,
 * usage stats, and privacy controls.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var grokClient: GrokApiClient
    private lateinit var profileRepository: ProfileRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        grokClient = GrokApiClient(this)
        profileRepository = ProfileRepository(this)

        setupTopBar()
        setupApiKeySection()
        setupStyleSection()
        setupUsageStats()
        setupPrivacySection()
        setupAboutSection()
    }

    private fun setupTopBar() {
        findViewById<ImageView>(R.id.btn_back).setOnClickListener { finish() }
    }

    private fun setupApiKeySection() {
        val maskedText = findViewById<TextView>(R.id.api_key_masked)
        maskedText.text = grokClient.getMaskedApiKey()

        findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_change_api_key)
            .setOnClickListener {
                showApiKeyDialog()
            }
    }

    private fun showApiKeyDialog() {
        val input = EditText(this).apply {
            hint = "Paste your new API key"
            setPadding(48, 32, 48, 32)
            inputType = android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }

        AlertDialog.Builder(this)
            .setTitle("Change API Key")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val key = input.text.toString().trim()
                if (key.isNotEmpty()) {
                    grokClient.saveApiKey(key)
                    findViewById<TextView>(R.id.api_key_masked).text =
                        grokClient.getMaskedApiKey()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun setupStyleSection() {
        val prefs = getSharedPreferences("rizzai_prefs", MODE_PRIVATE)
        val currentStyle = prefs.getString("user_style_baseline", "casual") ?: "casual"

        val radioGroup = findViewById<RadioGroup>(R.id.style_radio_group)

        val radioId = when (currentStyle) {
            "casual" -> R.id.radio_casual
            "witty" -> R.id.radio_witty
            "direct" -> R.id.radio_direct
            "deep" -> R.id.radio_deep
            else -> R.id.radio_casual
        }
        radioGroup.check(radioId)

        radioGroup.setOnCheckedChangeListener { _, checkedId ->
            val style = when (checkedId) {
                R.id.radio_casual -> "casual"
                R.id.radio_witty -> "witty"
                R.id.radio_direct -> "direct"
                R.id.radio_deep -> "deep"
                else -> "casual"
            }
            prefs.edit().putString("user_style_baseline", style).apply()
        }
    }

    private fun setupUsageStats() {
        val count = grokClient.getSuggestionCount()
        findViewById<TextView>(R.id.usage_count_text).text =
            getString(R.string.suggestions_this_month, count)
    }

    private fun setupPrivacySection() {
        findViewById<TextView>(R.id.btn_delete_all).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.delete_confirm_title))
                .setMessage(getString(R.string.delete_all_confirm))
                .setPositiveButton("Delete All") { _, _ ->
                    CoroutineScope(Dispatchers.Main).launch {
                        profileRepository.deleteAll()
                        android.widget.Toast.makeText(
                            this@SettingsActivity,
                            "All profiles deleted",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        findViewById<TextView>(R.id.btn_how_data_used).setOnClickListener {
            startActivity(Intent(this, PrivacyPolicyActivity::class.java))
        }
    }

    private fun setupAboutSection() {
        try {
            val version = packageManager.getPackageInfo(packageName, 0).versionName
            findViewById<TextView>(R.id.version_text).text =
                getString(R.string.version_label, version)
        } catch (e: Exception) {
            findViewById<TextView>(R.id.version_text).text = "Version 1.0.0"
        }

        findViewById<TextView>(R.id.btn_privacy_policy).setOnClickListener {
            startActivity(Intent(this, PrivacyPolicyActivity::class.java))
        }
    }
}
