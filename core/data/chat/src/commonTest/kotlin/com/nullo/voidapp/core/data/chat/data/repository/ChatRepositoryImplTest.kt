package com.nullo.voidapp.core.data.chat.data.repository

import com.nullo.voidapp.core.data.chat.chunk
import com.nullo.voidapp.core.data.chat.data.FakeChatApiService
import com.nullo.voidapp.core.data.chat.data.FakeChatStore
import com.nullo.voidapp.core.data.chat.data.FakeClock
import com.nullo.voidapp.core.data.chat.data.FakeConversationDao
import com.nullo.voidapp.core.data.chat.data.FakeImageEncoder
import com.nullo.voidapp.core.data.chat.data.FakeMessageDao
import com.nullo.voidapp.core.data.chat.data.ResponseGeneratorImpl
import com.nullo.voidapp.core.data.chat.data.conversationEntity
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatContentPartDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatMessageDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ImageUrlDto
import com.nullo.voidapp.core.data.chat.data.imageEntity
import com.nullo.voidapp.core.data.chat.data.messageEntity
import com.nullo.voidapp.core.data.chat.data.service.InsufficientCreditsException
import com.nullo.voidapp.core.data.chat.data.service.InternalServerException
import com.nullo.voidapp.core.data.chat.data.service.NetworkException
import com.nullo.voidapp.core.data.chat.data.service.RateLimitedException
import com.nullo.voidapp.core.data.chat.data.service.RequestRejectedException
import com.nullo.voidapp.core.data.chat.data.service.UnauthorizedException
import com.nullo.voidapp.core.data.chat.domain.ChatRepository
import com.nullo.voidapp.core.data.chat.domain.ResponseGenerator
import com.nullo.voidapp.core.data.chat.generatedImage
import com.nullo.voidapp.core.data.chat.imageResponse
import com.nullo.voidapp.core.database.entity.MessageType
import com.nullo.voidapp.core.fakes.FakeAttachmentStorage
import com.nullo.voidapp.core.fakes.FakeSessionRepository
import com.nullo.voidapp.core.model.ActiveModelRef
import com.nullo.voidapp.core.model.ErrorReason
import com.nullo.voidapp.core.model.ImageAttachment
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlin.time.Instant
import kotlinx.coroutines.flow.flow

private val CHAT_MODEL = ActiveModelRef.Chat("test/chat-model")
private val IMAGE_MODEL = ActiveModelRef.Image("test/image-model")

private class FailureCase(
    val name: String,
    val createException: () -> Throwable,
    val reason: ErrorReason,
    val rawMessage: String?,
)

private val failureCases = listOf(
    FailureCase(
        "NetworkException",
        { NetworkException("api error", null) },
        ErrorReason.NETWORK,
        "api error"
    ),
    FailureCase(
        "InternalServerException",
        { InternalServerException("api error", null) },
        ErrorReason.SERVER_INTERNAL,
        "api error"
    ),
    FailureCase(
        "RequestRejectedException",
        { RequestRejectedException("api error", null) },
        ErrorReason.REQUEST_REJECTED,
        "api error"
    ),
    FailureCase(
        "InsufficientCreditsException",
        { InsufficientCreditsException("api error", null) },
        ErrorReason.INSUFFICIENT_CREDITS,
        "api error"
    ),
    FailureCase(
        "RateLimitedException",
        { RateLimitedException("api error", null) },
        ErrorReason.RATE_LIMITED,
        "api error"
    ),
    FailureCase(
        "UnauthorizedException",
        { UnauthorizedException("api error", null) },
        ErrorReason.UNAUTHORIZED,
        "api error"
    ),
    FailureCase(
        "RuntimeException",
        { RuntimeException("boom") },
        ErrorReason.UNEXPECTED,
        null
    )
)

private fun promptEntity(
    id: Long,
    text: String,
    conversationId: Long = 1,
    createdAt: Long = 1000,
    searchText: String? = null,
) = messageEntity(
    id = id,
    conversationId = conversationId,
    text = text,
    searchText = searchText,
    createdAt = createdAt
)

