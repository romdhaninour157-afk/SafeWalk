package com.safewalk.app.utils

import android.util.Patterns
import androidx.annotation.StringRes
import com.safewalk.app.R

object Validators {

    private val NAME_REGEX = Regex("^[\\p{L}][\\p{L} '\\-]{1,49}$")
    private val PHONE_REGEX = Regex("^\\+?[0-9]{8,15}$")

    @StringRes
    fun validateFullName(value: String): Int? = when {
        value.isBlank() -> R.string.error_name_required
        !NAME_REGEX.matches(value.trim()) -> R.string.error_name_invalid
        else -> null
    }

    @StringRes
    fun validateContactName(value: String): Int? = when {
        value.isBlank() -> R.string.error_contact_name_required
        !NAME_REGEX.matches(value.trim()) -> R.string.error_name_invalid
        else -> null
    }

    @StringRes
    fun validateEmail(value: String): Int? = when {
        value.isBlank() -> R.string.error_email_required
        !Patterns.EMAIL_ADDRESS.matcher(value.trim()).matches() -> R.string.error_email_invalid
        else -> null
    }

    @StringRes
    fun validatePhone(value: String): Int? {
        val cleaned = value.replace(" ", "")
        return when {
            cleaned.isEmpty() -> R.string.error_phone_required
            !PHONE_REGEX.matches(cleaned) -> R.string.error_phone_invalid
            else -> null
        }
    }

    @StringRes
    fun validateContactPhone(value: String): Int? {
        val cleaned = value.replace(" ", "")
        return when {
            cleaned.isEmpty() -> R.string.error_contact_phone_required
            !PHONE_REGEX.matches(cleaned) -> R.string.error_phone_invalid
            else -> null
        }
    }

    @StringRes
    fun validateNewPassword(value: String): Int? = when {
        value.isEmpty() -> R.string.error_password_required
        value.length < 8 -> R.string.error_password_short
        !value.any { it.isLetter() } || !value.any { it.isDigit() } -> R.string.error_password_weak
        else -> null
    }

    @StringRes
    fun validateLoginPassword(value: String): Int? =
        if (value.isEmpty()) R.string.error_password_required else null

    @StringRes
    fun validateConfirmPassword(password: String, confirm: String): Int? = when {
        confirm.isEmpty() -> R.string.error_confirm_required
        password != confirm -> R.string.error_password_mismatch
        else -> null
    }
}