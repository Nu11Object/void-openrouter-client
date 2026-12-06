package com.nullo.voidapp.core.data.chat.data

import com.nullo.voidapp.core.data.chat.chunk
import com.nullo.voidapp.core.data.chat.completion
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatContentPartDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatMessageDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ImageUrlDto
import com.nullo.voidapp.core.data.chat.data.service.NetworkException
import com.nullo.voidapp.core.data.chat.data.service.RequestRejectedException
import com.nullo.voidapp.core.data.chat.domain.ResponseGenerator
import com.nullo.voidapp.core.data.chat.imageResponse
import com.nullo.voidapp.core.data.chat.prompt
import com.nullo.voidapp.core.fakes.FakeAttachmentStorage
import com.nullo.voidapp.core.fakes.FakeSessionRepository
import com.nullo.voidapp.core.model.ActiveModelRef
import com.nullo.voidapp.core.model.ImageAttachment
import com.nullo.voidapp.core.model.Message
import com.nullo.voidapp.core.model.chatmodel.TuningParameter
import com.nullo.voidapp.core.model.imagemodel.ImageParameter
import com.nullo.voidapp.core.model.imagemodel.ImageParameterValue
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList

private class ResponseGeneratorEnv {
    val chatApi = FakeChatApiService()
    val imageEncoder = FakeImageEncoder()
    val attachmentStorage = FakeAttachmentStorage()
    val sessionRepository = FakeSessionRepository()
    val generator: ResponseGenerator = ResponseGeneratorImpl(
        chatApiService = chatApi,
        sessionRepository = sessionRepository,
        imageEncoder = imageEncoder,
        attachmentStorage = attachmentStorage
    )
}