private fun completionEntity(
    id: Long,
    promptId: Long,
    text: String?,
    reasoning: String? = null,
    modelId: String? = "old",
    createdAt: Long = 2000,
    searchText: String? = text?.lowercase(),
) = messageEntity(
    id = id,
    messageType = MessageType.COMPLETION,
    promptId = promptId,
    text = text,
    reasoning = reasoning,
    searchText = searchText,
    modelId = modelId,
    createdAt = createdAt
)

private fun imagesEntity(
    id: Long,
    promptId: Long,
    modelId: String? = "test/image-model",
    createdAt: Long = 5000,
) = messageEntity(
    id = id,
    messageType = MessageType.IMAGES,
    promptId = promptId,
    modelId = modelId,
    createdAt = createdAt
)

private fun errorEntity(
    id: Long,
    promptId: Long,
    reason: ErrorReason,
    rawMessage: String?,
) = messageEntity(
    id = id,
    messageType = MessageType.ERROR,
    promptId = promptId,
    errorReason = reason.name,
    errorRawMessage = rawMessage
)

private fun sentPrompt(id: Long, text: String) = promptEntity(
    id = id,
    text = text,
    createdAt = 5000,
    searchText = text.lowercase()
)

private class ChatRepositoryEnv {
    val store = FakeChatStore()
    val conversationDao = FakeConversationDao(store)
    val messageDao = FakeMessageDao(store)
    val attachmentStorage = FakeAttachmentStorage()
    val clock = FakeClock(Instant.fromEpochMilliseconds(5000))
    val chatApi = FakeChatApiService()
    val imageEncoder = FakeImageEncoder()
    val sessionRepository = FakeSessionRepository()
    val generator: ResponseGenerator = ResponseGeneratorImpl(
        chatApiService = chatApi,
        sessionRepository = sessionRepository,
        imageEncoder = imageEncoder,
        attachmentStorage = attachmentStorage
    )
    val repository: ChatRepository = ChatRepositoryImpl(
        messageDao = messageDao,
        conversationDao = conversationDao,
        responseGenerator = generator,
        attachmentStorage = attachmentStorage,
        clock = clock
    )

    fun seedConversation(id: Long = 1, updatedAt: Long = 1000) {
        store.addConversation(conversationEntity(id = id, updatedAt = updatedAt))
    }

    fun seedPromptWithImagesResponse(paths: List<String>) {
        val promptId = store.addMessage(promptEntity(id = 10, text = "Old"))
        val responseId = store.addMessage(
            imagesEntity(id = 11, promptId = promptId, modelId = "old", createdAt = 2000)
        )
        store.addImages(
            paths.mapIndexed { position, path ->
                imageEntity(messageId = responseId, relativePath = path, position = position)
            }
        )
        attachmentStorage.paths += paths
    }

    suspend fun sendChat(query: String, images: List<ImageAttachment> = emptyList()) {
        repository.sendPrompt(
            conversationId = 1,
            query = query,
            images = images,
            activeModel = CHAT_MODEL
        )
    }

    suspend fun sendImage(query: String, images: List<ImageAttachment> = emptyList()) {
        repository.sendPrompt(
            conversationId = 1,
            query = query,
            images = images,
            activeModel = IMAGE_MODEL
        )
    }

    suspend fun regenerateChat() {
        repository.regenerateLastResponse(conversationId = 1, activeModel = CHAT_MODEL)
    }

    suspend fun regenerateImage() {
        repository.regenerateLastResponse(conversationId = 1, activeModel = IMAGE_MODEL)
    }
}

