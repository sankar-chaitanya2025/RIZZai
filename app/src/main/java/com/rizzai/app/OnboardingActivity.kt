package com.rizzai.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText

/**
 * 4-screen onboarding flow shown on first app launch.
 * Handles style selection, permission granting, and API key setup.
 */
class OnboardingActivity : AppCompatActivity() {

    companion object {
        private const val PREFS_NAME = "rizzai_prefs"
        private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Skip if onboarding already completed
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false)) {
            navigateToMain()
            return
        }

        setContentView(R.layout.activity_onboarding)

        if (savedInstanceState == null) {
            showFragment(WelcomeFragment())
        }
    }

    fun showFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in, android.R.anim.fade_out,
                android.R.anim.fade_in, android.R.anim.fade_out
            )
            .replace(R.id.onboarding_container, fragment)
            .commit()
    }

    fun navigateToMain() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETE, true).apply()
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    // ─────────────── Screen 1: Welcome ───────────────

    class WelcomeFragment : Fragment() {
        override fun onCreateView(
            inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
        ): View = inflater.inflate(R.layout.fragment_onboarding_welcome, container, false)

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            view.findViewById<MaterialButton>(R.id.btn_get_started).setOnClickListener {
                (activity as? OnboardingActivity)?.showFragment(StyleFragment())
            }
        }
    }

    // ─────────────── Screen 2: Style Picker ───────────────

    class StyleFragment : Fragment() {
        private var selectedStyle = "casual"

        override fun onCreateView(
            inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
        ): View = inflater.inflate(R.layout.fragment_onboarding_style, container, false)

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            val cards = mapOf(
                R.id.card_casual to "casual",
                R.id.card_witty to "witty",
                R.id.card_direct to "direct",
                R.id.card_deep to "deep"
            )

            // Set initial selection
            updateCardSelection(view, R.id.card_casual)

            cards.forEach { (id, style) ->
                view.findViewById<LinearLayout>(id).setOnClickListener {
                    selectedStyle = style
                    updateCardSelection(view, id)
                }
            }

            view.findViewById<MaterialButton>(R.id.btn_continue_style).setOnClickListener {
                saveStyle()
                (activity as? OnboardingActivity)?.showFragment(PermissionFragment())
            }

            view.findViewById<TextView>(R.id.btn_skip_style).setOnClickListener {
                (activity as? OnboardingActivity)?.showFragment(PermissionFragment())
            }
        }

        private fun updateCardSelection(view: View, selectedId: Int) {
            val allCardIds = listOf(R.id.card_casual, R.id.card_witty, R.id.card_direct, R.id.card_deep)
            allCardIds.forEach { id ->
                val card = view.findViewById<LinearLayout>(id)
                card.setBackgroundResource(
                    if (id == selectedId) R.drawable.style_card_selected
                    else R.drawable.style_card_border
                )
            }
        }

        private fun saveStyle() {
            requireContext().getSharedPreferences("rizzai_prefs", MODE_PRIVATE)
                .edit()
                .putString("user_style_baseline", selectedStyle)
                .apply()
        }
    }

    // ─────────────── Screen 3: Permission ───────────────

    class PermissionFragment : Fragment() {
        override fun onCreateView(
            inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
        ): View = inflater.inflate(R.layout.fragment_onboarding_permission, container, false)

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            view.findViewById<MaterialButton>(R.id.btn_grant_permission).setOnClickListener {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${requireContext().packageName}")
                )
                startActivity(intent)
            }
        }

        override fun onResume() {
            super.onResume()
            // Auto-advance if permission was granted
            if (Settings.canDrawOverlays(requireContext())) {
                (activity as? OnboardingActivity)?.showFragment(ApiKeyFragment())
            }
        }
    }

    // ─────────────── Screen 4: API Key ───────────────

    class ApiKeyFragment : Fragment() {
        override fun onCreateView(
            inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
        ): View = inflater.inflate(R.layout.fragment_onboarding_apikey, container, false)

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            val input = view.findViewById<TextInputEditText>(R.id.input_api_key)

            // Make subtitle link tappable
            view.findViewById<TextView>(R.id.api_key_link).setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.x.ai")))
            }

            view.findViewById<MaterialButton>(R.id.btn_start_rizzai).setOnClickListener {
                val apiKey = input.text?.toString()?.trim() ?: ""
                if (apiKey.isNotEmpty()) {
                    val client = GrokApiClient(requireContext())
                    client.saveApiKey(apiKey)
                }
                (activity as? OnboardingActivity)?.navigateToMain()
            }

            view.findViewById<TextView>(R.id.btn_skip_api).setOnClickListener {
                (activity as? OnboardingActivity)?.navigateToMain()
            }
        }
    }
}
