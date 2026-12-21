package com.jk.sofasiren.pairing.data.network.model.device

import kotlinx.serialization.Serializable

@Serializable
internal data class RegisterRequest(val name: String, val platform: String)
