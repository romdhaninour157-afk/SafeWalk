package com.safewalk.app.fragments

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.safewalk.app.R
import com.safewalk.app.databinding.FragmentSosBinding
import com.safewalk.app.models.EmergencyContact
import com.safewalk.app.models.SosLocation
import com.safewalk.app.utils.SosLocationProvider
import com.safewalk.app.viewmodels.ContactState
import com.safewalk.app.viewmodels.EmergencyContactViewModel
import com.safewalk.app.viewmodels.SosAction
import com.safewalk.app.viewmodels.SosCommand
import com.safewalk.app.viewmodels.SosLocationState
import com.safewalk.app.viewmodels.SosLogState
import com.safewalk.app.viewmodels.SosViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class SosFragment : BaseFragment<FragmentSosBinding>(FragmentSosBinding::inflate) {

    private val contactViewModel: EmergencyContactViewModel by viewModels()
    private val sosViewModel: SosViewModel by viewModels()

    private var contact: EmergencyContact? = null
    private var pendingAfterPermission: (() -> Unit)? = null
    private var askedForLocation = false
    private var missingContactShown = false

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        askedForLocation = true
        val action = pendingAfterPermission
        pendingAfterPermission = null
        if (view != null) {
            sosViewModel.refreshLocation(requireContext().applicationContext)
            action?.invoke()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        missingContactShown = false
        arguments?.getString("eventId")?.let { sosViewModel.attachEvent(it) }

        binding.btnImSafe.setOnClickListener { findNavController().popBackStack() }
        binding.btnCallContact.setOnClickListener { sosViewModel.requestCall() }
        binding.btnSendLocation.setOnClickListener {
            if (!SosLocationProvider.hasPermission(requireContext()) && !askedForLocation) {
                // Ask once, then continue with or without a location (the SOS must never be blocked)
                pendingAfterPermission = { sosViewModel.requestMessage() }
                locationPermissionLauncher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                )
            } else {
                sosViewModel.requestMessage()
            }
        }

        contactViewModel.state.observe(viewLifecycleOwner) { state -> renderContact(state) }
        sosViewModel.location.observe(viewLifecycleOwner) { state -> renderLocation(state) }
        sosViewModel.isPreparing.observe(viewLifecycleOwner) { updateButtons() }
        sosViewModel.logState.observe(viewLifecycleOwner) { state -> renderLog(state) }

        sosViewModel.commands.observe(viewLifecycleOwner) { event ->
            when (val command = event.getContentIfNotHandled()) {
                is SosCommand.SendMessage -> openMessage(command.location)
                is SosCommand.Dial -> openDialer()
                null -> Unit
            }
        }

        sosViewModel.refreshLocation(requireContext().applicationContext)
    }

    override fun onResume() {
        super.onResume()
        contactViewModel.load()
    }

    // ---------- Actions ----------

    private fun openDialer() {
        val current = contact ?: return
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${current.phone}"))
        try {
            startActivity(intent)
            binding.tvSosNote.setText(R.string.sos_opened_call)
            sosViewModel.logAction(SosAction.CALL)
        } catch (e: ActivityNotFoundException) {
            Snackbar.make(binding.root, R.string.error_no_dialer, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun openMessage(location: SosLocation?) {
        val current = contact ?: return
        val body = buildMessage(location)
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${current.phone}"))
            .putExtra("sms_body", body)
        try {
            startActivity(smsIntent)
        } catch (e: ActivityNotFoundException) {
            // Fallback: let the user pick any app that can share text
            val share = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, body)
            try {
                startActivity(Intent.createChooser(share, null))
            } catch (e2: ActivityNotFoundException) {
                Snackbar.make(binding.root, R.string.error_no_sms_app, Snackbar.LENGTH_LONG).show()
                return
            }
        }
        binding.tvSosNote.setText(R.string.sos_opened_message)
        sosViewModel.logAction(SosAction.MESSAGE)
    }

    private fun buildMessage(location: SosLocation?): String {
        if (location == null) return getString(R.string.sos_message_no_location)
        val link = String.format(
            Locale.US, "https://maps.google.com/?q=%.6f,%.6f", location.latitude, location.longitude
        )
        val time = formatTime(location.timeMillis)
        val accuracy = location.accuracyMeters
        return if (accuracy != null) {
            getString(R.string.sos_message_with_location, time, accuracy.roundToInt(), link)
        } else {
            getString(R.string.sos_message_with_location_noacc, time, link)
        }
    }

    private fun formatTime(millis: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))

    // ---------- Rendering ----------

    private fun renderContact(state: ContactState) {
        when (state) {
            is ContactState.Loaded -> {
                contact = state.contact
                binding.tvContactName.text = state.contact.name
                binding.tvContactPhone.text = state.contact.phone
            }
            is ContactState.Empty -> {
                contact = null
                binding.tvContactName.setText(R.string.contact_none_title)
                binding.tvContactPhone.text = ""
                binding.tvSosNote.setText(R.string.sos_contact_missing)
                if (!missingContactShown) {
                    missingContactShown = true
                    Snackbar.make(binding.root, R.string.sos_contact_missing, Snackbar.LENGTH_LONG)
                        .setAction(R.string.btn_add) {
                            findNavController().navigate(R.id.emergencyContactFragment)
                        }
                        .show()
                }
            }
            is ContactState.Loading -> {
                if (contact == null) binding.tvContactName.setText(R.string.contact_loading)
            }
            is ContactState.Failed -> {
                if (contact == null) {
                    binding.tvContactName.setText(R.string.contact_failed_title)
                    binding.tvContactPhone.setText(R.string.contact_failed_sub)
                }
            }
        }
        updateButtons()
    }

    private fun renderLocation(state: SosLocationState) {
        when (state) {
            is SosLocationState.Searching -> binding.tvLocationStatus.setText(R.string.sos_location_waiting)
            is SosLocationState.NoPermission -> binding.tvLocationStatus.setText(R.string.sos_location_no_permission)
            is SosLocationState.Unavailable -> binding.tvLocationStatus.setText(R.string.sos_location_unavailable)
            is SosLocationState.Found -> {
                val time = formatTime(state.location.timeMillis)
                val accuracy = state.location.accuracyMeters
                binding.tvLocationStatus.text = if (accuracy != null) {
                    getString(R.string.sos_location_found, accuracy.roundToInt(), time)
                } else {
                    getString(R.string.sos_location_found_noacc, time)
                }
            }
        }
    }

    private fun renderLog(state: SosLogState) {
        binding.tvLogStatus.isVisible = state != SosLogState.NONE
        when (state) {
            SosLogState.NONE -> Unit
            SosLogState.SAVING -> binding.tvLogStatus.setText(R.string.sos_log_saving)
            SosLogState.SAVED -> binding.tvLogStatus.setText(R.string.sos_log_saved)
            SosLogState.FAILED -> binding.tvLogStatus.setText(R.string.sos_log_failed)
        }
    }

    private fun updateButtons() {
        val hasContact = contact != null
        val preparing = sosViewModel.isPreparing.value == true
        binding.btnCallContact.isEnabled = hasContact
        binding.btnSendLocation.isEnabled = hasContact && !preparing
        binding.btnSendLocation.setText(if (preparing) R.string.btn_please_wait else R.string.btn_send_location)
    }
}