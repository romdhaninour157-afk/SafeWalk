package com.safewalk.app.fragments

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.safewalk.app.R
import com.safewalk.app.adapters.JourneyAdapter
import com.safewalk.app.databinding.FragmentHomeBinding
import com.safewalk.app.models.JourneyUiItem
import com.safewalk.app.utils.GreetingHelper
import com.safewalk.app.viewmodels.ActiveJourneyState
import com.safewalk.app.viewmodels.ActiveJourneyViewModel
import com.safewalk.app.viewmodels.ContactState
import com.safewalk.app.viewmodels.EmergencyContactViewModel
import com.safewalk.app.viewmodels.HomeViewModel

class HomeFragment : BaseFragment<FragmentHomeBinding>(FragmentHomeBinding::inflate) {

    private val homeViewModel: HomeViewModel by viewModels()
    private val contactViewModel: EmergencyContactViewModel by viewModels()
    private val journeyViewModel: ActiveJourneyViewModel by viewModels()

    private var contactState: ContactState = ContactState.Loading
    private var journeyState: ActiveJourneyState = ActiveJourneyState.Loading

    // True once a real result (not "Loading") has been shown. Avoids flicker on every onResume.
    private var hasResolvedContact = false
    private var hasResolvedJourney = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        hasResolvedContact = false
        hasResolvedJourney = false
        contactState = ContactState.Loading
        journeyState = ActiveJourneyState.Loading
        val navController = findNavController()

        // Phase 12: replace this empty list with the user's real journeys from Firestore
        showJourneys(emptyList())

        binding.btnStartWalk.setOnClickListener {
            if (journeyViewModel.state.value is ActiveJourneyState.Active) {
                navController.navigate(R.id.activeWalkFragment)
            } else {
                navController.navigate(R.id.action_home_to_startWalk)
            }
        }
        binding.btnSos.setOnClickListener { navController.navigate(R.id.action_home_to_sos) }
        binding.btnProfile.setOnClickListener { navController.navigate(R.id.action_home_to_profile) }
        binding.btnSettings.setOnClickListener { navController.navigate(R.id.settingsFragment) }
        binding.btnEditContact.setOnClickListener { navController.navigate(R.id.action_home_to_emergencyContact) }
        binding.btnViewAllJourneys.setOnClickListener { navController.navigate(R.id.historyFragment) }

        contactViewModel.state.observe(viewLifecycleOwner) { state ->
            if (state is ContactState.Loading && hasResolvedContact) return@observe
            if (state !is ContactState.Loading) hasResolvedContact = true
            contactState = state
            renderContactCard(state)
            renderSetupCard(state)
            renderSafetyStatus()
        }

