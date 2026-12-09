package com.safewalk.app.utils

import androidx.annotation.StringRes
import com.safewalk.app.R
import java.util.Calendar

object GreetingHelper {

    @StringRes
    fun greetingRes(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Int =
        when (hourOfDay) {
            in 5..11 -> R.string.greeting_morning
            in 12..17 -> R.string.greeting_afternoon
            else -> R.string.greeting_evening
        }
}