package com.safewalk.app.utils

import kotlin.math.abs
import kotlin.math.sqrt

enum class DetectionSensitivity(
    val level: Int,
    val impactThreshold: Float,
    val strongImpactThreshold: Float
) {
    LOW(1, 30f, 40f),
    MEDIUM(2, 25f, 35f),
    HIGH(3, 20f, 28f);

    companion object {
        /** 0 (off) and unknown values return null. */
        fun fromLevel(level: Int): DetectionSensitivity? = values().firstOrNull { it.level == level }
    }
}

data class FallCandidate(val peakMagnitude: Float, val hadFreeFall: Boolean)

/**
 * Detects a possible fall: impact, then inactivity.
 *  1. IMPACT: magnitude >= impactThreshold AND (free fall just before OR magnitude >= strongImpactThreshold)
 *  2. SETTLE: the next 1.5 s are ignored (bounces)
 *  3. INACTIVITY: for 5 s the magnitude must stay close to gravity. Any movement cancels the candidate.
 *  4. COOLDOWN: after a candidate is reported, nothing is reported for 60 s.
 * A single reading never produces a candidate.
 * Times are in milliseconds, magnitudes in m/s^2 (the accelerometer includes gravity).
 */
class MovementDetector(var sensitivity: DetectionSensitivity = DetectionSensitivity.MEDIUM) {

    private enum class State { IDLE, POST_IMPACT, COOLDOWN }

    private var state = State.IDLE
    private var lastSampleMs = NO_TIME
    private var freeFallStartMs = NO_TIME
    private var lastFreeFallEndMs = NEVER
    private var impactMs = 0L
    private var impactPeak = 0f
    private var impactHadFreeFall = false
    private var cooldownUntilMs = 0L

    fun reset() {
        state = State.IDLE
        lastSampleMs = NO_TIME
        clearPattern()
    }

    /** Feed every accelerometer sample. Returns a candidate only when the whole pattern was confirmed. */
    fun onSample(timeMs: Long, x: Float, y: Float, z: Float): FallCandidate? {
        val magnitude = sqrt(x * x + y * y + z * z)

        // A long hole in the data (sensor paused) invalidates a pending candidate
        if (lastSampleMs != NO_TIME && timeMs - lastSampleMs > MAX_GAP_MS && state != State.COOLDOWN) {
            state = State.IDLE
            clearPattern()
        }
        lastSampleMs = timeMs

        return when (state) {
            State.IDLE -> {
                trackFreeFall(timeMs, magnitude)
                detectImpact(timeMs, magnitude)
                null
            }
            State.POST_IMPACT -> evaluatePostImpact(timeMs, magnitude)
            State.COOLDOWN -> {
                if (timeMs >= cooldownUntilMs) state = State.IDLE
                null
            }
        }
    }

    private fun clearPattern() {
        freeFallStartMs = NO_TIME
        lastFreeFallEndMs = NEVER
    }

    private fun trackFreeFall(timeMs: Long, magnitude: Float) {
        if (magnitude < FREE_FALL_MAGNITUDE) {
            if (freeFallStartMs == NO_TIME) freeFallStartMs = timeMs
        } else {
            if (freeFallStartMs != NO_TIME && timeMs - freeFallStartMs >= FREE_FALL_MIN_MS) {
                lastFreeFallEndMs = timeMs
            }
            freeFallStartMs = NO_TIME
        }
    }

    private fun detectImpact(timeMs: Long, magnitude: Float) {
        if (magnitude < sensitivity.impactThreshold) return
        val freeFall = timeMs - lastFreeFallEndMs <= FREE_FALL_WINDOW_MS
        if (freeFall || magnitude >= sensitivity.strongImpactThreshold) {
            state = State.POST_IMPACT
            impactMs = timeMs
            impactPeak = magnitude
            impactHadFreeFall = freeFall
        }
    }

    private fun evaluatePostImpact(timeMs: Long, magnitude: Float): FallCandidate? {
        val sinceImpact = timeMs - impactMs
        if (sinceImpact < SETTLE_MS) {
            if (magnitude > impactPeak) impactPeak = magnitude
            return null
        }
        if (abs(magnitude - GRAVITY) > MOVEMENT_DEVIATION) {
            // The phone (and probably the person) moves again: not a fall followed by inactivity
            state = State.IDLE
            clearPattern()
            return null
        }
        if (sinceImpact >= SETTLE_MS + INACTIVITY_MS) {
            state = State.COOLDOWN
            cooldownUntilMs = timeMs + COOLDOWN_MS
            return FallCandidate(impactPeak, impactHadFreeFall)
        }
        return null
    }

    private companion object {
        const val GRAVITY = 9.81f
        const val FREE_FALL_MAGNITUDE = 4f
        const val FREE_FALL_MIN_MS = 60L
        const val FREE_FALL_WINDOW_MS = 1_000L
        const val SETTLE_MS = 1_500L
        const val INACTIVITY_MS = 5_000L
        const val MOVEMENT_DEVIATION = 2.5f
        const val COOLDOWN_MS = 60_000L
        const val MAX_GAP_MS = 2_000L
        const val NO_TIME = -1L
        const val NEVER = Long.MIN_VALUE / 4
    }
}