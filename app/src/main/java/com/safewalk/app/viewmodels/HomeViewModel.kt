package com.safewalk.app.viewmodels

import androidx.lifecycle.ViewModel
import com.safewalk.app.repositories.AuthRepository

class HomeViewModel : ViewModel() {

    private val repository = AuthRepository()

    val displayFirstName: String
        get() {
            val user = repository.currentUser
            val name = user?.displayName?.trim().orEmpty()
            val email = user?.email.orEmpty()
            return when {
                name.isNotEmpty() -> name.split(" ").first()
                email.isNotEmpty() -> email.substringBefore("@")
                else -> ""
            }
        }
}