val ResponseGeneratorImplTest by testSuite {
    testFixture { ResponseGeneratorEnv() } asParameterForEach {
        testSuite("chat model") {

            test("builds the request from session settings, history and prompt") { env ->
                env.sessionRepository.setChatTuningParameters(
                    mapOf(
                        TuningParameter.TEMPERATURE to 0.8,
                        TuningParameter.TOP_P to 0.95
                    )
                )
                env.sessionRepository.setThinkingEnabled(true)
                env.sessionRepository.setWebSearchEnabled(true)
                env.chatApi.chatCompletionFlow = flow {
                    emit(chunk(content = "Hello"))
                }

                env.generator.generateResponse(
                    history = listOf(
                        prompt(id = 1, query = "history"),
                        completion(id = 2, text = "answer")
                    ),
                    prompt = prompt(
                        id = 3,
                        query = "prompt",
                        images = listOf(ImageAttachment("img.png", "image/png"))
                    ),
                    responseMessageId = 10,
                    activeModel = ActiveModelRef.Chat("test/chat-model")
                ).collect()

                val request = env.chatApi.chatCompletionRequests.single()
                request.model shouldBe "test/chat-model"
                request.temperature shouldBe 0.8
                request.topP shouldBe 0.95
                request.reasoning?.enabled shouldBe true
                request.plugins?.map { it.id } shouldBe listOf("web")
                request.messages shouldBe listOf(
                    ChatMessageDto("user", listOf(ChatContentPartDto.Text("history"))),
                    ChatMessageDto("assistant", listOf(ChatContentPartDto.Text("answer"))),
                    ChatMessageDto(
                        "user",
                        listOf(
                            ChatContentPartDto.Text("prompt"),
                            ChatContentPartDto.ImageUrl(ImageUrlDto("data:image/png;base64,fake-img.png"))
                        )
                    )
                )
                env.imageEncoder.calls shouldBe listOf("img.png" to "image/png")
            }

            test("streams completion snapshots from the chat api") { env ->
                env.chatApi.chatCompletionFlow = flow {
                    emit(chunk(content = "Hello"))
                    emit(chunk(content = " world"))
                }

                val messages = env.generator.generateResponse(
                    history = emptyList(),
                    prompt = prompt(),
                    responseMessageId = 10,
                    activeModel = ActiveModelRef.Chat("test/chat-model")
                ).toList()

                messages.last() shouldBe Message.Completion(
                    id = 10,
                    text = "Hello world",
                    isStreaming = false
                )
            }

            test("a service failure propagates unchanged") { env ->
                val failure = RuntimeException("service failed")
                env.chatApi.chatCompletionFlow = flow { throw failure }

                val caught = shouldThrow<RuntimeException> {
                    env.generator.generateResponse(
                        history = emptyList(),
                        prompt = prompt(),
                        responseMessageId = 10,
                        activeModel = ActiveModelRef.Chat("chat-model")
                    ).collect()
                }

                caught shouldBeSameInstanceAs failure
            }
        }

        testSuite("image model") {

            test("builds the request from session parameters and encoded reference images") { env ->
                env.sessionRepository.setImageParameters(
                    mapOf(
                        ImageParameter.N to ImageParameterValue.Number(2.0),
                        ImageParameter.QUALITY to ImageParameterValue.Text("hd")
                    )
                )
                env.chatApi.imageGenerationResponse = imageResponse()

                env.generator.generateResponse(
                    history = emptyList(),
                    prompt = prompt(
                        query = "A cat",
                        images = listOf(
                            ImageAttachment("ref1.png", "image/png"),
                            ImageAttachment("ref2.jpg", "image/jpeg")
                        )
                    ),
                    responseMessageId = 10,
                    activeModel = ActiveModelRef.Image("test/image-model")
                ).collect()

                val request = env.chatApi.imageGenerationRequests.single()
                request.model shouldBe "test/image-model"
                request.prompt shouldBe "A cat"
                request.n shouldBe 2
                request.quality shouldBe "hd"
                request.inputReferences?.map { it.imageUrl.url } shouldBe listOf(
                    "data:image/png;base64,fake-ref1.png",
                    "data:image/jpeg;base64,fake-ref2.jpg"
                )
                env.imageEncoder.calls shouldBe listOf(
                    "ref1.png" to "image/png",
                    "ref2.jpg" to "image/jpeg"
                )
            }

            test("saves generated images and emits Message.Images") { env ->
                env.chatApi.imageGenerationResponse = imageResponse()

                val messages = env.generator.generateResponse(
                    history = emptyList(),
                    prompt = prompt(query = "A cat"),
                    responseMessageId = 10,
                    activeModel = ActiveModelRef.Image("test/image-model")
                ).toList()

                env.attachmentStorage.saveGeneratedCalls.single().first.decodeToString() shouldBe "hello"
                env.attachmentStorage.saveGeneratedCalls.single().second shouldBe "image/png"
                messages shouldBe listOf(
                    Message.Images(
                        id = 10,
                        images = listOf(ImageAttachment("generated-1.png", "image/png"))
                    )
                )
            }

            test("empty response data throws RequestRejectedException and saves nothing") { env ->
                env.chatApi.imageGenerationResponse = imageResponse(emptyList())

                val caught = shouldThrow<RequestRejectedException> {
                    env.generator.generateResponse(
                        history = emptyList(),
                        prompt = prompt(),
                        responseMessageId = 10,
                        activeModel = ActiveModelRef.Image("test/image-model")
                    ).collect()
                }

                caught.message shouldBe "The model returned no images."
                env.attachmentStorage.saveGeneratedCalls.shouldBeEmpty()
            }

            test("a service failure propagates unchanged") { env ->
                val failure = NetworkException("network down")
                env.chatApi.imageGenerationFailure = failure

                val caught = shouldThrow<NetworkException> {
                    env.generator.generateResponse(
                        history = emptyList(),
                        prompt = prompt(),
                        responseMessageId = 10,
                        activeModel = ActiveModelRef.Image("test/image-model")
                    ).collect()
                }

                caught shouldBeSameInstanceAs failure
            }
        }
    }
}
