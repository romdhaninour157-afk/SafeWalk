package com.safewalk.app.models

/** A journey as stored in Firestore. (JourneyUiItem and JourneyStatus are the Phase 3 UI classes and stay untouched.) */
data class Journey(
    val id: String,
    val destination: String,
    val expectedDurationMin: Int,
    val startTimeMillis: Long,
    val status: String,
    val distanceMeters: Double = 0.0,
    val hasStartLocation: Boolean = false
)

object JourneyStatuses {
    const val ACTIVE = "ACTIVE"
    const val COMPLETED = "COMPLETED"
    const val CANCELLED = "CANCELLED"
    const val EMERGENCY = "EMERGENCY"
}