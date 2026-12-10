package com.nullo.voidapp.core.data.chat.data

import com.nullo.voidapp.core.database.entity.ConversationEntity
import com.nullo.voidapp.core.database.entity.MessageEntity
import com.nullo.voidapp.core.database.entity.MessageImageEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

private class IdSequence {

    private var nextId = 1L

    fun next(explicit: Long): Long {
        val id = explicit.takeIf { it != 0L } ?: nextId++
        nextId = maxOf(nextId, id + 1)
        return id
    }
}

internal class FakeChatStore {

    val conversations = MutableStateFlow<List<ConversationEntity>>(emptyList())
    val messages = MutableStateFlow<List<MessageEntity>>(emptyList())
    val images = MutableStateFlow<List<MessageImageEntity>>(emptyList())

    private val conversationIdSequence = IdSequence()
    private val messageIdSequence = IdSequence()
    private val imageIdSequence = IdSequence()

    fun addConversation(entity: ConversationEntity): Long {
        val id = conversationIdSequence.next(entity.id)
        conversations.update { it + entity.copy(id = id) }
        return id
    }

    fun addMessage(entity: MessageEntity): Long {
        val id = messageIdSequence.next(entity.id)
        messages.update { it + entity.copy(id = id) }
        return id
    }

    fun addImages(items: List<MessageImageEntity>) {
        val stored = items.map { image ->
            image.copy(id = imageIdSequence.next(image.id))
        }
        images.update { it + stored }
    }

    fun removeMessages(predicate: (MessageEntity) -> Boolean) {
        val messageIds = messages.value
            .filter(predicate)
            .map { it.id }
            .toSet()
        messages.update { current -> current.filterNot(predicate) }
        images.update { current -> current.filterNot { it.messageId in messageIds } }
    }

    fun deleteConversation(conversationId: Long) {
        val messageIds = messages.value
            .filter { it.conversationId == conversationId }
            .map { it.id }
            .toSet()
        conversations.update { current -> current.filterNot { it.id == conversationId } }
        messages.update { current -> current.filterNot { it.conversationId == conversationId } }
        images.update { current -> current.filterNot { it.messageId in messageIds } }
    }

    fun deleteEmptyConversations() {
        val conversationIdsWithMessages = messages.value.map { it.conversationId }.toSet()
        conversations.update { current -> current.filter { it.id in conversationIdsWithMessages } }
    }

    fun clearConversations() {
        conversations.update { emptyList() }
        messages.update { emptyList() }
        images.update { emptyList() }
    }

    fun clearMessages() {
        removeMessages { true }
    }
}
