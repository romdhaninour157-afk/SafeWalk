package com.safewalk.app.fragments

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.safewalk.app.R
import com.safewalk.app.databinding.FragmentRegisterBinding
import com.safewalk.app.utils.Validators
import com.safewalk.app.utils.hideKeyboard
import com.safewalk.app.viewmodels.AuthEvent
import com.safewalk.app.viewmodels.AuthViewModel

class RegisterFragment : BaseFragment<FragmentRegisterBinding>(FragmentRegisterBinding::inflate) {

    private val viewModel: AuthViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val navController = findNavController()

        binding.toolbar.setNavigationOnClickListener { navController.popBackStack() }

        binding.btnRegister.setOnClickListener { attemptRegister() }
        binding.etConfirmPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptRegister()
                true
            } else {
                false
            }
        }
        binding.btnGoLogin.setOnClickListener {
            if (!navController.popBackStack(R.id.loginFragment, false)) {
                navController.navigate(R.id.action_register_to_login)
            }
        }

        binding.etFullName.doAfterTextChanged { binding.tilFullName.error = null }
        binding.etEmail.doAfterTextChanged { binding.tilEmail.error = null }
        binding.etPhone.doAfterTextChanged { binding.tilPhone.error = null }
        binding.etPassword.doAfterTextChanged { binding.tilPassword.error = null }
        binding.etConfirmPassword.doAfterTextChanged { binding.tilConfirmPassword.error = null }

        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            binding.btnRegister.isEnabled = !loading
            binding.btnRegister.setText(if (loading) R.string.btn_please_wait else R.string.btn_register)
        }

        viewModel.events.observe(viewLifecycleOwner) { event ->
            when (val result = event.getContentIfNotHandled()) {
                is AuthEvent.Success -> navController.navigate(R.id.action_register_to_home)
                is AuthEvent.Error -> {
                    if (result.messageRes == R.string.error_email_in_use) {
                        binding.tilEmail.error = getString(result.messageRes)
                    }
                    Snackbar.make(binding.root, result.messageRes, Snackbar.LENGTH_LONG).show()
                }
                null -> Unit
            }
        }
    }

    private fun attemptRegister() {
        val fullName = binding.etFullName.text?.toString().orEmpty().trim()
        val email = binding.etEmail.text?.toString().orEmpty().trim()
        val phone = binding.etPhone.text?.toString().orEmpty().trim()
        val password = binding.etPassword.text?.toString().orEmpty()
        val confirm = binding.etConfirmPassword.text?.toString().orEmpty()

        val nameError = Validators.validateFullName(fullName)
        val emailError = Validators.validateEmail(email)
        val phoneError = Validators.validatePhone(phone)
        val passwordError = Validators.validateNewPassword(password)
        val confirmError = Validators.validateConfirmPassword(password, confirm)

        binding.tilFullName.error = nameError?.let { getString(it) }
        binding.tilEmail.error = emailError?.let { getString(it) }
        binding.tilPhone.error = phoneError?.let { getString(it) }
        binding.tilPassword.error = passwordError?.let { getString(it) }
        binding.tilConfirmPassword.error = confirmError?.let { getString(it) }

        if (listOf(nameError, emailError, phoneError, passwordError, confirmError).any { it != null }) return

        binding.root.hideKeyboard()
        viewModel.register(fullName, email, password, phone)
    }
}