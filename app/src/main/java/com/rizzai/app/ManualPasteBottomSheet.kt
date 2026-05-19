package com.rizzai.app

import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/**
 * Manual paste fallback bottom sheet.
 * Shown when OCR fails — lets user paste the chat text manually.
 */
class ManualPasteBottomSheet : BottomSheetDialogFragment() {

    companion object {
        private const val MAX_CHARS = 800

        fun newInstance(): ManualPasteBottomSheet = ManualPasteBottomSheet()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.bottom_sheet_manual_paste, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val inputText = view.findViewById<TextInputEditText>(R.id.input_paste_text)
        val btnCancel = view.findViewById<MaterialButton>(R.id.btn_cancel_paste)
        val btnGetSuggestions = view.findViewById<MaterialButton>(R.id.btn_get_suggestions_paste)

        // Auto-fill from clipboard if it has text content
        autoFillFromClipboard(inputText)

        btnCancel.setOnClickListener { dismiss() }

        btnGetSuggestions.setOnClickListener {
            var text = inputText.text?.toString()?.trim() ?: ""

            if (text.isEmpty()) {
                inputText.error = getString(R.string.paste_empty_error)
                return@setOnClickListener
            }

            // Trim to max chars
            if (text.length > MAX_CHARS) {
                text = text.takeLast(MAX_CHARS)
                Toast.makeText(
                    requireContext(),
                    getString(R.string.trimmed_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }

            // Execute manual flow
            val coordinator = FlowCoordinator(
                requireContext(),
                CoroutineScope(Dispatchers.Main)
            )

            dismiss()

            coordinator.executeManualFlow(text, object : FlowCoordinator.FlowCallback {
                override fun onShowLoading() {}
                override fun onShowProfileCreation() {
                    ProfileBottomSheet.newInstance().show(parentFragmentManager, "profile")
                }
                override fun onShowSuggestions(suggestions: List<FlowCoordinator.Suggestion>) {
                    SuggestionsBottomSheet.newInstance(suggestions)
                        .show(parentFragmentManager, "suggestions")
                }
                override fun onShowError(message: String) {
                    SuggestionsBottomSheet.newInstanceError(message)
                        .show(parentFragmentManager, "error")
                }
                override fun onShowWarning(message: String) {
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                }
                override fun onShowManualPaste() {} // Already here
                override fun onResetButton() {}
            })
        }
    }

    /**
     * Auto-fills the input field from clipboard if it contains plain text.
     * Saves the user the extra paste step — small UX win.
     */
    private fun autoFillFromClipboard(input: TextInputEditText) {
        try {
            val clipboard = requireContext()
                .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = clipboard.primaryClip ?: return
            if (clip.itemCount == 0) return
            val text = clip.getItemAt(0).coerceToText(requireContext()).toString().trim()
            if (text.isNotEmpty() && input.text.isNullOrEmpty()) {
                input.setText(text)
                input.setSelection(text.length) // cursor to end
            }
        } catch (e: Exception) {
            // Clipboard access can fail on some ROMs — fail silently
        }
    }

    override fun getTheme(): Int = R.style.Theme_RizzAI_BottomSheet
}
