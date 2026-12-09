package com.safewalk.app.utils

import android.content.Context

/** Movement detection sensitivity stored on the device: 0 = off, 1 = low, 2 = medium, 3 = high. */
object MovementPrefs {

    private const val FILE = "safewalk_settings"
    private const val KEY_SENSITIVITY = "movement_sensitivity"
    const val DEFAULT_LEVEL = 2

    fun getLevel(context: Context): Int =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getInt(KEY_SENSITIVITY, DEFAULT_LEVEL)
            .coerceIn(0, 3)

    fun setLevel(context: Context, level: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SENSITIVITY, level.coerceIn(0, 3))
            .apply()
    }
}