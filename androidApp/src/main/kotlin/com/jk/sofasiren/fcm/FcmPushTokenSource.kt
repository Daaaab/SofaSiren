package com.jk.sofasiren.fcm

import com.google.firebase.messaging.FirebaseMessaging
import com.jk.sofasiren.pairing.domain.PushTokenSource
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber

/** Reads this app's FCM registration token from Firebase. Null if Firebase cannot give one. */
class FcmPushTokenSource : PushTokenSource {
    override suspend fun currentToken(): String? = suspendCancellableCoroutine { continuation ->
        Timber.d("FCM: requesting registration token")
        // getInstance() throws when Firebase is not configured (for example, a build without google-services.json).
        val messaging = try {
            FirebaseMessaging.getInstance()
        } catch (error: IllegalStateException) {
            Timber.e(error, "FCM: Firebase is not initialised, no token")
            continuation.resume(null)
            return@suspendCancellableCoroutine
        }
        messaging.token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                Timber.i("FCM: registration token ready: %s", task.result)
                continuation.resume(task.result)
            } else {
                Timber.e(task.exception, "FCM: could not get a registration token")
                continuation.resume(null)
            }
        }
    }
}
