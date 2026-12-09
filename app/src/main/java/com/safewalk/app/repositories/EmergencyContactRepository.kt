package com.safewalk.app.repositories

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.safewalk.app.models.EmergencyContact
import com.safewalk.app.utils.withFirestoreTimeout
import kotlinx.coroutines.tasks.await

/** One emergency contact per user, stored at users/{uid}/emergencyContact/primary. */
class EmergencyContactRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    private fun contactRef(): DocumentReference {
        val uid = auth.currentUser?.uid ?: throw IllegalStateException("Not signed in")
        return db.collection("users").document(uid)
            .collection("emergencyContact").document("primary")
    }

    suspend fun getContact(): EmergencyContact? = withFirestoreTimeout {
        val snapshot = contactRef().get().await()
        if (!snapshot.exists()) {
            null
        } else {
            val name = snapshot.getString("name").orEmpty()
            val phone = snapshot.getString("phone").orEmpty()
            if (name.isBlank() || phone.isBlank()) null else EmergencyContact(name, phone)
        }
    }

    suspend fun saveContact(name: String, phone: String): EmergencyContact = withFirestoreTimeout {
        val contact = EmergencyContact(name.trim(), phone.replace(" ", ""))
        contactRef().set(
            mapOf(
                "name" to contact.name,
                "phone" to contact.phone,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        contact
    }

    suspend fun deleteContact() {
        withFirestoreTimeout {
            contactRef().delete().await()
        }
    }
}