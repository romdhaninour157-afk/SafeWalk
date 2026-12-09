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
import com.safewalk.app.databinding.FragmentForgotPasswordBinding
import com.safewalk.app.utils.Validators
import com.safewalk.app.utils.hideKeyboard
import com.safewalk.app.viewmodels.AuthEvent
import com.safewalk.app.viewmodels.AuthViewModel

class ForgotPasswordFragment : BaseFragment<FragmentForgotPasswordBinding>(FragmentForgotPasswordBinding::inflate) {

    private val viewModel: AuthViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val navController = findNavController()

        binding.toolbar.setNavigationOnClickListener { navController.popBackStack() }
        binding.btnSendReset.setOnClickListener { attemptReset() }
        binding.etEmail.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptReset()
                true
            } else {
                false
            }
        }
        binding.etEmail.doAfterTextChanged { binding.tilEmail.error = null }

        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            binding.btnSendReset.isEnabled = !loading
            binding.btnSendReset.setText(if (loading) R.string.btn_please_wait else R.string.btn_send_reset)
        }

        viewModel.events.observe(viewLifecycleOwner) { event ->
            when (val result = event.getContentIfNotHandled()) {
                is AuthEvent.Success -> {
                    Toast.makeText(requireContext(), R.string.msg_reset_sent, Toast.LENGTH_LONG).show()
                    navController.popBackStack()
                }
                is AuthEvent.Error -> Snackbar.make(binding.root, result.messageRes, Snackbar.LENGTH_LONG).show()
                null -> Unit
            }
        }
    }

    private fun attemptReset() {
        val email = binding.etEmail.text?.toString().orEmpty().trim()
        val emailError = Validators.validateEmail(email)
        binding.tilEmail.error = emailError?.let { getString(it) }
        if (emailError != null) return

        binding.root.hideKeyboard()
        viewModel.sendPasswordReset(email)
    }
}