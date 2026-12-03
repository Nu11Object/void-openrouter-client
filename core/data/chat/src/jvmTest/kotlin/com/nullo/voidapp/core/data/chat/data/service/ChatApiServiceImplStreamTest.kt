package com.nullo.voidapp.core.data.chat.data.service

import com.nullo.voidapp.core.data.chat.chatTestJson
import com.nullo.voidapp.core.data.chat.chunk
import com.nullo.voidapp.core.data.chat.data.dto.chat.ApiErrorDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatCompletionChunkDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatCompletionRequestDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatContentPartDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatDeltaDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatMessageDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatStreamChoiceDto
import com.nullo.voidapp.core.data.chat.errorJson
import com.nullo.voidapp.core.data.chat.statusExceptions
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.sse.SSE
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.call
import io.ktor.server.request.httpMethod
import io.ktor.server.request.receiveText
import io.ktor.server.request.uri
import io.ktor.server.response.respondText
import io.ktor.server.response.respondTextWriter
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.JsonPrimitive

private data class CapturedRequest(
    val method: HttpMethod,
    val path: String,
    val body: String,
)

private fun sseChunk(content: String): String =
    "data: ${chatTestJson.encodeToString(chunk(content))}\n\n"

private fun sseDone(): String = "data: [DONE]\n\n"

private fun sseChunks(contents: List<String>): String =
    contents.joinToString(separator = "", transform = ::sseChunk)

private fun sseError(code: JsonPrimitive): String {
    val chunk = ChatCompletionChunkDto(
        id = "cmpl-1",
        choices = listOf(
            ChatStreamChoiceDto(
                index = 0,
                delta = ChatDeltaDto(content = ""),
                finishReason = "error"
            )
        ),
        error = ApiErrorDto(code = code, message = "api error")
    )
    return "data: ${chatTestJson.encodeToString(chunk)}\n\n"
}

private fun sampleChatRequest(): ChatCompletionRequestDto =
    ChatCompletionRequestDto(model = "test/model", messages = emptyList())

private suspend fun RoutingContext.respondEventStream(vararg events: String) {
    call.respondTextWriter(ContentType.Text.EventStream) {
        events.forEach { write(it) }
        flush()
    }
}

private fun withChatApi(
    route: suspend RoutingContext.() -> Unit,
    block: suspend (ChatApiServiceImpl) -> Unit,
) = testApplication {
    application {
        routing {
            post("/api/v1/chat/completions", route)
        }
    }

    val client = createClient {
        install(ContentNegotiation) {
            json(chatTestJson)
        }
        install(SSE)
        install(DefaultRequest) {
            url("http://localhost/api/v1/")
            contentType(ContentType.Application.Json)
        }
    }

    block(ChatApiServiceImpl(client, chatTestJson))
}

private suspend fun ChatApiService.streamContents(): List<String> =
    streamChatCompletion(sampleChatRequest())
        .toList()
        .mapNotNull { it.choices.firstOrNull()?.delta?.content }

private suspend fun ChatApiService.streamFailure(): Pair<List<String>, Throwable> {
    val received = mutableListOf<String>()
    val failure = shouldThrowAny {
        streamChatCompletion(sampleChatRequest()).collect { chunk ->
            chunk.choices.firstOrNull()?.delta?.content?.let { received += it }
        }
    }
    return received to failure
}