val ChatRepositoryImplTest by testSuite {
    testFixture { ChatRepositoryEnv() } asParameterForEach {

        testSuite("sendPrompt") {
            testSuite("chat model") {
                test("happy path creates prompt and completion with streamed text") { env ->
                    env.seedConversation()
                    env.chatApi.chatCompletionFlow = flow {
                        emit(chunk(content = "Hello"))
                        emit(chunk(content = " world"))
                    }

                    env.sendChat("Hi")

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        completionEntity(
                            id = 2,
                            promptId = 1,
                            text = "Hello world",
                            modelId = "test/chat-model",
                            createdAt = 5000
                        )
                    )
                }

                test("stores prompt images with positions in given order") { env ->
                    env.seedConversation()
                    env.chatApi.chatCompletionFlow = flow { emit(chunk(content = "ok")) }

                    env.sendChat(
                        query = "Hi",
                        images = listOf(
                            ImageAttachment("first.png", "image/png"),
                            ImageAttachment("second.jpg", "image/jpeg")
                        )
                    )

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        completionEntity(
                            id = 2,
                            promptId = 1,
                            text = "ok",
                            modelId = "test/chat-model",
                            createdAt = 5000
                        )
                    )
                    env.store.images.value shouldBe listOf(
                        imageEntity(
                            id = 1,
                            messageId = 1,
                            relativePath = "first.png",
                            position = 0,
                            mimeType = "image/png"
                        ),
                        imageEntity(
                            id = 2,
                            messageId = 1,
                            relativePath = "second.jpg",
                            position = 1,
                            mimeType = "image/jpeg"
                        )
                    )
                }

                test("touches the conversation with clock time") { env ->
                    env.seedConversation()
                    env.chatApi.chatCompletionFlow = flow { emit(chunk(content = "ok")) }

                    env.sendChat("Hi")

                    val conversation = env.store.conversations.value.single { it.id == 1L }
                    conversation.updatedAt shouldBe 5000
                }

                test("history sent to API comes from DB and excludes other conversations") { env ->
                    env.seedConversation()
                    env.seedConversation(id = 2, updatedAt = 2000)
                    env.store.addMessage(promptEntity(id = 10, text = "Old prompt"))
                    env.store.addMessage(completionEntity(id = 11, promptId = 10, text = "Old response"))
                    env.store.addMessage(
                        promptEntity(id = 20, text = "Other conv", conversationId = 2, createdAt = 3000)
                    )
                    env.chatApi.chatCompletionFlow = flow { emit(chunk(content = "ok")) }

                    env.sendChat("New prompt")

                    env.chatApi.chatCompletionRequests.single().messages shouldBe listOf(
                        ChatMessageDto("user", listOf(ChatContentPartDto.Text("Old prompt"))),
                        ChatMessageDto("assistant", listOf(ChatContentPartDto.Text("Old response"))),
                        ChatMessageDto("user", listOf(ChatContentPartDto.Text("New prompt")))
                    )
                }

                test("stores response with only reasoning and no text") { env ->
                    env.seedConversation()
                    env.chatApi.chatCompletionFlow = flow {
                        emit(chunk(content = null, reasoning = "Thinking..."))
                    }

                    env.sendChat("Hi")

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        completionEntity(
                            id = 2,
                            promptId = 1,
                            text = null,
                            reasoning = "Thinking...",
                            modelId = "test/chat-model",
                            createdAt = 5000
                        )
                    )
                }

                test("blank or whitespace response text stored as null text and null searchText") { env ->
                    env.seedConversation()
                    env.chatApi.chatCompletionFlow = flow {
                        emit(chunk(content = "   "))
                    }

                    env.sendChat("Hi")

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        completionEntity(
                            id = 2,
                            promptId = 1,
                            text = null,
                            modelId = "test/chat-model",
                            createdAt = 5000
                        )
                    )
                }
            }

            testSuite("image model") {
                test("success stores IMAGES response with generated images and saves files") { env ->
                    env.seedConversation()
                    env.chatApi.imageGenerationResponse = imageResponse(
                        listOf(generatedImage("aGVsbG8=", "image/png"), generatedImage("d29ybGQ=", "image/jpeg"))
                    )

                    env.sendImage("A cat")

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "A cat"),
                        imagesEntity(id = 2, promptId = 1)
                    )
                    env.store.images.value shouldBe listOf(
                        imageEntity(
                            id = 1,
                            messageId = 2,
                            relativePath = "generated-1.png",
                            position = 0,
                            mimeType = "image/png"
                        ),
                        imageEntity(
                            id = 2,
                            messageId = 2,
                            relativePath = "generated-2.png",
                            position = 1,
                            mimeType = "image/jpeg"
                        )
                    )
                    env.attachmentStorage.saveGeneratedCalls.map { (bytes, mimeType) ->
                        bytes.decodeToString() to mimeType
                    } shouldBe listOf(
                        "hello" to "image/png",
                        "world" to "image/jpeg"
                    )
                    env.attachmentStorage.deleteCalls shouldBe emptyList()
                }

                test("API failure removes IMAGES placeholder and stores ERROR row") { env ->
                    env.seedConversation()
                    env.chatApi.imageGenerationFailure = NetworkException("api error", null)

                    env.sendImage("A cat")

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "A cat"),
                        errorEntity(id = 3, promptId = 1, reason = ErrorReason.NETWORK, rawMessage = "api error")
                    )
                    env.attachmentStorage.saveGeneratedCalls shouldBe emptyList()
                }
            }

            testSuite("chat model failures") {
                failureCases.forEach { case ->
                    test("failure before any text (${case.name}) leaves [PROMPT, ERROR]") { env ->
                        env.seedConversation()
                        env.chatApi.chatCompletionFlow = flow { throw case.createException() }

                        env.sendChat("Hi")

                        env.store.messages.value shouldBe listOf(
                            sentPrompt(id = 1, text = "Hi"),
                            errorEntity(id = 3, promptId = 1, reason = case.reason, rawMessage = case.rawMessage)
                        )
                    }
                }

                test("failed stream after partial text stays a COMPLETION followed by an ERROR") { env ->
                    env.seedConversation()
                    env.chatApi.chatCompletionFlow = flow {
                        emit(chunk(content = "partial"))
                        throw NetworkException("api error", null)
                    }

                    env.sendChat("Hi")

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        completionEntity(
                            id = 2,
                            promptId = 1,
                            text = "partial",
                            modelId = "test/chat-model",
                            createdAt = 5000
                        ),
                        errorEntity(id = 3, promptId = 1, reason = ErrorReason.NETWORK, rawMessage = "api error")
                    )
                }

                test("persistence failure (updateContentFailure) propagates and no ERROR row is created") { env ->
                    env.seedConversation()
                    env.chatApi.chatCompletionFlow = flow { emit(chunk(content = "Hello")) }
                    env.messageDao.updateContentFailure = IllegalStateException("db failed")

                    val thrown = shouldThrow<IllegalStateException> {
                        env.sendChat("Hi")
                    }

                    thrown.message shouldBe "db failed"
                    env.store.messages.value.filter { it.messageType == MessageType.ERROR } shouldBe emptyList()
                }
            }
        }

        testSuite("regenerateLastResponse") {
            test("no prompt in conversation returns without calling API and leaves messages empty") { env ->
                env.seedConversation()

                env.regenerateChat()

                env.chatApi.chatCompletionRequests shouldBe emptyList()
                env.store.messages.value shouldBe emptyList()
            }

            test("regeneration replaces old responses and keeps the prompt with its images") { env ->
                env.seedConversation()
                val promptId = env.store.addMessage(
                    promptEntity(id = 10, text = "Original query", searchText = "original query")
                )
                env.store.addImages(
                    listOf(imageEntity(messageId = promptId, relativePath = "img1.png", position = 0))
                )
                env.store.addMessage(completionEntity(id = 11, promptId = promptId, text = "old"))
                env.store.addMessage(
                    errorEntity(
                        id = 12,
                        promptId = promptId,
                        reason = ErrorReason.NETWORK,
                        rawMessage = "old error"
                    )
                )
                env.chatApi.chatCompletionFlow = flow { emit(chunk(content = "new")) }

                env.regenerateChat()

                env.store.messages.value shouldBe listOf(
                    promptEntity(id = 10, text = "Original query", searchText = "original query"),
                    completionEntity(
                        id = 13,
                        promptId = promptId,
                        text = "new",
                        modelId = "test/chat-model",
                        createdAt = 5000
                    )
                )
                env.store.images.value shouldBe listOf(
                    imageEntity(id = 1, messageId = 10, relativePath = "img1.png", position = 0)
                )
                env.chatApi.chatCompletionRequests.single().messages shouldBe listOf(
                    ChatMessageDto(
                        role = "user",
                        content = listOf(
                            ChatContentPartDto.Text("Original query"),
                            ChatContentPartDto.ImageUrl(ImageUrlDto("data:image/png;base64,fake-img1.png"))
                        )
                    )
                )
                env.imageEncoder.calls shouldBe listOf("img1.png" to "image/png")
            }

            test("with several prompts only last prompt's responses are replaced") { env ->
                env.seedConversation()
                val prompt1Id = env.store.addMessage(promptEntity(id = 10, text = "Prompt 1"))
                env.store.addMessage(completionEntity(id = 11, promptId = prompt1Id, text = "Response 1"))
                val prompt2Id = env.store.addMessage(promptEntity(id = 12, text = "Prompt 2", createdAt = 3000))
                env.store.addMessage(
                    completionEntity(
                        id = 13,
                        promptId = prompt2Id,
                        text = "Response 2",
                        createdAt = 4000
                    )
                )
                env.chatApi.chatCompletionFlow = flow { emit(chunk(content = "New response 2")) }

                env.regenerateChat()

                env.store.messages.value shouldBe listOf(
                    promptEntity(id = 10, text = "Prompt 1"),
                    completionEntity(id = 11, promptId = 10, text = "Response 1"),
                    promptEntity(id = 12, text = "Prompt 2", createdAt = 3000),
                    completionEntity(
                        id = 14,
                        promptId = 12,
                        text = "New response 2",
                        modelId = "test/chat-model",
                        createdAt = 5000
                    )
                )
                env.chatApi.chatCompletionRequests.single().messages shouldBe listOf(
                    ChatMessageDto("user", listOf(ChatContentPartDto.Text("Prompt 1"))),
                    ChatMessageDto("assistant", listOf(ChatContentPartDto.Text("Response 1"))),
                    ChatMessageDto("user", listOf(ChatContentPartDto.Text("Prompt 2")))
                )
            }

            test("deletes stale image files from attachment storage on regeneration") { env ->
                env.seedConversation()
                env.seedPromptWithImagesResponse(listOf("old1.png", "old2.png"))
                env.chatApi.imageGenerationResponse = imageResponse(listOf(generatedImage("aGVsbG8=", "image/png")))

                env.regenerateImage()

                env.store.messages.value shouldBe listOf(
                    promptEntity(id = 10, text = "Old"),
                    imagesEntity(id = 12, promptId = 10)
                )
                env.store.images.value shouldBe listOf(
                    imageEntity(
                        id = 3,
                        messageId = 12,
                        relativePath = "generated-1.png",
                        position = 0,
                        mimeType = "image/png"
                    )
                )
                env.attachmentStorage.deleteCalls shouldContainExactlyInAnyOrder listOf("old1.png", "old2.png")
                env.attachmentStorage.paths shouldBe emptyList()
            }

            test("failing stale file deletion is ignored and regeneration completes") { env ->
                env.seedConversation()
                env.seedPromptWithImagesResponse(listOf("old1.png"))
                env.attachmentStorage.failingDeletes += "old1.png"
                env.chatApi.imageGenerationResponse = imageResponse(listOf(generatedImage("aGVsbG8=", "image/png")))

                env.regenerateImage()

                env.store.messages.value shouldBe listOf(
                    promptEntity(id = 10, text = "Old"),
                    imagesEntity(id = 12, promptId = 10)
                )
                env.store.images.value shouldBe listOf(
                    imageEntity(
                        id = 2,
                        messageId = 12,
                        relativePath = "generated-1.png",
                        position = 0,
                        mimeType = "image/png"
                    )
                )
                env.attachmentStorage.deleteCalls shouldContainExactlyInAnyOrder listOf("old1.png")
                env.attachmentStorage.paths shouldBe listOf("old1.png")
            }
        }

        testSuite("dismissError") {
            test("removes the given ERROR row and leaves other rows untouched") { env ->
                env.seedConversation()
                val promptId = env.store.addMessage(promptEntity(id = 10, text = "Query"))
                env.store.addMessage(completionEntity(id = 11, promptId = promptId, text = "Response"))
                val errorId = env.store.addMessage(
                    errorEntity(
                        id = 12,
                        promptId = promptId,
                        reason = ErrorReason.NETWORK,
                        rawMessage = "api error"
                    )
                )

                env.repository.dismissError(errorId)

                env.store.messages.value shouldBe listOf(
                    promptEntity(id = 10, text = "Query"),
                    completionEntity(id = 11, promptId = 10, text = "Response")
                )
            }
        }
    }
}
