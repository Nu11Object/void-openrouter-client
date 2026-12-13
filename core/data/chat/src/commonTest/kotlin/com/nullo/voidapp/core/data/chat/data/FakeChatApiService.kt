package com.nullo.voidapp.core.data.chat.data

import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatCompletionChunkDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatCompletionRequestDto
import com.nullo.voidapp.core.data.chat.data.dto.image.ImageGenerationRequestDto
import com.nullo.voidapp.core.data.chat.data.dto.image.ImageGenerationResponseDto
import com.nullo.voidapp.core.data.chat.data.service.ChatApiService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal class FakeChatApiService : ChatApiService {

    var chatCompletionFlow: Flow<ChatCompletionChunkDto> = emptyFlow()
    var imageGenerationGate: CompletableDeferred<Unit>? = null
    var imageGenerationResponse: ImageGenerationResponseDto? = null
    var imageGenerationFailure: Throwable? = null

    val chatCompletionRequests = mutableListOf<ChatCompletionRequestDto>()
    val imageGenerationRequests = mutableListOf<ImageGenerationRequestDto>()

    override fun streamChatCompletion(request: ChatCompletionRequestDto): Flow<ChatCompletionChunkDto> {
        chatCompletionRequests += request
        return chatCompletionFlow
    }

    override suspend fun generateImage(request: ImageGenerationRequestDto): ImageGenerationResponseDto {
        imageGenerationRequests += request
        imageGenerationGate?.await()
        imageGenerationFailure?.let { throw it }
        return imageGenerationResponse ?: error("imageGenerationResponse is not set")
    }
}
