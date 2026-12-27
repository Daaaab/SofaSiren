package com.jk.sofasiren.pairing.ui

import com.jk.sofasiren.pairing.domain.DeviceCredentials
import com.jk.sofasiren.pairing.domain.InvalidPairingCodeException
import com.jk.sofasiren.pairing.domain.PairingCode
import com.jk.sofasiren.pairing.domain.PairingRepository
import com.jk.sofasiren.pairing.domain.Peer
import kotlinx.coroutines.CompletableDeferred

/** In-memory stand-in for the service and the local cache. */
class FakePairingRepository : PairingRepository {
    var savedCredentials: DeviceCredentials? = null
    var savedPeer: Peer? = null

    /** The Peer the service would report. */
    var servicePeer: Peer? = null

    /** The Peer a successful claim returns. Null makes the code invalid. */
    var claimablePeer: Peer? = null

    /** Thrown by every call that needs the service, until cleared. */
    var failure: Exception? = null

    /** While set, [refreshPeer] reads the service's answer straight away but only returns it once this completes. */
    var refreshGate: CompletableDeferred<Unit>? = null

    var codeLifetimeSeconds = 300
    var createdCodes = 0
        private set

    override suspend fun savedCredentials() = savedCredentials

    override suspend fun savedPeer() = savedPeer

    override suspend fun registerDevice(name: String): DeviceCredentials {
        failure?.let { throw it }
        return DeviceCredentials("dev_1", "secret").also {
            savedCredentials = it
            savedPeer = null
        }
    }

    override suspend fun createPairingCode(credentials: DeviceCredentials): PairingCode {
        failure?.let { throw it }
        createdCodes++
        return PairingCode("CODE000$createdCodes", codeLifetimeSeconds)
    }

    override suspend fun claimPairingCode(credentials: DeviceCredentials, code: String): Peer {
        failure?.let { throw it }
        val peer = claimablePeer ?: throw InvalidPairingCodeException()
        savedPeer = peer
        servicePeer = peer
        return peer
    }

    override suspend fun refreshPeer(credentials: DeviceCredentials): Peer? {
        failure?.let { throw it }
        val answer = servicePeer
        refreshGate?.await()
        savedPeer = answer
        return answer
    }

    override suspend fun unpair(credentials: DeviceCredentials) {
        failure?.let { throw it }
        servicePeer = null
        savedPeer = null
    }

    override suspend fun resetDevice(credentials: DeviceCredentials) {
        failure?.let { throw it }
        servicePeer = null
        savedPeer = null
        savedCredentials = null
    }
}
