package com.jk.sofasiren.pairing.domain

data class DeviceCredentials(val deviceId: String, val authSecret: String) {
    // Keep the secret out of logs and debug output.
    override fun toString(): String = "DeviceCredentials(deviceId=$deviceId)"
}

data class Peer(val id: String, val name: String, val platform: String)

data class PairingCode(val code: String, val expiresInSeconds: Int)

/** The kinds of Signal a Sender can send. The name is what the Worker expects. */
enum class SignalType { FIND, SOS }
