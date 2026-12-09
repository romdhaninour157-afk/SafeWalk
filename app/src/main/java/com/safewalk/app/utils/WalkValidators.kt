package com.safewalk.app.utils

import androidx.annotation.StringRes
import com.safewalk.app.R

object WalkValidators {

    @StringRes
    fun validateDestination(value: String): Int? = when {
        value.isBlank() -> R.string.error_destination_required
        value.trim().length > 100 -> R.string.error_destination_too_long
        else -> null
    }
}