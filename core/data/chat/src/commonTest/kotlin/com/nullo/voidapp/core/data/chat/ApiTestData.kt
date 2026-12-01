package com.nullo.voidapp.core.data.chat

import com.nullo.voidapp.core.data.chat.data.dto.image.ImageGenerationRequestDto
import com.nullo.voidapp.core.data.chat.data.service.InsufficientCreditsException
import com.nullo.voidapp.core.data.chat.data.service.InternalServerException
import com.nullo.voidapp.core.data.chat.data.service.RateLimitedException
import com.nullo.voidapp.core.data.chat.data.service.RequestRejectedException
import com.nullo.voidapp.core.data.chat.data.service.UnauthorizedException
import io.ktor.http.HttpStatusCode

internal val statusExceptions = listOf(
    HttpStatusCode.Unauthorized to UnauthorizedException::class,
    HttpStatusCode.PaymentRequired to InsufficientCreditsException::class,
    HttpStatusCode.TooManyRequests to RateLimitedException::class,
    HttpStatusCode.BadRequest to RequestRejectedException::class,
    HttpStatusCode.Forbidden to RequestRejectedException::class,
    HttpStatusCode.NotFound to RequestRejectedException::class,
    HttpStatusCode.PayloadTooLarge to RequestRejectedException::class,
    HttpStatusCode.UnprocessableEntity to RequestRejectedException::class,
    HttpStatusCode.InternalServerError to InternalServerException::class,
    HttpStatusCode.BadGateway to InternalServerException::class,
    HttpStatusCode.ServiceUnavailable to InternalServerException::class,
    HttpStatusCode.GatewayTimeout to InternalServerException::class
)

internal fun errorJson(code: Int, message: String = "api error"): String =
    """{"error":{"message":"$message","code":$code}}"""

internal fun sampleImageRequest(): ImageGenerationRequestDto =
    ImageGenerationRequestDto(model = "test/model", prompt = "A cat")
