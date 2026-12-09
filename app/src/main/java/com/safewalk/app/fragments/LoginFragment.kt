package com.safewalk.app.fragments

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.safewalk.app.R
import com.safewalk.app.databinding.FragmentLoginBinding
import com.safewalk.app.utils.Validators
import com.safewalk.app.utils.hideKeyboard
import com.safewalk.app.viewmodels.AuthEvent
import com.safewalk.app.viewmodels.AuthViewModel

class LoginFragment : BaseFragment<FragmentLoginBinding>(FragmentLoginBinding::inflate) {

    private val viewModel: AuthViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val navController = findNavController()

        binding.btnLogin.setOnClickListener { attemptLogin() }
        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin()
                true
            } else {
                false
            }
        }
        binding.btnForgot.setOnClickListener {
            navController.navigate(R.id.action_login_to_forgot)
        }
        binding.btnGoRegister.setOnClickListener {
            if (!navController.popBackStack(R.id.registerFragment, false)) {
                navController.navigate(R.id.action_login_to_register)
            }
        }

        binding.etEmail.doAfterTextChanged { binding.tilEmail.error = null }
        binding.etPassword.doAfterTextChanged { binding.tilPassword.error = null }

        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            binding.btnLogin.isEnabled = !loading
            binding.btnLogin.setText(if (loading) R.string.btn_please_wait else R.string.btn_login)
        }

        viewModel.events.observe(viewLifecycleOwner) { event ->
            when (val result = event.getContentIfNotHandled()) {
                is AuthEvent.Success -> navController.navigate(R.id.action_login_to_home)
                is AuthEvent.Error -> Snackbar.make(binding.root, result.messageRes, Snackbar.LENGTH_LONG).show()
                null -> Unit
            }
        }
    }

    private fun attemptLogin() {
        val email = binding.etEmail.text?.toString().orEmpty().trim()
        val password = binding.etPassword.text?.toString().orEmpty()

        val emailError = Validators.validateEmail(email)
        val passwordError = Validators.validateLoginPassword(password)

        binding.tilEmail.error = emailError?.let { getString(it) }
        binding.tilPassword.error = passwordError?.let { getString(it) }
        if (emailError != null || passwordError != null) return

        binding.root.hideKeyboard()
        viewModel.login(email, password)
    }
}