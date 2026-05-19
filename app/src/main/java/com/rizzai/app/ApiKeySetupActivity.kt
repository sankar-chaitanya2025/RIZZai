package com.rizzai.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText

/**
 * Standalone API key setup screen.
 * Can be launched from settings or when API key is missing.
 */
class ApiKeySetupActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.fragment_onboarding_apikey)

        val input = findViewById<TextInputEditText>(R.id.input_api_key)
        val grokClient = GrokApiClient(this)

        // Pre-fill if key exists
        val existingKey = grokClient.getApiKey()
        if (existingKey != null) {
            input.setText(existingKey)
        }

        findViewById<android.widget.TextView>(R.id.api_key_link).setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.x.ai")))
        }

        findViewById<MaterialButton>(R.id.btn_start_rizzai).text = "Save API Key"
        findViewById<MaterialButton>(R.id.btn_start_rizzai).setOnClickListener {
            val apiKey = input.text?.toString()?.trim() ?: ""
            if (apiKey.isEmpty()) {
                Toast.makeText(this, "Please enter an API key", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            grokClient.saveApiKey(apiKey)
            Toast.makeText(this, "API key saved!", Toast.LENGTH_SHORT).show()
            finish()
        }

        // Hide skip button in standalone mode
        findViewById<android.widget.TextView>(R.id.btn_skip_api).setOnClickListener { finish() }
    }
}
