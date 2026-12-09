package com.safewalk.app.utils

import androidx.annotation.StringRes
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.safewalk.app.R
import java.io.IOException

/** Converts Firebase exceptions to user-friendly messages (never shows raw technical errors). */
object AuthErrorMapper {

    @StringRes
    fun map(error: Throwable): Int = when (error) {
        is FirebaseNetworkException, is IOException -> R.string.error_network
        is FirebaseAuthUserCollisionException -> R.string.error_email_in_use
        // WeakPassword is a subclass of InvalidCredentials, so it must come first
        is FirebaseAuthWeakPasswordException -> R.string.error_password_weak
        is FirebaseAuthInvalidUserException -> R.string.error_invalid_credentials
        is FirebaseAuthInvalidCredentialsException -> R.string.error_invalid_credentials
        is FirebaseTooManyRequestsException -> R.string.error_too_many_requests
        else -> R.string.error_generic
    }
}