        journeyViewModel.state.observe(viewLifecycleOwner) { state ->
            if (state is ActiveJourneyState.Loading && hasResolvedJourney) return@observe
            if (state !is ActiveJourneyState.Loading) hasResolvedJourney = true
            journeyState = state
            renderStartButton()
            renderSafetyStatus()
        }
    }

    override fun onResume() {
        super.onResume()
        binding.tvGreeting.setText(GreetingHelper.greetingRes())
        val firstName = homeViewModel.displayFirstName
        binding.tvUserName.text = firstName.ifEmpty { getString(R.string.home_name_fallback) }
        contactViewModel.load()
        journeyViewModel.load()
    }

    private fun showJourneys(items: List<JourneyUiItem>) {
        binding.rvRecentJourneys.adapter = JourneyAdapter(items)
        binding.rvRecentJourneys.isVisible = items.isNotEmpty()
        binding.btnViewAllJourneys.isVisible = items.isNotEmpty()
        binding.layoutNoJourneys.isVisible = items.isEmpty()
    }

    private fun renderStartButton() {
        val active = journeyState is ActiveJourneyState.Active
        binding.btnStartWalk.setText(if (active) R.string.btn_resume_walk else R.string.btn_start_walk)
    }

    private fun renderContactCard(state: ContactState) {
        when (state) {
            is ContactState.Loading -> {
                binding.tvContactName.setText(R.string.contact_loading)
                binding.tvContactPhone.text = ""
                binding.btnEditContact.setText(R.string.btn_edit)
            }
            is ContactState.Empty -> {
                binding.tvContactName.setText(R.string.contact_none_title)
                binding.tvContactPhone.setText(R.string.contact_none_sub)
                binding.btnEditContact.setText(R.string.btn_add)
            }
            is ContactState.Loaded -> {
                binding.tvContactName.text = state.contact.name
                binding.tvContactPhone.text = state.contact.phone
                binding.btnEditContact.setText(R.string.btn_edit)
            }
            is ContactState.Failed -> {
                binding.tvContactName.setText(R.string.contact_failed_title)
                binding.tvContactPhone.setText(R.string.contact_failed_sub)
                binding.btnEditContact.setText(R.string.btn_edit)
            }
        }
    }

    // The status describes the app setup and the journey only. It never claims the user is physically safe.
    private fun renderSafetyStatus() {
        if (journeyState is ActiveJourneyState.Active) {
            applyStatus(
                R.string.status_active, R.string.status_active_sub,
                R.drawable.ic_location, R.color.safewalk_teal_dark, R.color.safewalk_teal_light
            )
            return
        }
        when (contactState) {
            is ContactState.Loading -> applyStatus(
                R.string.status_checking, R.string.status_checking_sub,
                R.drawable.ic_shield, R.color.safewalk_text_secondary, R.color.safewalk_gray_light
            )
            is ContactState.Empty -> applyStatus(
                R.string.status_setup_needed, R.string.status_setup_needed_sub,
                R.drawable.ic_warning, R.color.safewalk_red, R.color.safewalk_red_light
            )
            is ContactState.Loaded -> applyStatus(
                R.string.status_ready, R.string.status_ready_sub,
                R.drawable.ic_shield, R.color.safewalk_teal_dark, R.color.safewalk_teal_light
            )
            is ContactState.Failed -> applyStatus(
                R.string.status_unknown, R.string.status_unknown_sub,
                R.drawable.ic_warning, R.color.safewalk_text_secondary, R.color.safewalk_gray_light
            )
        }
    }

    private fun applyStatus(
        @StringRes title: Int,
        @StringRes subtitle: Int,
        @DrawableRes icon: Int,
        @ColorRes iconColor: Int,
        @ColorRes backgroundColor: Int
    ) {
        val context = requireContext()
        binding.tvSafetyStatus.setText(title)
        binding.tvSafetySub.setText(subtitle)
        binding.ivSafetyIcon.setImageResource(icon)
        binding.ivSafetyIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, iconColor))
        binding.ivSafetyIcon.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, backgroundColor))
    }

    private fun renderSetupCard(state: ContactState) {
        when (state) {
            is ContactState.Empty -> {
                binding.cardSetup.isVisible = true
                binding.tvSetupTitle.setText(R.string.setup_card_title)
                binding.tvSetupMessage.setText(R.string.setup_card_message)
                binding.btnSetupAction.setText(R.string.btn_add_contact)
                binding.btnSetupAction.setOnClickListener {
                    findNavController().navigate(R.id.action_home_to_emergencyContact)
                }
            }
            is ContactState.Failed -> {
                binding.cardSetup.isVisible = true
                binding.tvSetupTitle.setText(R.string.setup_failed_title)
                binding.tvSetupMessage.setText(R.string.setup_failed_message)
                binding.btnSetupAction.setText(R.string.btn_retry)
                binding.btnSetupAction.setOnClickListener { contactViewModel.load() }
            }
            is ContactState.Loaded -> binding.cardSetup.isVisible = false
            is ContactState.Loading -> Unit // keep the card as it is while reloading
        }
    }
}