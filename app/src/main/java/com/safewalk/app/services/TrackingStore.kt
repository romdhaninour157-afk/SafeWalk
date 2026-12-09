package com.safewalk.app.services

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import org.osmdroid.util.GeoPoint

data class TrackingSnapshot(
    val journeyId: String? = null,
    val distanceMeters: Double = 0.0,
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    val accuracyMeters: Float? = null,
    val gpsAvailable: Boolean = true,
    val path: List<GeoPoint> = emptyList()
)

/**
 * Live tracking data shared between TrackingService (writer) and the UI (reader).
 * Everything here stays in memory only: the route is never written to disk or to Firestore.
 * All calls must happen on the main thread (the service uses the main looper for location callbacks).
 */
object TrackingStore {

    private const val MAX_PATH_POINTS = 5000

    private val _snapshot = MutableLiveData(TrackingSnapshot())
    val snapshot: LiveData<TrackingSnapshot> = _snapshot

    private val pathPoints = ArrayList<GeoPoint>()

    fun begin(journeyId: String, initialDistanceMeters: Double) {
        pathPoints.clear()
        _snapshot.value = TrackingSnapshot(journeyId = journeyId, distanceMeters = initialDistanceMeters)
    }

    fun update(distanceMeters: Double, lat: Double, lng: Double, accuracyMeters: Float, addToPath: Boolean) {
        val current = _snapshot.value ?: return
        if (current.journeyId == null) return
        if (addToPath) {
            pathPoints.add(GeoPoint(lat, lng))
            if (pathPoints.size > MAX_PATH_POINTS) pathPoints.removeAt(0)
        }
        _snapshot.value = current.copy(
            distanceMeters = distanceMeters,
            lastLat = lat,
            lastLng = lng,
            accuracyMeters = accuracyMeters,
            path = if (addToPath) pathPoints.toList() else current.path
        )
    }

    fun setGpsAvailable(available: Boolean) {
        val current = _snapshot.value ?: return
        if (current.journeyId == null || current.gpsAvailable == available) return
        _snapshot.value = current.copy(gpsAvailable = available)
    }

    fun distanceFor(journeyId: String): Double? {
        val current = _snapshot.value
        return if (current != null && current.journeyId == journeyId) current.distanceMeters else null
    }

    fun reset() {
        pathPoints.clear()
        _snapshot.value = TrackingSnapshot()
    }
}