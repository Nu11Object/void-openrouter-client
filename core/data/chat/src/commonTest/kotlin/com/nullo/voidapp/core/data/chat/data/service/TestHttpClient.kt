package com.nullo.voidapp.core.data.chat.data.service

import com.nullo.voidapp.core.data.chat.chatTestJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json

internal fun chatTestHttpClient(handler: MockRequestHandler): HttpClient {
    val engine = MockEngine(MockEngineConfig().apply { addHandler(handler) })
    return HttpClient(engine) {
        install(ContentNegotiation) {
            json(chatTestJson)
        }
        install(DefaultRequest) {
            url("https://openrouter.ai/api/v1/")
            contentType(ContentType.Application.Json)
        }
        install(HttpTimeout)
    }
}

internal fun MockRequestHandleScope.respondJson(
    body: String,
    status: HttpStatusCode = HttpStatusCode.OK,
): HttpResponseData = respond(
    content = body,
    status = status,
    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
)

internal fun MockRequestHandleScope.respondPlain(
    body: String,
    status: HttpStatusCode = HttpStatusCode.OK,
): HttpResponseData = respond(
    content = body,
    status = status,
    headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Plain.toString())
)
