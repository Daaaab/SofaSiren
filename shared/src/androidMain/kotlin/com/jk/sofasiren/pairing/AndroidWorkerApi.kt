package com.jk.sofasiren.pairing

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** Android entry point: builds a WorkerApi backed by OkHttp. The base URL comes from the build variant. */
fun createAndroidWorkerApi(baseUrl: String): WorkerApi {
    val client = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }
    return WorkerApi(client, baseUrl)
}
