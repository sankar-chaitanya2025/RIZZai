package com.rizzai.app

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

/**
 * Main activity — manages overlay permissions, starts the overlay service,
 * and handles broadcasts from OverlayService to show bottom sheets.
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "MainActivity"
    }

    // UI elements
    private lateinit var statusDot: View
    private lateinit var statusText: TextView
    private lateinit var btnGrantPermission: MaterialButton
    private lateinit var instructionsText: TextView
    private lateinit var permissionExplanation: TextView

    // MediaProjection permission launcher
    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            startOverlayService(result.resultCode, result.data!!)
        } else {
            Toast.makeText(this, "Screen capture permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    // Broadcast receiver for overlay service events
    private val serviceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "com.rizzai.app.SHOW_PROFILE_SHEET" -> {
                    ProfileBottomSheet.newInstance().show(supportFragmentManager, "profile")
                }
                "com.rizzai.app.SHOW_SUGGESTIONS" -> {
                    val count = intent.getIntExtra("suggestion_count", 0)
                    val suggestions = mutableListOf<FlowCoordinator.Suggestion>()
                    for (i in 0 until count) {
                        suggestions.add(FlowCoordinator.Suggestion(
                            type = intent.getStringExtra("type_$i") ?: "",
                            replyText = intent.getStringExtra("reply_$i") ?: "",
                            whyText = intent.getStringExtra("why_$i") ?: ""
                        ))
                    }
                    SuggestionsBottomSheet.newInstance(suggestions)
                        .show(supportFragmentManager, "suggestions")
                }
                "com.rizzai.app.SHOW_ERROR" -> {
                    val msg = intent.getStringExtra("error_message") ?: "Error"
                    SuggestionsBottomSheet.newInstanceError(msg)
                        .show(supportFragmentManager, "suggestions_error")
                }
                "com.rizzai.app.SHOW_MANUAL_PASTE" -> {
                    ManualPasteBottomSheet.newInstance()
                        .show(supportFragmentManager, "manual_paste")
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Bind views
        statusDot = findViewById(R.id.status_dot)
        statusText = findViewById(R.id.status_text)
        btnGrantPermission = findViewById(R.id.btn_grant_permission)
        instructionsText = findViewById(R.id.instructions_text)
        permissionExplanation = findViewById(R.id.permission_explanation)

        // Settings button
        findViewById<ImageView>(R.id.btn_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // Profiles button
        findViewById<ImageView>(R.id.btn_profiles).setOnClickListener {
            startActivity(Intent(this, ProfileManagerActivity::class.java))
        }

        // Grant permission button
        btnGrantPermission.setOnClickListener {
            requestOverlayPermission()
        }

        // Register broadcast receivers
        val filter = IntentFilter().apply {
            addAction("com.rizzai.app.SHOW_PROFILE_SHEET")
            addAction("com.rizzai.app.SHOW_SUGGESTIONS")
            addAction("com.rizzai.app.SHOW_ERROR")
            addAction("com.rizzai.app.SHOW_MANUAL_PASTE")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(serviceReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(serviceReceiver, filter)
        }
    }

    override fun onResume() {
        super.onResume()
        updateUI()
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(serviceReceiver)
        } catch (e: Exception) { /* already unregistered */ }
    }

    /**
     * Update UI based on current permission and service state.
     */
    private fun updateUI() {
        val hasOverlayPermission = Settings.canDrawOverlays(this)

        if (hasOverlayPermission) {
            // Permission granted
            statusDot.backgroundTintList = getColorStateList(R.color.green_active)
            statusText.text = getString(R.string.status_active)
            statusText.setTextColor(getColor(R.color.green_active))
            btnGrantPermission.visibility = View.GONE
            instructionsText.visibility = View.VISIBLE
            permissionExplanation.visibility = View.GONE

            // Request MediaProjection permission and start service
            requestMediaProjectionPermission()
        } else {
            // Permission not granted
            statusDot.backgroundTintList = getColorStateList(R.color.red_error)
            statusText.text = getString(R.string.status_permission_required)
            statusText.setTextColor(getColor(R.color.red_error))
            btnGrantPermission.visibility = View.VISIBLE
            instructionsText.visibility = View.GONE
            permissionExplanation.visibility = View.VISIBLE
        }
    }

    /**
     * Open system settings for overlay permission.
     */
    private fun requestOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    /**
     * Request MediaProjection (screen capture) permission.
     */
    private fun requestMediaProjectionPermission() {
        val projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    /**
     * Start the overlay foreground service with MediaProjection data.
     */
    private fun startOverlayService(resultCode: Int, data: Intent) {
        val serviceIntent = Intent(this, OverlayService::class.java).apply {
            putExtra(OverlayService.EXTRA_RESULT_CODE, resultCode)
            putExtra(OverlayService.EXTRA_DATA, data)
        }
        startForegroundService(serviceIntent)
    }
}
