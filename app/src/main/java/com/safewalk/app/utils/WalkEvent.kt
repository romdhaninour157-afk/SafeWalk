package com.safewalk.app.utils

import androidx.annotation.StringRes

sealed class WalkEvent {
    object Started : WalkEvent()
    object Ended : WalkEvent()
    data class Error(@StringRes val messageRes: Int) : WalkEvent()
}