package com.jk.sofasiren.pairing.domain

/** Supplies this Device's push token from the platform's messaging service. Null when none is available yet. */
interface PushTokenSource {
    suspend fun currentToken(): String?
}
