package com.jk.sofasiren.pairing.data.network.model.pairing

import kotlinx.serialization.Serializable

@Serializable
internal data class PairingStatusResponse(val paired: Boolean, val peer: PeerDto? = null)
