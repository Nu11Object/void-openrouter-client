package com.nullo.voidapp.core.data.chat.data.service

import com.nullo.voidapp.core.data.chat.data.dto.image.ImageGenerationRequestDto
import com.nullo.voidapp.core.data.chat.imageResponse
import com.nullo.voidapp.core.data.chat.sampleImageRequest
import com.nullo.voidapp.core.data.chat.statusExceptions
import com.nullo.voidapp.core.network.createAppJson
import com.nullo.voidapp.core.testing.errorJson
import com.nullo.voidapp.core.testing.respondJson
import com.nullo.voidapp.core.testing.respondPlain
import com.nullo.voidapp.core.testing.testHttpClient
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.io.IOException

private val json = createAppJson()

private class ChatApiEnv {
    var handler: MockRequestHandler = { error("No handler configured") }
    val requests = mutableListOf<HttpRequestData>()
    val client = testHttpClient(json) { request ->
        requests += request
        handler(request)
    }
    val api = ChatApiServiceImpl(client, json)
}

val ChatApiServiceImplTest by testSuite {
    testFixture { ChatApiEnv() } closeWith { client.close() } asParameterForEach {
        testSuite("generateImage") {

            test("parses the response and sends POST to the images endpoint with the serialized body") { env ->
                env.handler = { respondJson(json.encodeToString(imageResponse())) }

                val result = env.api.generateImage(sampleImageRequest())

                val request = env.requests.single()
                request.method shouldBe HttpMethod.Post
                request.url.encodedPath shouldBe "/api/v1/images"
                val bodyText = request.body.toByteArray().decodeToString()
                val body = json.decodeFromString<ImageGenerationRequestDto>(bodyText)
                body.model shouldBe "test/model"
                body.prompt shouldBe "A cat"
                result.data.single().b64Json shouldBe "aGVsbG8="
            }

            statusExceptions.forEach { (status, expectedClass) ->
                test("HTTP ${status.value} maps to ${expectedClass.simpleName} through expectSuccess") { env ->
                    env.handler = { respondJson(errorJson(status.value), status) }

                    val caught = shouldThrowAny {
                        env.api.generateImage(sampleImageRequest())
                    }

                    caught::class shouldBe expectedClass
                    caught.shouldBeInstanceOf<ChatApiException>().rawMessage shouldBe "api error"
                }
            }

            test("an unmapped HTTP status maps to NetworkException") { env ->
                env.handler = { respondJson(errorJson(418, "teapot"), HttpStatusCode.fromValue(418)) }

                val caught = shouldThrow<NetworkException> {
                    env.api.generateImage(sampleImageRequest())
                }

                caught.rawMessage shouldBe "teapot"
            }

            test("a non-JSON body gives rawMessage null") { env ->
                env.handler = { respondPlain("not json", HttpStatusCode.Unauthorized) }

                val caught = shouldThrow<UnauthorizedException> {
                    env.api.generateImage(sampleImageRequest())
                }

                caught.rawMessage.shouldBeNull()
            }

            test("a transport failure gives NetworkException with the IOException as cause") { env ->
                val ioException = IOException("connection lost")
                env.handler = { throw ioException }

                val caught = shouldThrow<NetworkException> {
                    env.api.generateImage(sampleImageRequest())
                }

                val cause = caught.cause.shouldBeInstanceOf<IOException>()
                cause.message shouldBe "connection lost"
            }
        }
    }
}
