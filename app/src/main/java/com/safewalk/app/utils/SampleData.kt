package com.safewalk.app.utils

import com.safewalk.app.models.JourneyStatus
import com.safewalk.app.models.JourneyUiItem

// Temporary demo data for Phase 3. Replaced by Firestore data in Phase 12.
object SampleData {
    val journeys = listOf(
        JourneyUiItem("Home to University", "Today, 18:40", 18, 1.4, JourneyStatus.COMPLETED),
        JourneyUiItem("Library to Metro station", "Yesterday, 21:15", 12, 0.9, JourneyStatus.COMPLETED),
        JourneyUiItem("Cafe to Home", "Mon, 22:05", 7, 0.5, JourneyStatus.CANCELLED),
        JourneyUiItem("Station to Dormitory", "Sun, 23:30", 25, 2.1, JourneyStatus.EMERGENCY),
        JourneyUiItem("Mall to Home", "Sat, 20:10", 21, 1.8, JourneyStatus.COMPLETED)
    )
}