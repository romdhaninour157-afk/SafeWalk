package com.safewalk.app.models

enum class JourneyStatus { COMPLETED, CANCELLED, EMERGENCY }

data class JourneyUiItem(
    val destination: String,
    val dateTime: String,
    val durationMin: Int,
    val distanceKm: Double,
    val status: JourneyStatus
)