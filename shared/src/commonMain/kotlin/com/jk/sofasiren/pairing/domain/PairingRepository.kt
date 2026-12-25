package com.jk.sofasiren.pairing.domain

interface PairingRepository {
    /** This device's saved identity, or null if it has not registered yet. */
    suspend fun savedCredentials(): DeviceCredentials?

    /** The saved paired phone, or null if not paired. */
    suspend fun savedPeer(): Peer?

    /** Registers this device and saves the new credentials, replacing any saved identity and peer. */
    suspend fun registerDevice(name: String): DeviceCredentials

    suspend fun createPairingCode(credentials: DeviceCredentials): PairingCode

    /** Claims a code. On success the peer is saved. */
    suspend fun claimPairingCode(credentials: DeviceCredentials, code: String): PairingResult

    /**
     * Device Reset: deletes this device on the backend (ending its pairing) and clears all saved
     * data. Local data is only cleared once the backend no longer knows this device.
     */
    suspend fun clearPairing(credentials: DeviceCredentials)
}
