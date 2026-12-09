package com.safewalk.app.repositories

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.safewalk.app.models.SosLocation
import com.safewalk.app.utils.withFirestoreTimeout
import kotlinx.coroutines.tasks.await

/** Emergency events are stored at users/{uid}/emergencies/{eventId}. */
class EmergencyRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    private fun eventsRef(): CollectionReference {
        val uid = auth.currentUser?.uid ?: throw IllegalStateException("Not signed in")
        return db.collection("users").document(uid).collection("emergencies")
    }

    /** Creates the event. trigger is "MANUAL" (SOS screen) or "MOVEMENT" (unanswered movement alert). Returns the new event id. */
    suspend fun createEvent(
        journeyId: String?,
        location: SosLocation?,
        messageOpened: Boolean,
        callOpened: Boolean,
        trigger: String = "MANUAL"
    ): String = withFirestoreTimeout {
        val doc = eventsRef().document()
        val data = mutableMapOf<String, Any>(
            "createdAt" to Timestamp.now(),
            "trigger" to trigger,
            "messageOpened" to messageOpened,
            "callOpened" to callOpened
        )
        if (journeyId != null) data["journeyId"] = journeyId
        if (location != null) {
            data["location"] = GeoPoint(location.latitude, location.longitude)
            location.accuracyMeters?.let { data["accuracyMeters"] = it.toDouble() }
        }
        doc.set(data).await()
        doc.id
    }

    suspend fun markMessageOpened(eventId: String) {
        withFirestoreTimeout {
            eventsRef().document(eventId).update("messageOpened", true).await()
        }
    }

    suspend fun markCallOpened(eventId: String) {
        withFirestoreTimeout {
            eventsRef().document(eventId).update("callOpened", true).await()
        }
    }
}