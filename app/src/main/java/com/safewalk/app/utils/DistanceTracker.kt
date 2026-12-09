package com.safewalk.app.utils

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Accumulates walked distance from GPS fixes while filtering noise:
 * - fixes with poor accuracy are ignored
 * - movement smaller than the GPS jitter is ignored (standing still adds no distance)
 * - physically impossible jumps are ignored (after 3 in a row the reference point is moved without adding distance)
 * Pure Kotlin on purpose, so it can be unit tested.
 */
class DistanceTracker(initialMeters: Double = 0.0) {

    var totalMeters: Double = initialMeters.coerceAtLeast(0.0)
        private set

    private var lastLat: Double? = null
    private var lastLng: Double? = null
    private var lastTimeMs: Long = 0L
    private var rejectedStreak = 0

    /** Returns true when the fix became the new reference point (first fix, real movement, or re-anchor). */
    fun accept(lat: Double, lng: Double, accuracyM: Double, timeMs: Long): Boolean {
        if (accuracyM <= 0.0 || accuracyM > MAX_ACCURACY_M) return false

        val previousLat = lastLat
        val previousLng = lastLng
        if (previousLat == null || previousLng == null) {
            anchor(lat, lng, timeMs)
            return true
        }

        val seconds = (timeMs - lastTimeMs) / 1000.0
        if (seconds <= 0.0) return false

        val meters = haversineMeters(previousLat, previousLng, lat, lng)
        if (meters < max(MIN_STEP_M, accuracyM / 2.0)) return false

        if (meters / seconds > MAX_SPEED_MPS) {
            rejectedStreak++
            if (rejectedStreak >= MAX_REJECTED_STREAK) {
                anchor(lat, lng, timeMs)
                return true
            }
            return false
        }

        totalMeters += meters
        anchor(lat, lng, timeMs)
        return true
    }

    private fun anchor(lat: Double, lng: Double, timeMs: Long) {
        lastLat = lat
        lastLng = lng
        lastTimeMs = timeMs
        rejectedStreak = 0
    }

    private fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(a)))
    }

    private companion object {
        const val EARTH_RADIUS_M = 6_371_000.0
        const val MAX_ACCURACY_M = 30.0
        const val MIN_STEP_M = 4.0
        const val MAX_SPEED_MPS = 12.0
        const val MAX_REJECTED_STREAK = 3
    }
}