package com.safewalk.app.utils

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.io.IOException

private const val FIRESTORE_TIMEOUT_MS = 15_000L

/**
 * Firestore calls can wait forever when the phone is offline.
 * This turns a long wait into an IOException so the UI can show a network error.
 * (A write that timed out may still be sent later when the connection returns.)
 */
suspend fun <T> withFirestoreTimeout(block: suspend () -> T): T =
    try {
        withTimeout(FIRESTORE_TIMEOUT_MS) { block() }
    } catch (e: TimeoutCancellationException) {
        throw IOException("Firestore request timed out", e)
    }