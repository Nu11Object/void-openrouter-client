package com.nullo.voidapp.core.data.chat.data.repository

import com.nullo.voidapp.core.data.chat.data.service.ChatApiException
import com.nullo.voidapp.core.data.chat.data.service.InsufficientCreditsException
import com.nullo.voidapp.core.data.chat.data.service.InternalServerException
import com.nullo.voidapp.core.data.chat.data.service.NetworkException
import com.nullo.voidapp.core.data.chat.data.service.RateLimitedException
import com.nullo.voidapp.core.data.chat.data.service.RequestRejectedException
import com.nullo.voidapp.core.data.chat.data.service.UnauthorizedException
import com.nullo.voidapp.core.data.chat.domain.AttachmentStorage
import com.nullo.voidapp.core.data.chat.domain.ChatRepository
import com.nullo.voidapp.core.data.chat.domain.ResponseGenerator
import com.nullo.voidapp.core.database.dao.ConversationDao
import com.nullo.voidapp.core.database.dao.MessageDao
import com.nullo.voidapp.core.database.entity.MessageEntity
import com.nullo.voidapp.core.database.entity.MessageType
import com.nullo.voidapp.core.database.mapper.toDomain
import com.nullo.voidapp.core.database.mapper.toPrompt
import com.nullo.voidapp.core.model.ActiveModelRef
import com.nullo.voidapp.core.model.ErrorReason
import com.nullo.voidapp.core.model.ImageAttachment
import com.nullo.voidapp.core.model.Message
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.withContext

internal class ChatRepositoryImpl(
    private val messageDao: MessageDao,
    private val conversationDao: ConversationDao,
    private val responseGenerator: ResponseGenerator,
    private val attachmentStorage: AttachmentStorage,
    private val clock: Clock,
) : ChatRepository {

    override suspend fun sendPrompt(
        conversationId: Long,
        query: String,
        images: List<ImageAttachment>,
        activeModel: ActiveModelRef,
    ) {
        touchConversation(conversationId)
        val now = clock.now().toEpochMilliseconds()

        val startedGeneration = messageDao.startGeneration(
            conversationId = conversationId,
            query = query,
            images = images,
            responseType = activeModel.responseType(),
            modelId = activeModel.id,
            now = now
        )

        val prompt = Message.Prompt(
            id = startedGeneration.promptId,
            query = query,
            images = images,
            createdAt = now
        )
        withInterruptedOnCancellation(startedGeneration.responseId) {
            generateResponse(
                conversationId = conversationId,
                prompt = prompt,
                responseId = startedGeneration.responseId,
                activeModel = activeModel
            )
        }
    }

    override suspend fun regenerateLastResponse(
        conversationId: Long,
        activeModel: ActiveModelRef,
    ) {
        touchConversation(conversationId)
        val prompt = messageDao.getLastPrompt(conversationId)?.toPrompt() ?: return

        val staleImagePaths = messageDao.getImagePathsOfResponses(prompt.id)
        val responseId = messageDao.restartGeneration(
            conversationId = conversationId,
            promptId = prompt.id,
            responseType = activeModel.responseType(),
            modelId = activeModel.id,
            now = clock.now().toEpochMilliseconds()
        )
        withInterruptedOnCancellation(responseId) {
            deleteFiles(staleImagePaths)
            generateResponse(
                conversationId = conversationId,
                prompt = prompt,
                responseId = responseId,
                activeModel = activeModel
            )
        }
    }

    @OptIn(FlowPreview::class)
    private suspend fun generateResponse(
        conversationId: Long,
        prompt: Message.Prompt,
        responseId: Long,
        activeModel: ActiveModelRef,
    ) {
        val history = messageDao
            .getMessagesBefore(conversationId, prompt.id)
            .map { it.toDomain() }

        val latest = MutableStateFlow<Message?>(null)
        responseGenerator.generateResponse(
            history = history,
            prompt = prompt,
            responseMessageId = responseId,
            activeModel = activeModel
        )
            .onEach { latest.value = it }
            .sample(CHECKPOINT_INTERVAL)
            .onCompletion { cause ->
                when (cause) {
                    null -> latest.value?.let { emit(it) }

                    is CancellationException -> withContext(NonCancellable) {
                        (latest.value as? Message.Completion)?.let { persist(it) }
                        messageDao.markInterrupted(responseId)
                    }
                }
            }
            .catch { throwable ->
                (latest.value as? Message.Completion)?.let { persist(it) }
                messageDao.failGeneration(responseId)
                insertErrorMessage(
                    conversationId = conversationId,
                    errorReason = throwable.toErrorReason(),
                    rawMessage = (throwable as? ChatApiException)?.rawMessage,
                    promptId = prompt.id
                )
            }
            .collect { msg ->
                when (msg) {
                    is Message.Completion -> persist(msg)

                    is Message.Images -> messageDao.completeImageGeneration(msg.id, msg.images)

                    is Message.ImageLoading,
                    is Message.Interrupted,
                    is Message.Prompt,
                    is Message.Error,
                    -> return@collect
                }
            }
    }

    override suspend fun dismissError(messageId: Long) {
        messageDao.deleteErrorMessage(messageId)
    }

    private suspend fun withInterruptedOnCancellation(
        responseId: Long,
        block: suspend () -> Unit,
    ) {
        try {
            block()
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                messageDao.markInterrupted(responseId)
            }
            throw e
        }
    }

    private suspend fun persist(message: Message.Completion) {
        val text = message.text.ifBlank { null }
        messageDao.updateContent(
            messageId = message.id,
            text = text,
            searchText = text?.lowercase(),
            reasoning = message.reasoning,
            isGenerating = message.isStreaming
        )
    }

    private fun Throwable.toErrorReason(): ErrorReason = when (this) {
        is NetworkException -> ErrorReason.NETWORK
        is InternalServerException -> ErrorReason.SERVER_INTERNAL
        is RequestRejectedException -> ErrorReason.REQUEST_REJECTED
        is InsufficientCreditsException -> ErrorReason.INSUFFICIENT_CREDITS
        is RateLimitedException -> ErrorReason.RATE_LIMITED
        is UnauthorizedException -> ErrorReason.UNAUTHORIZED
        else -> ErrorReason.UNEXPECTED
    }

    private suspend fun insertErrorMessage(
        conversationId: Long,
        errorReason: ErrorReason,
        rawMessage: String?,
        promptId: Long,
    ) {
        messageDao.insert(
            MessageEntity(
                conversationId = conversationId,
                messageType = MessageType.ERROR,
                errorReason = errorReason.name,
                errorRawMessage = rawMessage,
                promptId = promptId
            )
        )
    }

    private suspend fun touchConversation(conversationId: Long) {
        conversationDao.touch(
            conversationId = conversationId,
            updatedAt = clock.now().toEpochMilliseconds()
        )
    }

    private fun ActiveModelRef.responseType(): MessageType = when (this) {
        is ActiveModelRef.Chat -> MessageType.COMPLETION
        is ActiveModelRef.Image -> MessageType.IMAGES
    }

    private suspend fun deleteFiles(paths: List<String>) {
        paths.forEach { path ->
            try {
                attachmentStorage.delete(path)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
    }

    companion object {

        private val CHECKPOINT_INTERVAL = 300.milliseconds
    }
}
