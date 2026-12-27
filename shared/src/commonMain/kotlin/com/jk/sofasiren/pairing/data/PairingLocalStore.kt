package com.jk.sofasiren.pairing.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.jk.sofasiren.core.security.SecretCipher
import com.jk.sofasiren.pairing.domain.DeviceCredentials
import com.jk.sofasiren.pairing.domain.Peer
import kotlinx.coroutines.flow.first

/** Local source of truth for this device's identity and its paired peer. The auth secret is stored encrypted. */
internal class PairingLocalStore(
    private val dataStore: DataStore<Preferences>,
    private val cipher: SecretCipher,
) {
    suspend fun credentials(): DeviceCredentials? {
        val prefs = dataStore.data.first()
        val deviceId = prefs[DEVICE_ID] ?: return null
        val secret = prefs[AUTH_SECRET]?.let(cipher::decrypt) ?: return null
        return DeviceCredentials(deviceId, secret)
    }

    /** A new identity has no pairing yet, so any stored peer is cleared. */
    suspend fun saveCredentials(credentials: DeviceCredentials) {
        dataStore.edit {
            it[DEVICE_ID] = credentials.deviceId
            it[AUTH_SECRET] = cipher.encrypt(credentials.authSecret)
            it.remove(PEER_ID)
            it.remove(PEER_NAME)
            it.remove(PEER_PLATFORM)
        }
    }

    suspend fun peer(): Peer? {
        val prefs = dataStore.data.first()
        return Peer(
            id = prefs[PEER_ID] ?: return null,
            name = prefs[PEER_NAME] ?: return null,
            platform = prefs[PEER_PLATFORM] ?: return null,
        )
    }

    suspend fun savePeer(peer: Peer) {
        dataStore.edit {
            it[PEER_ID] = peer.id
            it[PEER_NAME] = peer.name
            it[PEER_PLATFORM] = peer.platform
        }
    }

    suspend fun clearPeer() {
        dataStore.edit {
            it.remove(PEER_ID)
            it.remove(PEER_NAME)
            it.remove(PEER_PLATFORM)
        }
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
    }

    private companion object {
        val DEVICE_ID = stringPreferencesKey("device_id")
        val AUTH_SECRET = stringPreferencesKey("auth_secret_encrypted")
        val PEER_ID = stringPreferencesKey("peer_id")
        val PEER_NAME = stringPreferencesKey("peer_name")
        val PEER_PLATFORM = stringPreferencesKey("peer_platform")
    }
}
