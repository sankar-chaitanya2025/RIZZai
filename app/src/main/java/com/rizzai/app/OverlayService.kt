package com.rizzai.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Foreground service that displays a floating overlay button over all apps.
 * Handles screenshot capture via MediaProjection and delegates to FlowCoordinator.
 */
class OverlayService : Service() {

    companion object {
        private const val TAG = "OverlayService"
        private const val CHANNEL_ID = "rizzai_overlay"
        private const val NOTIFICATION_ID = 1001
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"
    }

    // Service scope for coroutines — cancelled in onDestroy
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: View
    private lateinit var flowCoordinator: FlowCoordinator
    private lateinit var params: WindowManager.LayoutParams

    // UI references
    private lateinit var overlayButton: FrameLayout
    private lateinit var overlayIcon: ImageView
    private lateinit var overlayLoading: ProgressBar

    // MediaProjection
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var resultCode: Int = 0
    private var resultData: Intent? = null

    // Screen metrics
    private var screenWidth: Int = 0
    private var screenHeight: Int = 0
    private var screenDensity: Int = 0

    // State
    private var isCapturing = false
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        flowCoordinator = FlowCoordinator(this, serviceScope)

        // Get screen metrics
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getMetrics(metrics)
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        screenDensity = metrics.densityDpi

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        setupOverlayView()

        Log.d(TAG, "OverlayService created. Screen: ${screenWidth}x${screenHeight}")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.let {
            resultCode = it.getIntExtra(EXTRA_RESULT_CODE, 0)
            resultData = it.getParcelableExtra(EXTRA_DATA)

            if (resultCode != 0 && resultData != null) {
                setupMediaProjection()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            windowManager.removeView(overlayView)
        } catch (e: Exception) {
            Log.e(TAG, "Error removing overlay view", e)
        }
        virtualDisplay?.release()
        mediaProjection?.stop()
        serviceScope.cancel()
        Log.d(TAG, "OverlayService destroyed")
    }

    // ──────────────────────────────────────
    // Overlay View Setup
    // ──────────────────────────────────────

    @SuppressLint("ClickableViewAccessibility")
    private fun setupOverlayView() {
        overlayView = LayoutInflater.from(this).inflate(R.layout.overlay_layout, null)
        overlayButton = overlayView.findViewById(R.id.overlay_button)
        overlayIcon = overlayView.findViewById(R.id.overlay_icon)
        overlayLoading = overlayView.findViewById(R.id.overlay_loading)

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = 0
            y = 0
        }

        // Make button draggable vertically
        var initialY = 0
        var initialTouchY = 0f
        var isDragging = false
        val tapThreshold = 10

        overlayButton.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = params.y
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaY = (event.rawY - initialTouchY).toInt()
                    if (Math.abs(deltaY) > tapThreshold) {
                        isDragging = true
                    }
                    if (isDragging) {
                        params.y = initialY + deltaY
                        windowManager.updateViewLayout(overlayView, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        onButtonTapped()
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(overlayView, params)
    }

    // ──────────────────────────────────────
    // Button Tap → Capture Flow
    // ──────────────────────────────────────

    private fun onButtonTapped() {
        if (isCapturing) return
        isCapturing = true

        // Haptic feedback — short crisp tap
        triggerHaptic()

        if (mediaProjection == null) {
            Toast.makeText(this, getString(R.string.capture_permission_needed), Toast.LENGTH_SHORT).show()
            showErrorState()
            isCapturing = false
            return
        }

        showLoadingState()

        // Brief delay to let the loading state render before capture
        mainHandler.postDelayed({
            captureScreen()
        }, 100)
    }

    /**
     * Trigger a short haptic pulse on button tap for satisfying tactile feedback.
     */
    private fun triggerHaptic() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(
                    VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(40)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Haptic feedback unavailable", e)
        }
    }

    // ──────────────────────────────────────
    // Screenshot Capture (MediaProjection)
    // ──────────────────────────────────────

