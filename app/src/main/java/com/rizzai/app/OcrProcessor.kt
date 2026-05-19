package com.rizzai.app

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Processes screenshots using Google ML Kit on-device text recognition.
 * No network required — all OCR runs locally on the device.
 */
object OcrProcessor {

    private const val TAG = "OcrProcessor"

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    /**
     * Process a bitmap image and extract text with bounding box information.
     *
     * @param bitmap The screenshot bitmap to process
     * @param onSuccess Called with the full VisionText result (includes bounding boxes)
     * @param onFailure Called with the error if OCR fails
     */
    fun processImage(
        bitmap: Bitmap,
        onSuccess: (Text) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val inputImage = InputImage.fromBitmap(bitmap, 0)

        recognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                Log.d(TAG, "OCR success: ${visionText.textBlocks.size} blocks detected")
                onSuccess(visionText)
                // Recycle bitmap after processing to free memory
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
            .addOnFailureListener { exception ->
                Log.e(TAG, "OCR failed", exception)
                onFailure(exception)
                // Recycle bitmap even on failure
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
    }
}
