package com.nullo.voidapp.core.data.chat.data.repository

import com.nullo.voidapp.core.data.chat.data.FakeChatApiService
import com.nullo.voidapp.core.data.chat.data.FakeChatStore
import com.nullo.voidapp.core.data.chat.data.FakeClock
import com.nullo.voidapp.core.data.chat.data.FakeConversationDao
import com.nullo.voidapp.core.data.chat.data.FakeImageEncoder
import com.nullo.voidapp.core.data.chat.data.FakeMessageDao
import com.nullo.voidapp.core.data.chat.data.ResponseGeneratorImpl
import com.nullo.voidapp.core.data.chat.data.conversationEntity
import com.nullo.voidapp.core.data.chat.data.imageEntity
import com.nullo.voidapp.core.data.chat.data.messageEntity
import com.nullo.voidapp.core.data.chat.domain.ChatRepository
import com.nullo.voidapp.core.data.chat.domain.ResponseGenerator
import com.nullo.voidapp.core.database.entity.MessageType
import com.nullo.voidapp.core.fakes.FakeAttachmentStorage
import com.nullo.voidapp.core.fakes.FakeSessionRepository
import com.nullo.voidapp.core.model.ActiveModelRef
import com.nullo.voidapp.core.model.ErrorReason
import com.nullo.voidapp.core.model.ImageAttachment
import kotlin.time.Instant

internal val CHAT_MODEL = ActiveModelRef.Chat("test/chat-model")
internal val IMAGE_MODEL = ActiveModelRef.Image("test/image-model")

internal fun promptEntity(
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

internal fun completionEntity(
    id: Long,
    promptId: Long,
    text: String?,
    reasoning: String? = null,
    modelId: String? = "old",
    createdAt: Long = 2000,
    searchText: String? = text?.lowercase(),
    isGenerating: Boolean = false,
) = messageEntity(
    id = id,
    messageType = MessageType.COMPLETION,
    promptId = promptId,
    text = text,
    reasoning = reasoning,
    searchText = searchText,
    isGenerating = isGenerating,
    modelId = modelId,
    createdAt = createdAt
)

internal fun imagesEntity(
    id: Long,
    promptId: Long,
    modelId: String? = "old",
    createdAt: Long = 2000,
    isGenerating: Boolean = false,
) = messageEntity(
    id = id,
    messageType = MessageType.IMAGES,
    promptId = promptId,
    isGenerating = isGenerating,
    modelId = modelId,
    createdAt = createdAt
)

internal fun errorEntity(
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

internal fun interruptedEntity(
    id: Long,
    promptId: Long,
    text: String? = null,
    searchText: String? = text?.lowercase(),
    modelId: String? = "old",
    createdAt: Long = 2000,
) = messageEntity(
    id = id,
    messageType = MessageType.INTERRUPTED,
    promptId = promptId,
    text = text,
    searchText = searchText,
    modelId = modelId,
    createdAt = createdAt
)

internal fun generatedCompletion(
    id: Long,
    promptId: Long,
    text: String?,
    reasoning: String? = null,
    isGenerating: Boolean = false,
) = completionEntity(
    id = id,
    promptId = promptId,
    text = text,
    reasoning = reasoning,
    modelId = "test/chat-model",
    createdAt = 5000,
    isGenerating = isGenerating
)

internal fun generatedImages(
    id: Long,
    promptId: Long,
) = imagesEntity(
    id = id,
    promptId = promptId,
    modelId = "test/image-model",
    createdAt = 5000
)

internal fun generatedInterrupted(
    id: Long,
    promptId: Long,
    text: String? = null,
    modelId: String? = "test/chat-model",
) = interruptedEntity(
    id = id,
    promptId = promptId,
    text = text,
    modelId = modelId,
    createdAt = 5000
)

internal fun sentPrompt(id: Long, text: String) = promptEntity(
    id = id,
    text = text,
    createdAt = 5000,
    searchText = text.lowercase()
)

internal class ChatRepositoryEnv {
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
        val responseId = store.addMessage(imagesEntity(id = 11, promptId = promptId))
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
