package com.jk.sofasiren.pairing.domain

/**
 * Calls that need the service throw [ServerUnreachableException] when it cannot be reached.
 * Calls made with [DeviceCredentials] throw [DeviceForgottenException] when the service no longer
 * knows the Device; the saved identity is removed first.
 */
interface PairingRepository {
    /** This device's saved identity, or null if it has not registered yet. */
    suspend fun savedCredentials(): DeviceCredentials?

    /** The saved Peer, or null if not paired. This is only a cache; see [refreshPeer]. */
    suspend fun savedPeer(): Peer?

    /** Registers this device and saves the new credentials, replacing any saved identity and Peer. */
    suspend fun registerDevice(name: String): DeviceCredentials

    suspend fun createPairingCode(credentials: DeviceCredentials): PairingCode

    /** Claims a code and saves the new Peer. Throws [InvalidPairingCodeException] if the code is rejected. */
    suspend fun claimPairingCode(credentials: DeviceCredentials, code: String): Peer

    /** Asks the service for the current Peer and updates the saved copy. Null means not paired. */
    suspend fun refreshPeer(credentials: DeviceCredentials): Peer?

    /** Ends the Pairing for both Devices. This Device stays registered. */
    suspend fun unpair(credentials: DeviceCredentials)

    /** Device Reset: the service forgets this Device (ending its Pairing) and all saved data is cleared. */
    suspend fun resetDevice(credentials: DeviceCredentials)
}
