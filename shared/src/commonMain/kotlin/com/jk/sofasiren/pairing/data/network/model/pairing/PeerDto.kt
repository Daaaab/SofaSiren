package com.jk.sofasiren.pairing.data.network.model.pairing

import kotlinx.serialization.Serializable

@Serializable
internal data class PeerDto(val id: String, val name: String, val platform: String)
