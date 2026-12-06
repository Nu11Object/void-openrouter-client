package com.nullo.voidapp.core.data.chat.data

import com.nullo.voidapp.core.database.dao.MessageDao
import com.nullo.voidapp.core.database.entity.MessageEntity
import com.nullo.voidapp.core.database.entity.MessageImageEntity
import com.nullo.voidapp.core.database.entity.MessageType
import com.nullo.voidapp.core.database.entity.MessageWithImages
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

internal class FakeMessageDao(private val store: FakeChatStore) : MessageDao {

    val findConversationIdsByTextQueries = mutableListOf<String>()
    var findConversationIdsByTextResult: List<Long> = emptyList()
    var closeInterruptedGenerationsFailure: Throwable? = null
    var clearAllFailure: Throwable? = null

    override suspend fun insert(message: MessageEntity): Long = error("Not used in tests")

    override suspend fun insertImages(images: List<MessageImageEntity>): Unit = error("Not used in tests")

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
    ): List<MessageWithImages> = error("Not used in tests")

    override suspend fun getLastPrompt(conversationId: Long): MessageWithImages = error("Not used in tests")

    override suspend fun updateContent(
        messageId: Long,
        text: String?,
        searchText: String?,
        reasoning: String?,
        isGenerating: Boolean,
    ): Unit = error("Not used in tests")

    override suspend fun findConversationIdsByText(escapedQuery: String): List<Long> {
        findConversationIdsByTextQueries += escapedQuery
        return findConversationIdsByTextResult
    }

    override suspend fun markInterrupted(messageId: Long): Unit = error("Not used in tests")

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

    override suspend fun deleteResponsesOf(promptId: Long): Unit = error("Not used in tests")

    override suspend fun deleteErrorMessage(messageId: Long): Unit = error("Not used in tests")

    override suspend fun deleteIfEmpty(messageId: Long): Unit = error("Not used in tests")

    override suspend fun getImagePathsOfResponses(promptId: Long): List<String> = error("Not used in tests")

    override suspend fun finishGeneration(messageId: Long): Int = error("Not used in tests")
}
