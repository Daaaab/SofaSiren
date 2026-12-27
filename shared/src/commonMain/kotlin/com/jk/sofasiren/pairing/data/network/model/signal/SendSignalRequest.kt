package com.jk.sofasiren.pairing.data.network.model.signal

import kotlinx.serialization.Serializable

@Serializable
internal data class SendSignalRequest(val type: String)
