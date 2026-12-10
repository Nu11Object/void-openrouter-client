package com.nullo.voidapp.core.data.chat.data

import com.nullo.voidapp.core.database.dao.ConversationDao
import com.nullo.voidapp.core.database.entity.ConversationEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

internal class FakeConversationDao(private val store: FakeChatStore) : ConversationDao {

    val renameCalls = mutableListOf<Pair<Long, String>>()
    var deleteFailure: Throwable? = null
    var deleteEmptyFailure: Throwable? = null
    var clearAllFailure: Throwable? = null
    var getAllImagePathsFailure: Throwable? = null

    override suspend fun insert(entity: ConversationEntity): Long = store.addConversation(entity)

    override fun observeAll(): Flow<List<ConversationEntity>> = store.conversations

    override fun observeById(conversationId: Long): Flow<ConversationEntity?> =
        store.conversations.map { items -> items.firstOrNull { it.id == conversationId } }

    override suspend fun rename(conversationId: Long, newTitle: String) {
        renameCalls += conversationId to newTitle
        store.conversations.update { items ->
            items.map { item ->
                if (item.id == conversationId) item.copy(title = newTitle) else item
            }
        }
    }

    override suspend fun touch(conversationId: Long, updatedAt: Long) {
        store.conversations.update { items ->
            items.map { item ->
                if (item.id == conversationId) item.copy(updatedAt = updatedAt) else item
            }
        }
    }

    override suspend fun delete(conversationId: Long) {
        deleteFailure?.let { throw it }
        store.deleteConversation(conversationId)
    }

    override suspend fun deleteEmpty() {
        deleteEmptyFailure?.let { throw it }
        store.deleteEmptyConversations()
    }

    override suspend fun clearAll() {
        clearAllFailure?.let { throw it }
        store.clearConversations()
    }

    override suspend fun getImagePathsOfConversation(conversationId: Long): List<String> {
        val messageIds = store.messages.value
            .filter { it.conversationId == conversationId }
            .map { it.id }
            .toSet()
        return store.images.value
            .filter { it.messageId in messageIds }
            .map { it.relativePath }
    }

    override suspend fun getAllImagePaths(): List<String> {
        getAllImagePathsFailure?.let { throw it }
        return store.images.value.map { it.relativePath }
    }
}
