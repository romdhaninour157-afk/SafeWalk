package com.safewalk.app.fragments

import android.os.Bundle
import android.view.View
import androidx.annotation.StringRes
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.safewalk.app.R
import com.safewalk.app.databinding.FragmentSettingsBinding
import com.safewalk.app.services.MovementAlertCenter
import com.safewalk.app.services.TrackingService
import com.safewalk.app.utils.MovementPrefs
import com.safewalk.app.viewmodels.SettingsViewModel

class SettingsFragment : BaseFragment<FragmentSettingsBinding>(FragmentSettingsBinding::inflate) {

    private val viewModel: SettingsViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val navController = findNavController()
        val appContext = requireContext().applicationContext

        binding.rowProfile.setOnClickListener { navController.navigate(R.id.action_settings_to_profile) }
        binding.rowEmergencyContact.setOnClickListener { navController.navigate(R.id.action_settings_to_emergencyContact) }

        // Sensitivity: 0 = off, 1 = low, 2 = medium, 3 = high (saved on the device)
        val savedLevel = MovementPrefs.getLevel(appContext)
        binding.sliderSensitivity.value = savedLevel.toFloat()
        binding.tvSensitivityValue.setText(labelFor(savedLevel))
        binding.sliderSensitivity.addOnChangeListener { _, value, fromUser ->
            val level = value.toInt()
            binding.tvSensitivityValue.setText(labelFor(level))
            if (fromUser) MovementPrefs.setLevel(appContext, level)
        }

        // Shows the countdown screen. Nothing is sent or saved.
        binding.btnTestAlert.setOnClickListener { MovementAlertCenter.startTest(appContext) }

        binding.btnLogout.setOnClickListener {
            // Privacy: never keep tracking or alerting a user who logged out
            TrackingService.stop(requireContext())
            MovementAlertCenter.dismiss(appContext)
            viewModel.logout()
            navController.navigate(R.id.action_settings_to_welcome)
        }
    }

    @StringRes
    private fun labelFor(level: Int): Int = when (level) {
        0 -> R.string.sensitivity_off
        1 -> R.string.sensitivity_low
        2 -> R.string.sensitivity_medium
        else -> R.string.sensitivity_high
    }
}