package com.jk.sofasiren.fcm

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.jk.sofasiren.alert.AlertForegroundService
import com.jk.sofasiren.pairing.domain.PairingRepository
import com.jk.sofasiren.pairing.domain.SignalType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber

/**
 * Receives Signals (data-only FCM messages from the Worker) and token refreshes.
 * A Signal starts the [AlertForegroundService]; the Worker's message is high priority, so this works in the background.
 */
class SofaSirenMessagingService : FirebaseMessagingService(), KoinComponent {

    private val repository: PairingRepository by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        Timber.d("FCM service created")
    }

    override fun onNewToken(token: String) {
        Timber.i("FCM: token refreshed: %s", token)
        scope.launch {
            val credentials = repository.savedCredentials()
            if (credentials == null) {
                Timber.w("FCM: new token not saved, this device is not registered yet")
                return@launch
            }
            try {
                repository.registerPushToken(credentials, token)
                Timber.i("FCM: refreshed token saved on the service")
            } catch (error: Exception) {
                // Offline or a service error. The app syncs the token again on its next resume.
                Timber.w(error, "FCM: could not save the refreshed token on the service")
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        Timber.i("FCM: message received, keys=%s, sentAt=%s", data.keys, message.sentTime)
        val typeName = data["type"]
        val type = typeName?.let { name -> SignalType.entries.firstOrNull { it.name == name } }
        if (type == null) {
            Timber.w("FCM: ignored message with unknown type: %s", typeName)
            return
        }
        Timber.i(
            "FCM: %s Signal from %s (%s). Starting alert",
            type,
            data["sender_name"].orEmpty(),
            data["sender_id"].orEmpty(),
        )
        AlertForegroundService.start(this, type, data["sender_name"].orEmpty())
    }

    override fun onDeletedMessages() {
        Timber.w("FCM: server dropped pending messages (device was offline too long)")
    }

    override fun onDestroy() {
        Timber.d("FCM service destroyed")
        scope.cancel()
        super.onDestroy()
    }
}
