package com.safewalk.app.repositories

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.safewalk.app.models.UserProfile
import com.safewalk.app.utils.withFirestoreTimeout
import kotlinx.coroutines.tasks.await

class UserRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("Not signed in")

    suspend fun getProfile(): UserProfile = withFirestoreTimeout {
        val user = requireUser()
        val snapshot = db.collection(USERS).document(user.uid).get().await()
        UserProfile(
            uid = user.uid,
            fullName = snapshot.getString("fullName") ?: user.displayName.orEmpty(),
            email = snapshot.getString("email") ?: user.email.orEmpty(),
            phone = snapshot.getString("phone").orEmpty()
        )
    }

    /** Updates only fullName and phone (the only fields allowed by the security rules). */
    suspend fun updateProfile(fullName: String, phone: String): UserProfile = withFirestoreTimeout {
        val user = requireUser()
        val cleanName = fullName.trim()
        val cleanPhone = phone.replace(" ", "")

        db.collection(USERS).document(user.uid)
            .update(mapOf("fullName" to cleanName, "phone" to cleanPhone))
            .await()

        user.updateProfile(
            UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()
        ).await()

        UserProfile(user.uid, cleanName, user.email.orEmpty(), cleanPhone)
    }

    private companion object {
        const val USERS = "users"
    }
}