val ChatApiServiceImplStreamTest by testSuite {
    testSuite("streamChatCompletion") {

        test("emits chunks in order and stops at [DONE]") {
            withChatApi(
                route = { respondEventStream(sseChunk("Hello"), sseChunk(" world"), sseDone(), sseChunk("after")) }
            ) { api ->
                api.streamContents() shouldBe listOf("Hello", " world")
            }
        }

        test("sends POST to the chat completions endpoint with the serialized request") {
            val messages = listOf(ChatMessageDto("user", listOf(ChatContentPartDto.Text("hi"))))
            var captured: CapturedRequest? = null
            withChatApi(
                route = {
                    captured = CapturedRequest(
                        method = call.request.httpMethod,
                        path = call.request.uri,
                        body = call.receiveText()
                    )
                    respondEventStream(sseChunk("ok"), sseDone())
                }
            ) { api ->
                api.streamChatCompletion(
                    ChatCompletionRequestDto(model = "test/model", messages = messages)
                ).toList()

                val request = captured.shouldNotBeNull()
                request.method shouldBe HttpMethod.Post
                request.path shouldBe "/api/v1/chat/completions"
                val body = chatTestJson.decodeFromString<ChatCompletionRequestDto>(request.body)
                body.model shouldBe "test/model"
                body.stream shouldBe true
                body.messages shouldBe messages
            }
        }

        test("skips an SSE keep-alive comment line") {
            withChatApi(
                route = { respondEventStream(": OPENROUTER PROCESSING\n\n", sseChunk("a"), sseDone()) }
            ) { api ->
                api.streamContents() shouldBe listOf("a")
            }
        }

        test("emits all chunks when the stream ends without [DONE]") {
            withChatApi(
                route = { respondEventStream(sseChunk("Hello"), sseChunk(" world")) }
            ) { api ->
                api.streamContents() shouldBe listOf("Hello", " world")
            }
        }

        test("a slow collector receives all chunks in order") {
            val contents = (0 until 300).map(Int::toString)
            withChatApi(
                route = { respondEventStream(sseChunks(contents), sseDone()) }
            ) { api ->
                val received = mutableListOf<String>()
                api.streamChatCompletion(sampleChatRequest()).collect { chunk ->
                    delay(1.milliseconds)
                    chunk.choices.firstOrNull()?.delta?.content?.let { received += it }
                }

                received shouldBe contents
            }
        }

        test("an exception thrown by the collector propagates unchanged") {
            withChatApi(
                route = { respondEventStream(sseChunk("first"), sseChunk("second"), sseDone()) }
            ) { api ->
                val failure = IllegalStateException("collector failed")
                val thrown = shouldThrow<IllegalStateException> {
                    api.streamChatCompletion(sampleChatRequest()).collect {
                        throw failure
                    }
                }

                thrown.message shouldBe "collector failed"
            }
        }

        test("stops cleanly when the collector takes only the first chunk") {
            val contents = (0 until 300).map(Int::toString)
            withChatApi(
                route = { respondEventStream(sseChunks(contents), sseDone()) }
            ) { api ->
                val chunk = api.streamChatCompletion(sampleChatRequest()).first()

                chunk.choices.first().delta.content shouldBe "0"
            }
        }

        listOf(
            Triple("429", JsonPrimitive(429), RateLimitedException::class),
            Triple("402", JsonPrimitive(402), InsufficientCreditsException::class),
            Triple("401", JsonPrimitive(401), UnauthorizedException::class),
            Triple("400", JsonPrimitive(400), RequestRejectedException::class),
            Triple("500", JsonPrimitive(500), InternalServerException::class),
            Triple("server_error", JsonPrimitive("server_error"), InternalServerException::class),
            Triple("unmapped 418", JsonPrimitive(418), NetworkException::class)
        ).forEach { (label, code, expectedClass) ->
            test("mid-stream error code $label maps to ${expectedClass.simpleName} after earlier chunks") {
                withChatApi(
                    route = { respondEventStream(sseChunk("partial"), sseError(code)) }
                ) { api ->
                    val (received, failure) = api.streamFailure()

                    received shouldBe listOf("partial")
                    failure::class shouldBe expectedClass
                    failure.shouldBeInstanceOf<ChatApiException>().rawMessage shouldBe "api error"
                }
            }
        }

        test("a mid-stream error chunk after many chunks still delivers all of them") {
            val contents = (0 until 100).map(Int::toString)
            withChatApi(
                route = { respondEventStream(sseChunks(contents), sseError(JsonPrimitive(429))) }
            ) { api ->
                val received = mutableListOf<String>()
                val failure = shouldThrow<RateLimitedException> {
                    api.streamChatCompletion(sampleChatRequest()).collect { chunk ->
                        delay(1.milliseconds)
                        chunk.choices.firstOrNull()?.delta?.content?.let { received += it }
                    }
                }

                received shouldBe contents
                failure.rawMessage shouldBe "api error"
            }
        }

        statusExceptions.forEach { (status, expectedClass) ->
            test(
                "HTTP ${status.value} maps to ${expectedClass.simpleName} with rawMessage from the envelope"
            ) {
                withChatApi(
                    route = {
                        call.respondText(errorJson(status.value), ContentType.Application.Json, status)
                    }
                ) { api ->
                    val caught = shouldThrowAny {
                        api.streamContents()
                    }

                    caught::class shouldBe expectedClass
                    caught.shouldBeInstanceOf<ChatApiException>().rawMessage shouldBe "api error"
                }
            }
        }

        test("an unmapped HTTP status maps to NetworkException") {
            withChatApi(
                route = {
                    call.respondText(
                        errorJson(418, "teapot"),
                        ContentType.Application.Json,
                        HttpStatusCode.fromValue(418)
                    )
                }
            ) { api ->
                val caught = shouldThrow<NetworkException> {
                    api.streamContents()
                }

                caught.rawMessage shouldBe "teapot"
            }
        }

        test("an HTTP error with a non-JSON body is mapped by status and rawMessage is null") {
            withChatApi(
                route = {
                    call.respondText("not json", ContentType.Text.Plain, HttpStatusCode.Unauthorized)
                }
            ) { api ->
                val caught = shouldThrow<UnauthorizedException> {
                    api.streamContents()
                }

                caught.rawMessage.shouldBeNull()
            }
        }

        test("a 200 response with a non-event-stream content type gives NetworkException") {
            withChatApi(
                route = {
                    call.respondText("{}", ContentType.Application.Json)
                }
            ) { api ->
                val caught = shouldThrow<NetworkException> {
                    api.streamContents()
                }

                caught.rawMessage.shouldBeNull()
            }
        }

        test("malformed JSON in a data line gives NetworkException") {
            withChatApi(
                route = { respondEventStream("data: not json\n\n", sseDone()) }
            ) { api ->
                val caught = shouldThrow<NetworkException> {
                    api.streamContents()
                }

                caught.rawMessage.shouldBeNull()
            }
        }
    }
}
