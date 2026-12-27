package com.jk.sofasiren.pairing.data

import com.jk.sofasiren.pairing.data.network.WorkerApi
import com.jk.sofasiren.pairing.data.network.WorkerException
import com.jk.sofasiren.pairing.domain.DeviceCredentials
import com.jk.sofasiren.pairing.domain.PairingCode
import com.jk.sofasiren.pairing.domain.PairingRepository
import com.jk.sofasiren.pairing.domain.PairingResult
import com.jk.sofasiren.pairing.domain.Peer

internal class PairingRepositoryImpl(
    private val api: WorkerApi,
    private val store: PairingLocalStore,
) : PairingRepository {

    override suspend fun savedCredentials(): DeviceCredentials? = store.credentials()

    override suspend fun savedPeer(): Peer? = store.peer()

    override suspend fun registerDevice(name: String): DeviceCredentials {
        val response = api.registerDevice(name)
        return DeviceCredentials(response.deviceId, response.authSecret).also { store.saveCredentials(it) }
    }

    override suspend fun createPairingCode(credentials: DeviceCredentials): PairingCode =
        api.createPairingCode(credentials.deviceId, credentials.authSecret)
            .let { PairingCode(it.code, it.expiresIn) }

    override suspend fun claimPairingCode(credentials: DeviceCredentials, code: String): PairingResult {
        val response = api.claimPairingCode(credentials.deviceId, credentials.authSecret, code)
        val peer = response.peer?.let { Peer(it.id, it.name, it.platform) }
        if (response.paired && peer != null) store.savePeer(peer)
        return PairingResult(response.paired, peer)
    }

    override suspend fun clearPairing(credentials: DeviceCredentials) {
        try {
            api.deleteDevice(credentials.deviceId, credentials.authSecret)
        } catch (error: WorkerException) {
            // 401: the backend no longer knows this device, so there is nothing left to delete there.
            if (error.status != HTTP_UNAUTHORIZED) throw error
        }
        store.clear()
    }

    private companion object {
        const val HTTP_UNAUTHORIZED = 401
    }
}
