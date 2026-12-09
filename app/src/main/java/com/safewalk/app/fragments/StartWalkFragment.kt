package com.safewalk.app.fragments

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.safewalk.app.R
import com.safewalk.app.databinding.FragmentStartWalkBinding
import com.safewalk.app.utils.WalkEvent
import com.safewalk.app.utils.WalkValidators
import com.safewalk.app.utils.hideKeyboard
import com.safewalk.app.viewmodels.ContactState
import com.safewalk.app.viewmodels.EmergencyContactViewModel
import com.safewalk.app.viewmodels.StartWalkViewModel

class StartWalkFragment : BaseFragment<FragmentStartWalkBinding>(FragmentStartWalkBinding::inflate) {

    private val contactViewModel: EmergencyContactViewModel by viewModels()
    private val walkViewModel: StartWalkViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val navController = findNavController()

        binding.toolbar.setNavigationOnClickListener { navController.popBackStack() }

        binding.tvDurationValue.text =
            getString(R.string.duration_minutes_format, binding.sliderDuration.value.toInt())
        binding.sliderDuration.addOnChangeListener { _, value, _ ->
            binding.tvDurationValue.text = getString(R.string.duration_minutes_format, value.toInt())
        }

        binding.etDestination.doAfterTextChanged { binding.tilDestination.error = null }
        binding.etDestination.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptStart()
                true
            } else {
                false
            }
        }

        binding.btnChangeContact.setOnClickListener {
            navController.navigate(R.id.action_startWalk_to_emergencyContact)
        }
        binding.btnStartJourney.setOnClickListener { attemptStart() }

        contactViewModel.state.observe(viewLifecycleOwner) { state -> renderContact(state) }

        walkViewModel.isStarting.observe(viewLifecycleOwner) { starting ->
            binding.btnStartJourney.isEnabled = !starting
            binding.btnStartJourney.setText(if (starting) R.string.btn_please_wait else R.string.btn_start_journey)
        }

        walkViewModel.events.observe(viewLifecycleOwner) { event ->
            when (val result = event.getContentIfNotHandled()) {
                is WalkEvent.Started -> navController.navigate(R.id.action_startWalk_to_activeWalk)
                is WalkEvent.Error -> Snackbar.make(binding.root, result.messageRes, Snackbar.LENGTH_LONG).show()
                else -> Unit
            }
        }
    }

    override fun onResume() {
        super.onResume()
        contactViewModel.load()
    }

    private fun attemptStart() {
        val destination = binding.etDestination.text?.toString().orEmpty().trim()
        val destinationError = WalkValidators.validateDestination(destination)
        binding.tilDestination.error = destinationError?.let { getString(it) }
        if (destinationError != null) return

        // A journey can only start when an emergency contact is configured
        when (contactViewModel.state.value) {
            is ContactState.Loaded -> Unit
            is ContactState.Empty -> {
                Snackbar.make(binding.root, R.string.error_contact_required_for_walk, Snackbar.LENGTH_LONG)
                    .setAction(R.string.btn_add) {
                        findNavController().navigate(R.id.action_startWalk_to_emergencyContact)
                    }
                    .show()
                return
            }
            is ContactState.Failed -> {
                Snackbar.make(binding.root, R.string.error_contact_load, Snackbar.LENGTH_LONG)
                    .setAction(R.string.btn_retry) { contactViewModel.load() }
                    .show()
                return
            }
            else -> {
                Snackbar.make(binding.root, R.string.msg_contact_loading_wait, Snackbar.LENGTH_SHORT).show()
                return
            }
        }

        binding.root.hideKeyboard()
        walkViewModel.start(destination, binding.sliderDuration.value.toInt())
    }

    private fun renderContact(state: ContactState) {
        when (state) {
            is ContactState.Loading -> {
                binding.tvContactName.setText(R.string.contact_loading)
                binding.tvContactPhone.text = ""
                binding.btnChangeContact.setText(R.string.btn_change)
            }
            is ContactState.Empty -> {
                binding.tvContactName.setText(R.string.contact_none_title)
                binding.tvContactPhone.setText(R.string.contact_none_sub)
                binding.btnChangeContact.setText(R.string.btn_add)
            }
            is ContactState.Loaded -> {
                binding.tvContactName.text = state.contact.name
                binding.tvContactPhone.text = state.contact.phone
                binding.btnChangeContact.setText(R.string.btn_change)
            }
            is ContactState.Failed -> {
                binding.tvContactName.setText(R.string.contact_failed_title)
                binding.tvContactPhone.setText(R.string.contact_failed_sub)
                binding.btnChangeContact.setText(R.string.btn_change)
            }
        }
    }
}