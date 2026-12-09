package com.safewalk.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class MovementDetectorTest {

    private var now = 0L

    private fun feed(d: MovementDetector, ms: Long, x: Float, y: Float, z: Float): FallCandidate? {
        var result: FallCandidate? = null
        val end = now + ms
        while (now < end) {
            val r = d.onSample(now, x, y, z)
            if (r != null && result == null) result = r
            now += 20L
        }
        return result
    }

    private fun still(d: MovementDetector, ms: Long) = feed(d, ms, 0f, 0f, 9.81f)

    private fun spike(d: MovementDetector, z: Float) = feed(d, 20L, 0f, 0f, z)

    private fun walk(d: MovementDetector, ms: Long): FallCandidate? {
        var result: FallCandidate? = null
        val end = now + ms
        var i = 0
        while (now < end) {
            val z = if (i % 2 == 0) 15f else 5f
            val r = d.onSample(now, 0f, 0f, z)
            if (r != null && result == null) result = r
            now += 20L
            i++
        }
        return result
    }

    @Test
    fun restingPhoneNeverTriggers() {
        now = 0L
        assertNull(still(MovementDetector(), 60_000L))
    }

    @Test
    fun walkingNeverTriggers() {
        now = 0L
        assertNull(walk(MovementDetector(), 60_000L))
    }

    @Test
    fun strongImpactThenStillnessTriggers() {
        now = 0L
        val d = MovementDetector(DetectionSensitivity.MEDIUM)
        still(d, 2_000L)
        spike(d, 40f)
        val candidate = still(d, 8_000L)
        assertNotNull(candidate)
        assertEquals(40f, candidate!!.peakMagnitude, 0.01f)
        assertFalse(candidate.hadFreeFall)
    }

    @Test
    fun impactThenMovementDoesNotTrigger() {
        now = 0L
        val d = MovementDetector(DetectionSensitivity.MEDIUM)
        still(d, 1_000L)
        spike(d, 40f)
        assertNull(still(d, 3_000L))
        assertNull(walk(d, 5_000L))
        assertNull(still(d, 20_000L))
    }

    @Test
    fun moderateImpactWithoutFreeFallIsIgnored() {
        now = 0L
        val d = MovementDetector(DetectionSensitivity.MEDIUM)
        still(d, 1_000L)
        spike(d, 26f)
        assertNull(still(d, 10_000L))
    }

    @Test
    fun freeFallThenModerateImpactTriggers() {
        now = 0L
        val d = MovementDetector(DetectionSensitivity.MEDIUM)
        still(d, 1_000L)
        feed(d, 100L, 0f, 0f, 1f)
        spike(d, 26f)
        val candidate = still(d, 8_000L)
        assertNotNull(candidate)
        assertTrue(candidate!!.hadFreeFall)
    }

    @Test
    fun briefLowReadingIsNotFreeFall() {
        now = 0L
        val d = MovementDetector(DetectionSensitivity.MEDIUM)
        still(d, 1_000L)
        feed(d, 20L, 0f, 0f, 1f)
        spike(d, 26f)
        assertNull(still(d, 10_000L))
    }

    @Test
    fun cooldownPreventsRepeatedAlerts() {
        now = 0L
        val d = MovementDetector(DetectionSensitivity.MEDIUM)
        still(d, 2_000L)
        spike(d, 40f)
        assertNotNull(still(d, 8_000L))
        // Second event right after: ignored during the 60 s cooldown
        spike(d, 40f)
        assertNull(still(d, 8_000L))
        // After the cooldown a new event is reported again
        still(d, 60_000L)
        spike(d, 40f)
        assertNotNull(still(d, 8_000L))
    }

    @Test
    fun highSensitivityDetectsWhatLowIgnores() {
        now = 0L
        val high = MovementDetector(DetectionSensitivity.HIGH)
        still(high, 1_000L)
        spike(high, 29f)
        assertNotNull(still(high, 8_000L))

        now = 0L
        val low = MovementDetector(DetectionSensitivity.LOW)
        still(low, 1_000L)
        spike(low, 29f)
        assertNull(still(low, 8_000L))
    }

    @Test
    fun longSensorGapResetsPendingCandidate() {
        now = 0L
        val d = MovementDetector(DetectionSensitivity.MEDIUM)
        still(d, 1_000L)
        spike(d, 40f)
        still(d, 1_000L)
        now += 5_000L
        assertNull(still(d, 10_000L))
    }

    @Test
    fun fromLevelMapsSettingsToSensitivity() {
        assertNull(DetectionSensitivity.fromLevel(0))
        assertEquals(DetectionSensitivity.LOW, DetectionSensitivity.fromLevel(1))
        assertEquals(DetectionSensitivity.MEDIUM, DetectionSensitivity.fromLevel(2))
        assertEquals(DetectionSensitivity.HIGH, DetectionSensitivity.fromLevel(3))
    }
}