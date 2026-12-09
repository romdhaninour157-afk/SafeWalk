package com.safewalk.app.repositories

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.safewalk.app.models.UserProfile
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    val currentUser: FirebaseUser?
        get() = auth.currentUser

    val isLoggedIn: Boolean
        get() = auth.currentUser != null

    suspend fun login(email: String, password: String) {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    /**
     * Creates the Firebase account, sets the display name and creates users/{uid} in Firestore.
     * If the profile cannot be saved, the new account is deleted (no account without profile).
     */
    suspend fun register(fullName: String, email: String, password: String, phone: String) {
        val user = auth.createUserWithEmailAndPassword(email.trim(), password).await().user
            ?: throw IllegalStateException("User is null after registration")

        val profile = UserProfile(
            uid = user.uid,
            fullName = fullName.trim(),
            email = email.trim(),
            phone = phone.replace(" ", "")
        )

        try {
            withTimeout(PROFILE_TIMEOUT_MS) {
                val nameChange = UserProfileChangeRequest.Builder()
                    .setDisplayName(profile.fullName)
                    .build()
                user.updateProfile(nameChange).await()

                val data = profile.toMap() + ("createdAt" to FieldValue.serverTimestamp())
                db.collection(USERS_COLLECTION).document(user.uid).set(data).await()
            }
        } catch (e: Throwable) {
            withContext(NonCancellable) {
                runCatching { user.delete().await() }
                auth.signOut()
            }
            if (e is TimeoutCancellationException) {
                throw IOException("Profile creation timed out", e)
            }
            throw e
        }
    }

    suspend fun sendPasswordReset(email: String) {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    fun logout() {
        auth.signOut()
    }

    private companion object {
        const val USERS_COLLECTION = "users"
        const val PROFILE_TIMEOUT_MS = 15_000L
    }
}