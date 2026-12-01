package com.nullo.voidapp.core.data.chat

import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatCompletionChunkDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatDeltaDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatStreamChoiceDto
import com.nullo.voidapp.core.data.chat.data.dto.image.GeneratedImageDto
import com.nullo.voidapp.core.data.chat.data.dto.image.ImageGenerationResponseDto
import com.nullo.voidapp.core.model.ImageAttachment
import com.nullo.voidapp.core.model.Message

internal fun prompt(
    id: Long = 1,
    query: String = "prompt",
    images: List<ImageAttachment> = emptyList(),
): Message.Prompt = Message.Prompt(id = id, query = query, images = images, createdAt = id)

internal fun completion(id: Long = 2, text: String = "completion"): Message.Completion =
    Message.Completion(id = id, text = text, createdAt = id)

internal fun chunk(content: String? = null, reasoning: String? = null): ChatCompletionChunkDto =
    ChatCompletionChunkDto(
        id = "test",
        choices = listOf(
            ChatStreamChoiceDto(index = 0, delta = ChatDeltaDto(content = content, reasoning = reasoning))
        )
    )

internal fun imageResponse(
    images: List<GeneratedImageDto> = listOf(generatedImage()),
): ImageGenerationResponseDto = ImageGenerationResponseDto(created = 1L, data = images)

internal fun generatedImage(
    base64: String = "aGVsbG8=",
    mediaType: String? = "image/png",
): GeneratedImageDto = GeneratedImageDto(b64Json = base64, mediaType = mediaType)
