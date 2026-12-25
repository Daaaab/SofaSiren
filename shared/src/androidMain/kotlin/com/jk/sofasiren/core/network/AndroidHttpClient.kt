package com.jk.sofasiren.core.network

import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

private const val LOG_TAG = "Ktor"

// The register response carries the device secret, and every request carries a bearer token.
// Both are masked before anything reaches logcat.
private val SECRET_FIELD = Regex("\"authSecret\"\\s*:\\s*\"[^\"]*\"")
private val BEARER_TOKEN = Regex("Bearer\\s+\\S+")

internal fun redactSecrets(message: String): String =
    message
        .replace(SECRET_FIELD, "\"authSecret\":\"<redacted>\"")
        .replace(BEARER_TOKEN, "Bearer <redacted>")

/**
 * Android Ktor client backed by OkHttp, with JSON content negotiation.
 * In debug builds it logs each request and response, including bodies, to logcat (tag "Ktor").
 * Device secrets and bearer tokens are redacted from the log output.
 */
fun createAndroidHttpClient(debug: Boolean): HttpClient = HttpClient(OkHttp) {
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true })
    }
    if (debug) {
        install(Logging) {
            level = LogLevel.BODY
            // Ktor's default logger goes through SLF4J, which has no provider in this app, so it drops every line.
            logger = object : Logger {
                override fun log(message: String) {
                    Log.d(LOG_TAG, redactSecrets(message))
                }
            }
        }
    }
}
