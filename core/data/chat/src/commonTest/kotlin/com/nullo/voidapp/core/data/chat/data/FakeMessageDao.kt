package com.nullo.voidapp.core.data.chat.data

import com.nullo.voidapp.core.database.dao.MessageDao
import com.nullo.voidapp.core.database.entity.MessageEntity
import com.nullo.voidapp.core.database.entity.MessageImageEntity
import com.nullo.voidapp.core.database.entity.MessageType
import com.nullo.voidapp.core.database.entity.MessageWithImages
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

internal data class UpdateContentCall(
    val messageId: Long,
    val text: String?,
    val reasoning: String?,
    val isGenerating: Boolean,
)

internal class FakeMessageDao(private val store: FakeChatStore) : MessageDao {

    val updateContentCalls = mutableListOf<UpdateContentCall>()
    val findConversationIdsByTextQueries = mutableListOf<String>()
    var findConversationIdsByTextResult: List<Long> = emptyList()
    var closeInterruptedGenerationsFailure: Throwable? = null
    var clearAllFailure: Throwable? = null
    var updateContentFailure: Throwable? = null
    var getMessagesBeforeGate: CompletableDeferred<Unit>? = null

    override suspend fun insert(message: MessageEntity): Long = store.addMessage(message)

    override suspend fun insertImages(images: List<MessageImageEntity>): Unit = store.addImages(images)

    override fun observeByConversation(conversationId: Long): Flow<List<MessageWithImages>> =
        combine(store.messages, store.images) { messages, images ->
            messages
                .filter { it.conversationId == conversationId }
                .map { message ->
                    MessageWithImages(
                        message = message,
                        images = images.filter { it.messageId == message.id }
                    )
                }
        }

    override suspend fun getMessagesBefore(
        conversationId: Long,
        messageId: Long,
    ): List<MessageWithImages> {
        getMessagesBeforeGate?.await()
        val messages = store.messages.value
            .filter { it.conversationId == conversationId && it.id < messageId }
            .sortedBy { it.id }
        val images = store.images.value
        return messages.map { message ->
            MessageWithImages(
                message = message,
                images = images.filter { it.messageId == message.id }
            )
        }
    }

    override suspend fun getLastPrompt(conversationId: Long): MessageWithImages? {
        val prompt = store.messages.value
            .filter { it.conversationId == conversationId && it.messageType == MessageType.PROMPT }
            .maxByOrNull { it.id }
            ?: return null
        val images = store.images.value.filter { it.messageId == prompt.id }
        return MessageWithImages(message = prompt, images = images)
    }

    override suspend fun updateContent(
        messageId: Long,
        text: String?,
        searchText: String?,
        reasoning: String?,
        isGenerating: Boolean,
    ) {
        updateContentFailure?.let { throw it }
        store.messages.update { messages ->
            messages.map { message ->
                if (message.id == messageId) {
                    message.copy(
                        text = text,
                        searchText = searchText,
                        reasoning = reasoning,
                        isGenerating = isGenerating
                    )
                } else {
                    message
                }
            }
        }
        updateContentCalls += UpdateContentCall(messageId, text, reasoning, isGenerating)
    }

    override suspend fun findConversationIdsByText(escapedQuery: String): List<Long> {
        findConversationIdsByTextQueries += escapedQuery
        return findConversationIdsByTextResult
    }

    override suspend fun markInterrupted(messageId: Long) {
        store.messages.update { messages ->
            messages.map { message ->
                if (message.id == messageId && message.isGenerating) {
                    message.copy(messageType = MessageType.INTERRUPTED, isGenerating = false)
                } else {
                    message
                }
            }
        }
    }

    override suspend fun closeInterruptedGenerations() {
        closeInterruptedGenerationsFailure?.let { throw it }
        store.messages.update { messages ->
            messages.map { message ->
                if (message.isGenerating) {
                    message.copy(messageType = MessageType.INTERRUPTED, isGenerating = false)
                } else {
                    message
                }
            }
        }
    }

    override suspend fun clearAll() {
        clearAllFailure?.let { throw it }
        store.clearMessages()
    }

    override suspend fun deleteResponsesOf(promptId: Long) {
        store.removeMessages { it.promptId == promptId }
    }

    override suspend fun deleteErrorMessage(messageId: Long) {
        store.removeMessages { it.id == messageId && it.messageType == MessageType.ERROR }
    }

    override suspend fun deleteIfEmpty(messageId: Long) {
        store.removeMessages { it.id == messageId && it.text == null }
    }

    override suspend fun getImagePathsOfResponses(promptId: Long): List<String> {
        val responseIds = store.messages.value
            .filter { it.promptId == promptId }
            .map { it.id }
            .toSet()
        return store.images.value
            .filter { it.messageId in responseIds }
            .map { it.relativePath }
    }

    override suspend fun finishGeneration(messageId: Long): Int {
        val updatedRows = store.messages.value.count { it.id == messageId && it.isGenerating }
        store.messages.update { messages ->
            messages.map { message ->
                if (message.id == messageId && message.isGenerating) {
                    message.copy(isGenerating = false)
                } else {
                    message
                }
            }
        }
        return updatedRows
    }
}
