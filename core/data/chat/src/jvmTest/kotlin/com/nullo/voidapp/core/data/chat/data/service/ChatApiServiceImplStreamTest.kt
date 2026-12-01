package com.nullo.voidapp.core.data.chat.data.service

import com.nullo.voidapp.core.data.chat.chatTestJson
import com.nullo.voidapp.core.data.chat.chunk
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatCompletionRequestDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatContentPartDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatMessageDto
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
import kotlinx.coroutines.flow.toList

private data class CapturedRequest(
    val method: HttpMethod,
    val path: String,
    val body: String,
)

private fun sseChunk(content: String): String =
    "data: ${chatTestJson.encodeToString(chunk(content))}\n\n"

private fun sseDone(): String = "data: [DONE]\n\n"

private fun sampleChatRequest(): ChatCompletionRequestDto =
    ChatCompletionRequestDto(model = "test/model", messages = emptyList())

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

val ChatApiServiceImplStreamTest by testSuite {
    testSuite("streamChatCompletion") {

        test("emits chunks in order and stops at [DONE]") {
            withChatApi(
                route = {
                    call.respondTextWriter(ContentType.Text.EventStream) {
                        write(sseChunk(content = "Hello"))
                        write(sseChunk(content = " world"))
                        write(sseDone())
                        write(sseChunk(content = "after"))
                        flush()
                    }
                }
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
                    call.respondTextWriter(ContentType.Text.EventStream) {
                        write(sseChunk(content = "ok"))
                        write(sseDone())
                        flush()
                    }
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
                route = {
                    call.respondTextWriter(ContentType.Text.EventStream) {
                        write(": OPENROUTER PROCESSING\n\n")
                        write(sseChunk(content = "a"))
                        write(sseDone())
                        flush()
                    }
                }
            ) { api ->
                api.streamContents() shouldBe listOf("a")
            }
        }

        test("emits all chunks when the stream ends without [DONE]") {
            withChatApi(
                route = {
                    call.respondTextWriter(ContentType.Text.EventStream) {
                        write(sseChunk(content = "Hello"))
                        write(sseChunk(content = " world"))
                        flush()
                    }
                }
            ) { api ->
                api.streamContents() shouldBe listOf("Hello", " world")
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
                route = {
                    call.respondTextWriter(ContentType.Text.EventStream) {
                        write("data: not json\n\n")
                        write(sseDone())
                        flush()
                    }
                }
            ) { api ->
                val caught = shouldThrow<NetworkException> {
                    api.streamContents()
                }

                caught.rawMessage.shouldBeNull()
            }
        }
    }
}
