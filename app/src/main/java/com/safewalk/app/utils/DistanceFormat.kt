package com.safewalk.app.utils

import java.util.Locale
import kotlin.math.roundToInt

object DistanceFormat {

    /** 350.0 -> "350 m", 1250.0 -> "1.25 km" */
    fun format(meters: Double): String {
        val safe = meters.coerceAtLeast(0.0)
        return if (safe < 1000.0) {
            "${safe.roundToInt()} m"
        } else {
            String.format(Locale.US, "%.2f km", safe / 1000.0)
        }
    }
}