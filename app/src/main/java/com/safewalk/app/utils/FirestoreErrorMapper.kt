package com.safewalk.app.utils

import androidx.annotation.StringRes
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.safewalk.app.R
import java.io.IOException

object FirestoreErrorMapper {

    @StringRes
    fun map(error: Throwable): Int = when {
        error is FirebaseNetworkException || error is IOException -> R.string.error_network
        error is FirebaseFirestoreException -> when (error.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> R.string.error_network
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            FirebaseFirestoreException.Code.UNAUTHENTICATED -> R.string.error_permission
            else -> R.string.error_generic
        }
        else -> R.string.error_generic
    }
}