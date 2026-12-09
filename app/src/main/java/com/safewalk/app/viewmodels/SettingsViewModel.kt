package com.safewalk.app.viewmodels

import androidx.lifecycle.ViewModel
import com.safewalk.app.repositories.AuthRepository

class SettingsViewModel : ViewModel() {

    private val repository = AuthRepository()

    fun logout() {
        repository.logout()
    }
}