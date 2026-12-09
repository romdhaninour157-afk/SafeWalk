package com.safewalk.app.fragments

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.safewalk.app.R
import com.safewalk.app.databinding.FragmentEmergencyContactBinding
import com.safewalk.app.utils.DataEvent
import com.safewalk.app.utils.Validators
import com.safewalk.app.utils.hideKeyboard
import com.safewalk.app.viewmodels.ContactState
import com.safewalk.app.viewmodels.EmergencyContactViewModel

class EmergencyContactFragment :
    BaseFragment<FragmentEmergencyContactBinding>(FragmentEmergencyContactBinding::inflate) {

    private val viewModel: EmergencyContactViewModel by viewModels()
    private var prefilled = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val navController = findNavController()
        prefilled = savedInstanceState != null

        binding.toolbar.setNavigationOnClickListener { navController.popBackStack() }
        binding.btnSaveContact.setOnClickListener { attemptSave() }
        binding.btnDeleteContact.setOnClickListener { confirmDelete() }
        binding.etContactPhone.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptSave()
                true
            } else {
                false
            }
        }
        binding.etContactName.doAfterTextChanged { binding.tilContactName.error = null }
        binding.etContactPhone.doAfterTextChanged { binding.tilContactPhone.error = null }

        viewModel.state.observe(viewLifecycleOwner) { state -> render(state) }
        viewModel.isSaving.observe(viewLifecycleOwner) { updateButtons() }

        viewModel.events.observe(viewLifecycleOwner) { event ->
            when (val result = event.getContentIfNotHandled()) {
                is DataEvent.Saved -> {
                    Toast.makeText(requireContext(), R.string.msg_contact_saved, Toast.LENGTH_SHORT).show()
                    navController.popBackStack()
                }
                is DataEvent.Deleted -> {
                    Toast.makeText(requireContext(), R.string.msg_contact_deleted, Toast.LENGTH_SHORT).show()
                    navController.popBackStack()
                }
                is DataEvent.Error -> Snackbar.make(binding.root, result.messageRes, Snackbar.LENGTH_LONG).show()
                null -> Unit
            }
        }

        viewModel.load()
    }

    private fun render(state: ContactState) {
        when (state) {
            is ContactState.Loaded -> {
                if (!prefilled) {
                    binding.etContactName.setText(state.contact.name)
                    binding.etContactPhone.setText(state.contact.phone)
                    prefilled = true
                }
            }
            is ContactState.Failed -> {
                Snackbar.make(binding.root, R.string.error_contact_load, Snackbar.LENGTH_LONG)
                    .setAction(R.string.btn_retry) { viewModel.load() }
                    .show()
            }
            else -> Unit
        }
        binding.btnDeleteContact.isVisible = state is ContactState.Loaded
        updateButtons()
    }

    private fun updateButtons() {
        val state = viewModel.state.value
        val saving = viewModel.isSaving.value == true
        val editable = state is ContactState.Empty || state is ContactState.Loaded
        binding.btnSaveContact.isEnabled = editable && !saving
        binding.btnDeleteContact.isEnabled = !saving
        binding.btnSaveContact.setText(if (saving) R.string.btn_please_wait else R.string.btn_save_contact)
    }

    private fun attemptSave() {
        val name = binding.etContactName.text?.toString().orEmpty().trim()
        val phone = binding.etContactPhone.text?.toString().orEmpty().trim()

        val nameError = Validators.validateContactName(name)
        val phoneError = Validators.validateContactPhone(phone)

        binding.tilContactName.error = nameError?.let { getString(it) }
        binding.tilContactPhone.error = phoneError?.let { getString(it) }
        if (nameError != null || phoneError != null) return

        binding.root.hideKeyboard()
        viewModel.save(name, phone)
    }

    private fun confirmDelete() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_delete_contact_title)
            .setMessage(R.string.dialog_delete_contact_message)
            .setNegativeButton(R.string.btn_cancel, null)
            .setPositiveButton(R.string.btn_delete) { _, _ -> viewModel.delete() }
            .show()
    }
}