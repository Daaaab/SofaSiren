package com.jk.sofasiren.pairing.data.network

import com.jk.sofasiren.pairing.data.network.model.device.PushTokenRequest
import com.jk.sofasiren.pairing.data.network.model.device.RegisterRequest
import com.jk.sofasiren.pairing.data.network.model.device.RegisterResponse
import com.jk.sofasiren.pairing.data.network.model.pairing.ClaimRequest
import com.jk.sofasiren.pairing.data.network.model.pairing.ClaimResponse
import com.jk.sofasiren.pairing.data.network.model.pairing.CreateCodeResponse
import com.jk.sofasiren.pairing.data.network.model.pairing.PairingStatusResponse
import com.jk.sofasiren.pairing.data.network.model.signal.SendSignalRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.put
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Talks to the Worker's /devices, /pairing and /signals endpoints. Platform-neutral: the caller supplies the HttpClient. */
internal class WorkerApi(private val client: HttpClient, private val baseUrl: String) {

    suspend fun registerDevice(name: String): RegisterResponse =
        client.post("$baseUrl/devices/register") {
            contentType(ContentType.Application.Json)
            setBody(RegisterRequest(name = name, platform = "android"))
        }.checked().decoded()

    suspend fun createPairingCode(deviceId: String, authSecret: String): CreateCodeResponse =
        client.post("$baseUrl/pairing/create") {
            authorize(deviceId, authSecret)
        }.checked().decoded()

    suspend fun claimPairingCode(deviceId: String, authSecret: String, code: String): ClaimResponse =
        client.post("$baseUrl/pairing/claim") {
            authorize(deviceId, authSecret)
            contentType(ContentType.Application.Json)
            setBody(ClaimRequest(code = code))
        }.checked().decoded()

    suspend fun getPairing(deviceId: String, authSecret: String): PairingStatusResponse =
        client.get("$baseUrl/pairing") {
            authorize(deviceId, authSecret)
        }.checked().decoded()

    suspend fun unpair(deviceId: String, authSecret: String) {
        client.delete("$baseUrl/pairing") {
            authorize(deviceId, authSecret)
        }.checked()
    }

    /** Saves this Device's push token, so its Peer can send it Signals. Called again whenever the token changes. */
    suspend fun registerPushToken(deviceId: String, authSecret: String, token: String) {
        client.put("$baseUrl/devices/me/push-token") {
            authorize(deviceId, authSecret)
            contentType(ContentType.Application.Json)
            setBody(PushTokenRequest(token = token))
        }.checked()
    }

    /** Sends a Signal to the Peer. A refusal throws [WorkerException] carrying the Worker's own message. */
    suspend fun sendSignal(deviceId: String, authSecret: String, type: String) {
        val response = client.post("$baseUrl/signals/send") {
            authorize(deviceId, authSecret)
            contentType(ContentType.Application.Json)
            setBody(SendSignalRequest(type = type))
        }
        if (!response.status.isSuccess()) throw WorkerException(response.status.value, response.errorText())
    }

    suspend fun deleteDevice(deviceId: String, authSecret: String) {
        client.delete("$baseUrl/devices/me") {
            authorize(deviceId, authSecret)
        }.checked()
    }

    private fun HttpRequestBuilder.authorize(deviceId: String, authSecret: String) {
        header(HttpHeaders.Authorization, "Bearer $deviceId.$authSecret")
    }

    /** Decodes a successful response. A body we cannot read is a service problem, not a connection problem. */
    private suspend inline fun <reified T> HttpResponse.decoded(): T = try {
        body()
    } catch (error: ContentConvertException) {
        throw unreadable(error)
    } catch (error: SerializationException) {
        throw unreadable(error)
    } catch (error: NoTransformationFoundException) {
        throw unreadable(error)
    }

    private fun HttpResponse.unreadable(cause: Exception) =
        WorkerException(status.value, "Unexpected response from the server: ${cause.message}")

    private suspend fun HttpResponse.checked(): HttpResponse {
        if (!status.isSuccess()) throw WorkerException(status.value, "HTTP ${status.value}: ${bodyAsText()}")
        return this
    }

    /** The `error` field of the Worker's JSON error body, or a generic message if there is none. */
    private suspend fun HttpResponse.errorText(): String =
        runCatching { Json.parseToJsonElement(bodyAsText()).jsonObject["error"]?.jsonPrimitive?.content }
            .getOrNull() ?: "HTTP ${status.value}"
}
