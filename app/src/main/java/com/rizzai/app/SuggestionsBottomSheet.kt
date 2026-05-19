package com.rizzai.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton

/**
 * Bottom sheet displaying 3 reply suggestions (Playful, Direct, Chill).
 * Core product UI — shows loading skeleton, suggestion cards, or error state.
 */
class SuggestionsBottomSheet : BottomSheetDialogFragment() {

    companion object {
        private const val ARG_ERROR = "error_message"
        private const val AUTO_DISMISS_MS = 45000L

        fun newInstance(suggestions: List<FlowCoordinator.Suggestion>): SuggestionsBottomSheet {
            return SuggestionsBottomSheet().apply {
                this.suggestions = suggestions
            }
        }

        fun newInstanceError(errorMessage: String): SuggestionsBottomSheet {
            return SuggestionsBottomSheet().apply {
                arguments = Bundle().apply { putString(ARG_ERROR, errorMessage) }
            }
        }
    }

    private var suggestions: List<FlowCoordinator.Suggestion>? = null
    private val autoHandler = Handler(Looper.getMainLooper())
    private val autoDismissRunnable = Runnable {
        if (isAdded) dismiss()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.bottom_sheet_suggestions, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val loadingContainer = view.findViewById<LinearLayout>(R.id.loading_container)
        val cardsContainer = view.findViewById<LinearLayout>(R.id.cards_container)
        val errorContainer = view.findViewById<LinearLayout>(R.id.error_container)

        // Close button
        view.findViewById<ImageView>(R.id.btn_close).setOnClickListener { dismiss() }

        // Switch person
        view.findViewById<TextView>(R.id.btn_switch_person).setOnClickListener {
            dismiss()
            ProfileBottomSheet.newInstance().show(parentFragmentManager, "profile_switch")
        }

        // Check for error mode
        val errorMsg = arguments?.getString(ARG_ERROR)
        if (errorMsg != null) {
            showErrorState(view, errorMsg)
            return
        }

        // Show suggestions if available
        val sugs = suggestions
        if (sugs != null && sugs.isNotEmpty()) {
            loadingContainer.visibility = View.GONE
            showSuggestions(view, sugs)
        } else {
            // Loading state is default in XML
            loadingContainer.visibility = View.VISIBLE
        }

        // Auto-dismiss timer
        autoHandler.postDelayed(autoDismissRunnable, AUTO_DISMISS_MS)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        autoHandler.removeCallbacks(autoDismissRunnable)
    }

    private fun showSuggestions(view: View, suggestions: List<FlowCoordinator.Suggestion>) {
        val cardsContainer = view.findViewById<LinearLayout>(R.id.cards_container)
        val coordinator = FlowCoordinator(requireContext(),
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main))

        // Map suggestions to card views
        val cardMappings = listOf(
            Triple(R.id.text_playful, R.id.why_playful, R.id.btn_copy_playful),
            Triple(R.id.text_direct, R.id.why_direct, R.id.btn_copy_direct),
            Triple(R.id.text_chill, R.id.why_chill, R.id.btn_copy_chill)
        )

        for (i in suggestions.indices.take(3)) {
            val (textId, whyId, copyId) = cardMappings[i]
            val suggestion = suggestions[i]

            view.findViewById<TextView>(textId).text = suggestion.replyText
            view.findViewById<TextView>(whyId).text = suggestion.whyText

            view.findViewById<TextView>(copyId).setOnClickListener {
                coordinator.copySuggestion(suggestion.replyText)
                // Dismiss after delay
                Handler(Looper.getMainLooper()).postDelayed({ dismiss() }, 600)
            }
        }

        // Fade in cards
        val fadeIn = AlphaAnimation(0f, 1f).apply { duration = 200 }
        cardsContainer.startAnimation(fadeIn)
        cardsContainer.visibility = View.VISIBLE
    }

    private fun showErrorState(view: View, message: String) {
        view.findViewById<LinearLayout>(R.id.loading_container).visibility = View.GONE
        view.findViewById<LinearLayout>(R.id.cards_container).visibility = View.GONE

        val errorContainer = view.findViewById<LinearLayout>(R.id.error_container)
        errorContainer.visibility = View.VISIBLE
        view.findViewById<TextView>(R.id.error_text).text = message

        view.findViewById<MaterialButton>(R.id.btn_try_again).setOnClickListener {
            // TODO: Re-trigger the capture flow
            dismiss()
        }

        view.findViewById<TextView>(R.id.btn_paste_manually).setOnClickListener {
            dismiss()
            ManualPasteBottomSheet.newInstance().show(parentFragmentManager, "manual_paste")
        }
    }

    override fun getTheme(): Int = R.style.Theme_RizzAI_BottomSheet
}
