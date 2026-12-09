package com.safewalk.app.fragments

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.safewalk.app.R
import com.safewalk.app.databinding.FragmentProfileBinding
import com.safewalk.app.utils.DataEvent
import com.safewalk.app.utils.Validators
import com.safewalk.app.utils.hideKeyboard
import com.safewalk.app.viewmodels.ProfileViewModel

class ProfileFragment : BaseFragment<FragmentProfileBinding>(FragmentProfileBinding::inflate) {

    private val viewModel: ProfileViewModel by viewModels()
    private var prefilled = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val navController = findNavController()
        // After a rotation Android restores what the user typed: do not overwrite it
        prefilled = savedInstanceState != null

        binding.toolbar.setNavigationOnClickListener { navController.popBackStack() }
        binding.btnSaveProfile.setOnClickListener { attemptSave() }
        binding.etPhone.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptSave()
                true
            } else {
                false
            }
        }
        binding.etFullName.doAfterTextChanged { binding.tilFullName.error = null }
        binding.etPhone.doAfterTextChanged { binding.tilPhone.error = null }

        viewModel.profile.observe(viewLifecycleOwner) { profile ->
            if (!prefilled) {
                binding.etFullName.setText(profile.fullName)
                binding.etPhone.setText(profile.phone)
                prefilled = true
            }
            binding.etEmail.setText(profile.email)
            binding.tvAvatar.text = profile.fullName.trim().firstOrNull()?.uppercase() ?: "?"
        }

        viewModel.isLoading.observe(viewLifecycleOwner) { updateButton() }
        viewModel.isSaving.observe(viewLifecycleOwner) { updateButton() }

        viewModel.events.observe(viewLifecycleOwner) { event ->
            when (val result = event.getContentIfNotHandled()) {
                is DataEvent.Saved -> {
                    Toast.makeText(requireContext(), R.string.msg_profile_saved, Toast.LENGTH_SHORT).show()
                    navController.popBackStack()
                }
                is DataEvent.Error -> {
                    val snackbar = Snackbar.make(binding.root, result.messageRes, Snackbar.LENGTH_LONG)
                    if (viewModel.profile.value == null) {
                        snackbar.setAction(R.string.btn_retry) { viewModel.load() }
                    }
                    snackbar.show()
                }
                else -> Unit
            }
        }
    }

    private fun updateButton() {
        val loading = viewModel.isLoading.value == true
        val saving = viewModel.isSaving.value == true
        binding.btnSaveProfile.isEnabled = !loading && !saving
        binding.btnSaveProfile.setText(if (saving) R.string.btn_please_wait else R.string.btn_save)
    }

    private fun attemptSave() {
        val fullName = binding.etFullName.text?.toString().orEmpty().trim()
        val phone = binding.etPhone.text?.toString().orEmpty().trim()

        val nameError = Validators.validateFullName(fullName)
        val phoneError = Validators.validatePhone(phone)

        binding.tilFullName.error = nameError?.let { getString(it) }
        binding.tilPhone.error = phoneError?.let { getString(it) }
        if (nameError != null || phoneError != null) return

        binding.root.hideKeyboard()
        viewModel.save(fullName, phone)
    }
}