package com.nullo.voidapp.core.data.chat.data

import com.nullo.voidapp.core.database.entity.ConversationEntity
import com.nullo.voidapp.core.database.entity.MessageEntity
import com.nullo.voidapp.core.database.entity.MessageImageEntity
import com.nullo.voidapp.core.database.entity.MessageType

internal fun conversationEntity(
    id: Long = 0,
    title: String? = null,
    createdAt: Long = id,
    updatedAt: Long = id,
) = ConversationEntity(
    id = id,
    title = title,
    createdAt = createdAt,
    updatedAt = updatedAt
)

internal fun messageEntity(
    id: Long = 0,
    conversationId: Long = 1,
    messageType: MessageType = MessageType.PROMPT,
    promptId: Long? = null,
    text: String? = null,
    reasoning: String? = null,
    isGenerating: Boolean = false,
    modelId: String? = null,
    createdAt: Long? = null,
    searchText: String? = null,
    errorReason: String? = null,
    errorRawMessage: String? = null,
) = MessageEntity(
    id = id,
    conversationId = conversationId,
    messageType = messageType,
    promptId = promptId,
    text = text,
    reasoning = reasoning,
    isGenerating = isGenerating,
    errorReason = errorReason,
    errorRawMessage = errorRawMessage,
    modelId = modelId,
    createdAt = createdAt,
    searchText = searchText
)

internal fun imageEntity(
    messageId: Long,
    relativePath: String,
    position: Int,
    mimeType: String = "image/png",
    id: Long = 0,
) = MessageImageEntity(
    id = id,
    messageId = messageId,
    relativePath = relativePath,
    mimeType = mimeType,
    position = position
)
