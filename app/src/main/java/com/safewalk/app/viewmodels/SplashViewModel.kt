package com.safewalk.app.viewmodels

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safewalk.app.repositories.AuthRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class SplashDestination { WELCOME, HOME }

class SplashViewModel : ViewModel() {

    private val repository = AuthRepository()

    private val _destination = MutableLiveData<SplashDestination>()
    val destination: LiveData<SplashDestination> = _destination

    init {
        viewModelScope.launch {
            delay(SPLASH_DELAY_MS)
            _destination.value = if (repository.isLoggedIn) {
                SplashDestination.HOME
            } else {
                SplashDestination.WELCOME
            }
        }
    }

    private companion object {
        const val SPLASH_DELAY_MS = 1500L
    }
}