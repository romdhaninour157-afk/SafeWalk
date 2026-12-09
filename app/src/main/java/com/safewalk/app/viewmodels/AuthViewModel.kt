package com.safewalk.app.viewmodels

import androidx.annotation.StringRes
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.safewalk.app.repositories.AuthRepository
import com.safewalk.app.utils.AuthErrorMapper
import com.safewalk.app.utils.Event
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

sealed class AuthEvent {
    object Success : AuthEvent()
    data class Error(@StringRes val messageRes: Int) : AuthEvent()
}

class AuthViewModel : ViewModel() {

    private val repository = AuthRepository()

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _events = MutableLiveData<Event<AuthEvent>>()
    val events: LiveData<Event<AuthEvent>> = _events

    fun login(email: String, password: String) = execute {
        repository.login(email, password)
    }

    fun register(fullName: String, email: String, password: String, phone: String) = execute {
        repository.register(fullName, email, password, phone)
    }

    // Privacy: never reveal whether an email has an account. An unknown user is treated as success.
    fun sendPasswordReset(email: String) = execute(treatUnknownUserAsSuccess = true) {
        repository.sendPasswordReset(email)
    }

    private fun execute(
        treatUnknownUserAsSuccess: Boolean = false,
        block: suspend () -> Unit
    ) {
        if (_isLoading.value == true) return
        _isLoading.value = true
        viewModelScope.launch {
            try {
                block()
                _events.value = Event(AuthEvent.Success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (treatUnknownUserAsSuccess && e is FirebaseAuthInvalidUserException) {
                    _events.value = Event(AuthEvent.Success)
                } else {
                    _events.value = Event(AuthEvent.Error(AuthErrorMapper.map(e)))
                }
            } finally {
                _isLoading.value = false
            }
        }
    }
}