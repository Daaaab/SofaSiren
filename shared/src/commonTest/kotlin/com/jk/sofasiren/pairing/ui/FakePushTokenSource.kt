package com.jk.sofasiren.pairing.ui

import com.jk.sofasiren.pairing.domain.PushTokenSource

/** A push token the platform would report. Null simulates a token that is not available yet. */
class FakePushTokenSource(var token: String? = "fcm_token_test") : PushTokenSource {
    override suspend fun currentToken(): String? = token
}
