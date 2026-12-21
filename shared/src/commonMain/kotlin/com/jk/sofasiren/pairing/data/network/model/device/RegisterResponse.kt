package com.jk.sofasiren.pairing.data.network.model.device

import kotlinx.serialization.Serializable

@Serializable
internal data class RegisterResponse(val deviceId: String, val authSecret: String) {
    // Keep the secret out of logs and debug output.
    override fun toString(): String = "RegisterResponse(deviceId=$deviceId)"
}
