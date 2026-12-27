package com.jk.sofasiren.pairing.data.network.model.device

import kotlinx.serialization.Serializable

@Serializable
internal data class PushTokenRequest(val token: String)