    private fun setupMediaProjection() {
        val projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection = projectionManager.getMediaProjection(resultCode, resultData!!)

        mediaProjection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                Log.d(TAG, "MediaProjection stopped")
                virtualDisplay?.release()
                mediaProjection = null
            }
        }, mainHandler)
    }

    private fun captureScreen() {
        if (mediaProjection == null) {
            showErrorState()
            isCapturing = false
            return
        }

        // Hide overlay button temporarily to avoid capturing it
        overlayView.visibility = View.INVISIBLE

        mainHandler.postDelayed({
            try {
                val imageReader = ImageReader.newInstance(
                    screenWidth, screenHeight, PixelFormat.RGBA_8888, 2
                )

                virtualDisplay = mediaProjection?.createVirtualDisplay(
                    "RizzAI_Capture",
                    screenWidth, screenHeight, screenDensity,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    imageReader.surface, null, mainHandler
                )

                // Wait briefly for the virtual display to render
                mainHandler.postDelayed({
                    var image: Image? = null
                    try {
                        image = imageReader.acquireLatestImage()
                        if (image != null) {
                            val bitmap = imageToBitmap(image)
                            val croppedBitmap = cropBitmap(bitmap)
                            bitmap.recycle()

                            // Show overlay again
                            overlayView.visibility = View.VISIBLE

                            // Execute the suggestion flow
                            flowCoordinator.executeSuggestionFlow(
                                croppedBitmap,
                                screenWidth,
                                createFlowCallback()
                            )
                        } else {
                            overlayView.visibility = View.VISIBLE
                            showErrorState()
                            isCapturing = false
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Capture error", e)
                        overlayView.visibility = View.VISIBLE
                        showErrorState()
                        isCapturing = false
                    } finally {
                        image?.close()
                        virtualDisplay?.release()
                        virtualDisplay = null
                        imageReader.close()
                    }
                }, 150) // Wait for display to render

            } catch (e: Exception) {
                Log.e(TAG, "Failed to create virtual display", e)
                overlayView.visibility = View.VISIBLE
                showErrorState()
                isCapturing = false
            }
        }, 50) // Brief delay after hiding overlay
    }

    /**
     * Convert Image plane data to Bitmap, handling pixel stride correctly.
     */
    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * screenWidth

        val bitmap = Bitmap.createBitmap(
            screenWidth + rowPadding / pixelStride,
            screenHeight,
            Bitmap.Config.ARGB_8888
        )
        bitmap.copyPixelsFromBuffer(buffer)

        // Crop to exact screen width if there was padding
        return if (rowPadding > 0) {
            val cropped = Bitmap.createBitmap(bitmap, 0, 0, screenWidth, screenHeight)
            bitmap.recycle()
            cropped
        } else {
            bitmap
        }
    }

    /**
     * Crop bitmap to remove status bar (top 80px) and nav bar (bottom 140px).
     */
    private fun cropBitmap(bitmap: Bitmap): Bitmap {
        val topCrop = 80
        val bottomCrop = 140
        val newHeight = bitmap.height - topCrop - bottomCrop

        if (newHeight <= 0) return bitmap

        val cropped = Bitmap.createBitmap(bitmap, 0, topCrop, bitmap.width, newHeight)
        return cropped
    }

    // ──────────────────────────────────────
    // Flow Callbacks
    // ──────────────────────────────────────

    private fun createFlowCallback(): FlowCoordinator.FlowCallback {
        return object : FlowCoordinator.FlowCallback {
            override fun onShowLoading() {
                showLoadingState()
            }

            override fun onShowProfileCreation() {
                resetButtonState()
                isCapturing = false
                // Send broadcast to open ProfileBottomSheet from an Activity context
                sendBroadcast(Intent("com.rizzai.app.SHOW_PROFILE_SHEET"))
            }

            override fun onShowSuggestions(suggestions: List<FlowCoordinator.Suggestion>) {
                resetButtonState()
                isCapturing = false
                // Send broadcast with suggestions data
                val intent = Intent("com.rizzai.app.SHOW_SUGGESTIONS").apply {
                    putExtra("suggestion_count", suggestions.size)
                    for (i in suggestions.indices) {
                        putExtra("type_$i", suggestions[i].type)
                        putExtra("reply_$i", suggestions[i].replyText)
                        putExtra("why_$i", suggestions[i].whyText)
                    }
                }
                sendBroadcast(intent)
            }

            override fun onShowError(message: String) {
                showErrorState()
                isCapturing = false
                val intent = Intent("com.rizzai.app.SHOW_ERROR").apply {
                    putExtra("error_message", message)
                }
                sendBroadcast(intent)
            }

            override fun onShowWarning(message: String) {
                Toast.makeText(this@OverlayService, message, Toast.LENGTH_SHORT).show()
            }

            override fun onShowManualPaste() {
                resetButtonState()
                isCapturing = false
                sendBroadcast(Intent("com.rizzai.app.SHOW_MANUAL_PASTE"))
            }

            override fun onResetButton() {
                resetButtonState()
                isCapturing = false
            }
        }
    }

    // ──────────────────────────────────────
    // Button States
    // ──────────────────────────────────────

    private fun showLoadingState() {
        mainHandler.post {
            overlayIcon.visibility = View.GONE
            overlayLoading.visibility = View.VISIBLE
        }
    }

    private fun showErrorState() {
        mainHandler.post {
            overlayButton.setBackgroundResource(R.drawable.circle_button_bg_error)
            mainHandler.postDelayed({
                resetButtonState()
            }, 500)
        }
    }

    private fun resetButtonState() {
        mainHandler.post {
            overlayButton.setBackgroundResource(R.drawable.circle_button_bg)
            overlayIcon.visibility = View.VISIBLE
            overlayLoading.visibility = View.GONE
        }
    }

    // ──────────────────────────────────────
    // Notification
    // ──────────────────────────────────────

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the floating overlay button active"
            setShowBadge(false)
        }

        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayService::class.java).apply { action = "STOP" },
            PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Open RizzAI",
                    pendingIntent
                ).build()
            )
            .build()
    }
}
