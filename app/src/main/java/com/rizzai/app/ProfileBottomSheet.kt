package com.rizzai.app

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.rizzai.app.db.Profile
import com.rizzai.app.db.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Bottom sheet for creating or editing a person's profile.
 * Shown when the user taps the overlay button with no active profile.
 */
class ProfileBottomSheet : BottomSheetDialogFragment() {

    companion object {
        private const val ARG_PROFILE_ID = "profile_id"

        fun newInstance(profileId: String? = null): ProfileBottomSheet {
            return ProfileBottomSheet().apply {
                arguments = Bundle().apply {
                    profileId?.let { putString(ARG_PROFILE_ID, it) }
                }
            }
        }
    }

    private lateinit var profileRepository: ProfileRepository
    private var existingProfile: Profile? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.bottom_sheet_profile, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        profileRepository = ProfileRepository(requireContext())

        val inputName = view.findViewById<TextInputEditText>(R.id.input_name)
        val inputNameLayout = view.findViewById<TextInputLayout>(R.id.input_name_layout)
        val chipGroup = view.findViewById<ChipGroup>(R.id.chip_group_platform)
        val inputHowMet = view.findViewById<TextInputEditText>(R.id.input_how_met)
        val inputInterests = view.findViewById<TextInputEditText>(R.id.input_interests)
        val btnSave = view.findViewById<MaterialButton>(R.id.btn_save_profile)

        // Load existing profile if editing
        val profileId = arguments?.getString(ARG_PROFILE_ID)
        if (profileId != null) {
            CoroutineScope(Dispatchers.Main).launch {
                existingProfile = profileRepository.getById(profileId)
                existingProfile?.let { profile ->
                    inputName.setText(profile.name)
                    inputHowMet.setText(profile.howMet)
                    inputInterests.setText(profile.herInterests)

                    // Select correct platform chip
                    val chipId = when (profile.platform.lowercase()) {
                        "instagram" -> R.id.chip_instagram
                        "whatsapp" -> R.id.chip_whatsapp
                        "tinder" -> R.id.chip_tinder
                        "bumble" -> R.id.chip_bumble
                        else -> R.id.chip_other
                    }
                    chipGroup.check(chipId)
                }
            }
        }

        btnSave.setOnClickListener {
            val name = inputName.text?.toString()?.trim() ?: ""

            if (name.isEmpty()) {
                inputNameLayout.error = getString(R.string.name_required)
                return@setOnClickListener
            }

            inputNameLayout.error = null

            val platform = when (chipGroup.checkedChipId) {
                R.id.chip_instagram -> "instagram"
                R.id.chip_whatsapp -> "whatsapp"
                R.id.chip_tinder -> "tinder"
                R.id.chip_bumble -> "bumble"
                else -> "other"
            }

            val id = existingProfile?.id
                ?: "${platform}_${name.lowercase().replace(" ", "_")}"

            val howMet = inputHowMet.text?.toString()?.trim() ?: ""
            val interests = inputInterests.text?.toString()?.trim() ?: ""

            val userStyle = requireContext()
                .getSharedPreferences("rizzai_prefs", android.content.Context.MODE_PRIVATE)
                .getString("user_style_baseline", "casual") ?: "casual"

            val profile = existingProfile?.copy(
                name = name,
                platform = platform,
                howMet = howMet,
                herInterests = interests
            ) ?: Profile(
                id = id,
                name = name,
                platform = platform,
                howMet = howMet,
                herInterests = interests,
                insideJokes = "",
                conversationStage = "opener",
                engagementScore = 5,
                lastMessageTimestamp = System.currentTimeMillis(),
                messagesSentLog = "[]",
                userStyleBaseline = userStyle
            )

            CoroutineScope(Dispatchers.Main).launch {
                profileRepository.insert(profile)

                // Set as current profile
                val coordinator = FlowCoordinator(requireContext(),
                    CoroutineScope(Dispatchers.Main))
                coordinator.setCurrentProfileId(profile.id)

                Toast.makeText(requireContext(), "Profile saved!", Toast.LENGTH_SHORT).show()
                dismiss()
            }
        }
    }

    override fun getTheme(): Int = R.style.Theme_RizzAI_BottomSheet
}
