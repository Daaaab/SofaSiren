package com.jk.sofasiren.pairing.data

import com.jk.sofasiren.pairing.data.network.WorkerApi
import com.jk.sofasiren.pairing.data.network.WorkerException
import com.jk.sofasiren.pairing.data.network.model.pairing.PeerDto
import com.jk.sofasiren.pairing.domain.DeviceCredentials
import com.jk.sofasiren.pairing.domain.DeviceForgottenException
import com.jk.sofasiren.pairing.domain.InvalidPairingCodeException
import com.jk.sofasiren.pairing.domain.PairingCode
import com.jk.sofasiren.pairing.domain.PairingRepository
import com.jk.sofasiren.pairing.domain.Peer
import com.jk.sofasiren.pairing.domain.ServerUnreachableException
import com.jk.sofasiren.pairing.domain.SignalNotSentException
import com.jk.sofasiren.pairing.domain.SignalType
import kotlinx.coroutines.CancellationException

internal class PairingRepositoryImpl(
    private val api: WorkerApi,
    private val store: PairingLocalStore,
) : PairingRepository {

    override suspend fun savedCredentials(): DeviceCredentials? = store.credentials()

    override suspend fun savedPeer(): Peer? = store.peer()

    override suspend fun registerDevice(name: String): DeviceCredentials {
        val response = reachable { api.registerDevice(name) }
        return DeviceCredentials(response.deviceId, response.authSecret).also { store.saveCredentials(it) }
    }

    override suspend fun createPairingCode(credentials: DeviceCredentials): PairingCode {
        val response = authorized { api.createPairingCode(credentials.deviceId, credentials.authSecret) }
        return PairingCode(response.code, response.expiresIn)
    }

    override suspend fun claimPairingCode(credentials: DeviceCredentials, code: String): Peer {
        val response = try {
            authorized { api.claimPairingCode(credentials.deviceId, credentials.authSecret, code) }
        } catch (error: WorkerException) {
            if (error.status == HTTP_BAD_REQUEST) throw InvalidPairingCodeException()
            throw error
        }
        val peer = response.peer?.toPeer() ?: error("The service accepted the code but returned no Peer")
        store.savePeer(peer)
        return peer
    }

    override suspend fun refreshPeer(credentials: DeviceCredentials): Peer? {
        val peer = authorized { api.getPairing(credentials.deviceId, credentials.authSecret) }.peer?.toPeer()
        if (peer != null) store.savePeer(peer) else store.clearPeer()
        return peer
    }

    override suspend fun registerPushToken(credentials: DeviceCredentials, token: String) {
        authorized { api.registerPushToken(credentials.deviceId, credentials.authSecret, token) }
    }

    override suspend fun sendSignal(credentials: DeviceCredentials, type: SignalType) {
        try {
            authorized { api.sendSignal(credentials.deviceId, credentials.authSecret, type.name) }
        } catch (error: WorkerException) {
            throw SignalNotSentException(error.message ?: "Signal not sent")
        }
    }

    override suspend fun unpair(credentials: DeviceCredentials) {
        authorized { api.unpair(credentials.deviceId, credentials.authSecret) }
        store.clearPeer()
    }

    override suspend fun resetDevice(credentials: DeviceCredentials) {
        try {
            reachable { api.deleteDevice(credentials.deviceId, credentials.authSecret) }
        } catch (error: WorkerException) {
            // 401: the service already forgot this Device, so there is nothing left to delete there.
            if (error.status != HTTP_UNAUTHORIZED) throw error
        }
        store.clear()
    }

    /** Runs a service call, turning transport failures into [ServerUnreachableException]. */
    private suspend fun <T> reachable(call: suspend () -> T): T = try {
        call()
    } catch (error: WorkerException) {
        throw error
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        throw ServerUnreachableException(error)
    }

    /** Like [reachable], but a 401 means the service forgot this Device: drop the saved identity. */
    private suspend fun <T> authorized(call: suspend () -> T): T = try {
        reachable(call)
    } catch (error: WorkerException) {
        if (error.status == HTTP_UNAUTHORIZED) {
            store.clear()
            throw DeviceForgottenException()
        }
        throw error
    }

    private fun PeerDto.toPeer() = Peer(id, name, platform)

    private companion object {
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_UNAUTHORIZED = 401
    }
}
