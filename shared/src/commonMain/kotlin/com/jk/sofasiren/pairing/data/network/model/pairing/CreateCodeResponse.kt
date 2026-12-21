package com.jk.sofasiren.pairing.data.network.model.pairing

import kotlinx.serialization.Serializable

@Serializable
internal data class CreateCodeResponse(val code: String, val expiresIn: Int)
