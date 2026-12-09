package com.safewalk.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DistanceTrackerTest {

    private val lat = 36.8000
    private val lng = 10.1800

    @Test
    fun firstFixIsAcceptedWithoutDistance() {
        val tracker = DistanceTracker()
        assertTrue(tracker.accept(lat, lng, 10.0, 0L))
        assertEquals(0.0, tracker.totalMeters, 0.001)
    }

    @Test
    fun poorAccuracyIsIgnored() {
        val tracker = DistanceTracker()
        assertFalse(tracker.accept(lat, lng, 80.0, 0L))
        assertFalse(tracker.accept(lat, lng, 0.0, 1_000L))
    }

    @Test
    fun jitterWhileStandingStillAddsNoDistance() {
        val tracker = DistanceTracker()
        tracker.accept(lat, lng, 10.0, 0L)
        // about 1.1 m away
        assertFalse(tracker.accept(lat + 0.00001, lng, 10.0, 5_000L))
        assertEquals(0.0, tracker.totalMeters, 0.001)
    }

    @Test
    fun realMovementIsCounted() {
        val tracker = DistanceTracker()
        tracker.accept(lat, lng, 10.0, 0L)
        // 0.001 degree of latitude is about 111.2 m, in 60 s (walking speed)
        assertTrue(tracker.accept(lat + 0.001, lng, 10.0, 60_000L))
        assertEquals(111.2, tracker.totalMeters, 2.0)
    }

    @Test
    fun impossibleJumpIsIgnored() {
        val tracker = DistanceTracker()
        tracker.accept(lat, lng, 10.0, 0L)
        // about 55 km in 5 s
        assertFalse(tracker.accept(lat + 0.5, lng, 10.0, 5_000L))
        assertEquals(0.0, tracker.totalMeters, 0.001)
    }

    @Test
    fun repeatedJumpsMoveTheReferencePointWithoutAddingDistance() {
        val tracker = DistanceTracker()
        tracker.accept(lat, lng, 10.0, 0L)
        assertFalse(tracker.accept(lat + 0.5, lng, 10.0, 5_000L))
        assertFalse(tracker.accept(lat + 0.5, lng, 10.0, 10_000L))
        assertTrue(tracker.accept(lat + 0.5, lng, 10.0, 15_000L))
        assertEquals(0.0, tracker.totalMeters, 0.001)
    }

    @Test
    fun initialDistanceIsKept() {
        assertEquals(250.0, DistanceTracker(250.0).totalMeters, 0.001)
    }
}