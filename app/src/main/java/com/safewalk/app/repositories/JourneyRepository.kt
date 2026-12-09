package com.safewalk.app.repositories

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.safewalk.app.models.Journey
import com.safewalk.app.models.JourneyStatuses
import com.safewalk.app.utils.withFirestoreTimeout
import kotlinx.coroutines.tasks.await

/** Journeys are stored at users/{uid}/journeys/{journeyId}. */
class JourneyRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    private fun journeysRef(): CollectionReference {
        val uid = auth.currentUser?.uid ?: throw IllegalStateException("Not signed in")
        return db.collection("users").document(uid).collection("journeys")
    }

    /** Returns the active journey, or null. Single-field query: no composite index needed. */
    suspend fun getActiveJourney(): Journey? = withFirestoreTimeout {
        val snapshot = journeysRef()
            .whereEqualTo("status", JourneyStatuses.ACTIVE)
            .limit(1)
            .get()
            .await()
        snapshot.documents.firstOrNull()?.let { toJourney(it) }
    }

    suspend fun startJourney(destination: String, expectedDurationMin: Int): Journey = withFirestoreTimeout {
        val ref = journeysRef().document()
        val cleanDestination = destination.trim()
        val startTime = Timestamp.now()

        ref.set(
            mapOf(
                "destination" to cleanDestination,
                "expectedDurationMin" to expectedDurationMin,
                "startTime" to startTime,
                "status" to JourneyStatuses.ACTIVE,
                "distanceMeters" to 0
            )
        ).await()

        Journey(
            id = ref.id,
            destination = cleanDestination,
            expectedDurationMin = expectedDurationMin,
            startTimeMillis = startTime.toDate().time,
            status = JourneyStatuses.ACTIVE
        )
    }

    /** Writes the start point once (the security rules refuse a second write). */
    suspend fun saveStartLocation(journeyId: String, latitude: Double, longitude: Double) {
        withFirestoreTimeout {
            journeysRef().document(journeyId)
                .update("startLocation", GeoPoint(latitude, longitude))
                .await()
        }
    }

    suspend fun updateDistance(journeyId: String, distanceMeters: Double) {
        withFirestoreTimeout {
            journeysRef().document(journeyId)
                .update("distanceMeters", distanceMeters.coerceAtLeast(0.0))
                .await()
        }
    }

    suspend fun endJourney(journeyId: String, startTimeMillis: Long, distanceMeters: Double) {
        withFirestoreTimeout {
            val now = System.currentTimeMillis()
            // Round up to whole minutes, at least 1
            val minutes = (((now - startTimeMillis) + 59_999L) / 60_000L)
                .coerceIn(1L, 525_600L)
                .toInt()

            journeysRef().document(journeyId).update(
                mapOf(
                    "status" to JourneyStatuses.COMPLETED,
                    "endTime" to Timestamp.now(),
                    "actualDurationMin" to minutes,
                    "distanceMeters" to distanceMeters.coerceAtLeast(0.0)
                )
            ).await()
        }
    }

    private fun toJourney(doc: DocumentSnapshot): Journey? {
        val destination = doc.getString("destination") ?: return null
        val startTime = doc.getTimestamp("startTime") ?: return null
        val expected = doc.getLong("expectedDurationMin")?.toInt() ?: return null
        val status = doc.getString("status") ?: return null
        return Journey(
            id = doc.id,
            destination = destination,
            expectedDurationMin = expected,
            startTimeMillis = startTime.toDate().time,
            status = status,
            distanceMeters = doc.getDouble("distanceMeters") ?: 0.0,
            hasStartLocation = doc.getGeoPoint("startLocation") != null
        )
    }
}