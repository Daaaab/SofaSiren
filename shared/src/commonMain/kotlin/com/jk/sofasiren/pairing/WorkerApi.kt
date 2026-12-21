package com.jk.sofasiren.pairing

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable

@Serializable
data class DeviceCredentials(val deviceId: String, val authSecret: String) {
    // Keep the secret out of logs and debug output.
    override fun toString(): String = "DeviceCredentials(deviceId=$deviceId)"
}

@Serializable
data class CreateCodeResponse(val code: String, val expiresIn: Int)

@Serializable
data class Peer(val id: String, val name: String, val platform: String)

@Serializable
data class ClaimResponse(val paired: Boolean, val peer: Peer? = null)

@Serializable
private data class RegisterRequest(val name: String, val platform: String)

@Serializable
private data class ClaimRequest(val code: String)

class WorkerException(message: String) : Exception(message)

/** Talks to the Worker's /devices and /pairing endpoints. Platform-neutral: the caller supplies the HttpClient. */
class WorkerApi(private val client: HttpClient, private val baseUrl: String) {

    suspend fun registerDevice(name: String): DeviceCredentials =
        client.post("$baseUrl/devices/register") {
            contentType(ContentType.Application.Json)
            setBody(RegisterRequest(name = name, platform = "android"))
        }.checked().body()

    suspend fun createPairingCode(credentials: DeviceCredentials): CreateCodeResponse =
        client.post("$baseUrl/pairing/create") {
            authorize(credentials)
        }.checked().body()

    suspend fun claimPairingCode(credentials: DeviceCredentials, code: String): ClaimResponse =
        client.post("$baseUrl/pairing/claim") {
            authorize(credentials)
            contentType(ContentType.Application.Json)
            setBody(ClaimRequest(code = code))
        }.checked().body()

    private fun HttpRequestBuilder.authorize(credentials: DeviceCredentials) {
        header(HttpHeaders.Authorization, "Bearer ${credentials.deviceId}.${credentials.authSecret}")
    }

    private suspend fun HttpResponse.checked(): HttpResponse {
        if (!status.isSuccess()) throw WorkerException("HTTP ${status.value}: ${bodyAsText()}")
        return this
    }
}
