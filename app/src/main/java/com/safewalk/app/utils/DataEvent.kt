package com.safewalk.app.utils

import androidx.annotation.StringRes

sealed class DataEvent {
    object Saved : DataEvent()
    object Deleted : DataEvent()
    data class Error(@StringRes val messageRes: Int) : DataEvent()
}