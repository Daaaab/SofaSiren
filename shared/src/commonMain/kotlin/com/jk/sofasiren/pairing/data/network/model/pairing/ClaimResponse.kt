package com.jk.sofasiren.pairing.data.network.model.pairing

import kotlinx.serialization.Serializable

@Serializable
internal data class ClaimResponse(val paired: Boolean, val peer: PeerDto? = null)
