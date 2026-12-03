package com.nullo.voidapp.core.data.chat.data.mapper

import com.nullo.voidapp.core.data.chat.completion
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatContentPartDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatMessageDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ImageUrlDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ReasoningConfigDto
import com.nullo.voidapp.core.data.chat.prompt
import com.nullo.voidapp.core.model.ErrorReason
import com.nullo.voidapp.core.model.ImageAttachment
import com.nullo.voidapp.core.model.Message
import com.nullo.voidapp.core.model.chatmodel.TuningParameter
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

private const val WEB_PLUGIN_ID = "web"

private suspend fun chatRequest(
    prompt: Message.Prompt = prompt(),
    history: List<Message> = emptyList(),
    tuningParameters: Map<TuningParameter, Double> = emptyMap(),
    thinkingEnabled: Boolean = false,
    webSearchEnabled: Boolean = false,
    encodeImage: suspend (String, String) -> String = { _, _ -> "" },
) = buildChatCompletionRequest(
    modelId = "test/model",
    prompt = prompt,
    history = history,
    tuningParameters = tuningParameters,
    thinkingEnabled = thinkingEnabled,
    webSearchEnabled = webSearchEnabled,
    encodeImage = encodeImage
)

val ChatRequestMapperTest by testSuite {

    testSuite("buildChatCompletionRequest") {

        test("messages are history followed by prompt in order with user and assistant roles") {
            val request = chatRequest(
                prompt = prompt(id = 4, query = "p"),
                history = listOf(
                    prompt(id = 1, query = "h1"),
                    completion(id = 2, text = "c1"),
                    prompt(id = 3, query = "h2")
                )
            )

            request.messages shouldBe listOf(
                ChatMessageDto("user", listOf(ChatContentPartDto.Text("h1"))),
                ChatMessageDto("assistant", listOf(ChatContentPartDto.Text("c1"))),
                ChatMessageDto("user", listOf(ChatContentPartDto.Text("h2"))),
                ChatMessageDto("user", listOf(ChatContentPartDto.Text("p")))
            )
        }

        listOf("an empty" to "", "a whitespace-only" to "   ").forEach { (kind, text) ->
            test("history with $kind completion text is dropped") {
                val request = chatRequest(
                    prompt = prompt(id = 4, query = "p"),
                    history = listOf(
                        prompt(id = 1, query = "h1"),
                        completion(id = 2, text = text),
                        prompt(id = 3, query = "h2")
                    )
                )

                request.messages shouldBe listOf(
                    ChatMessageDto("user", listOf(ChatContentPartDto.Text("h1"))),
                    ChatMessageDto("user", listOf(ChatContentPartDto.Text("h2"))),
                    ChatMessageDto("user", listOf(ChatContentPartDto.Text("p")))
                )
            }
        }

        test("Error, Interrupted, Images and ImageLoading messages from history are dropped") {
            val request = chatRequest(
                history = listOf(
                    prompt(id = 1, query = "h1"),
                    Message.Error(id = 2, reason = ErrorReason.NETWORK, rawMessage = "error"),
                    Message.Interrupted(id = 3, text = "interrupted"),
                    Message.Images(id = 4, images = emptyList()),
                    Message.ImageLoading(id = 5)
                )
            )

            request.messages shouldBe listOf(
                ChatMessageDto("user", listOf(ChatContentPartDto.Text("h1"))),
                ChatMessageDto("user", listOf(ChatContentPartDto.Text("prompt")))
            )
        }

        listOf("an empty" to "", "a whitespace-only" to "   ").forEach { (kind, query) ->
            test("prompt with $kind query and images has only image parts") {
                val request = chatRequest(
                    prompt = prompt(
                        query = query,
                        images = listOf(
                            ImageAttachment("first.png", "image/png"),
                            ImageAttachment("second.jpg", "image/jpeg")
                        )
                    ),
                    encodeImage = { path, _ -> "data:image/png;base64,$path" }
                )

                request.messages shouldBe listOf(
                    ChatMessageDto(
                        "user",
                        listOf(
                            ChatContentPartDto.ImageUrl(ImageUrlDto("data:image/png;base64,first.png")),
                            ChatContentPartDto.ImageUrl(ImageUrlDto("data:image/png;base64,second.jpg"))
                        )
                    )
                )
            }
        }

        test("prompt with query and images has text part first then images in original order") {
            val request = chatRequest(
                prompt = prompt(
                    query = "Hello",
                    images = listOf(
                        ImageAttachment("first.png", "image/png"),
                        ImageAttachment("second.jpg", "image/jpeg")
                    )
                ),
                encodeImage = { path, _ -> "data:image/png;base64,$path" }
            )

            request.messages shouldBe listOf(
                ChatMessageDto(
                    "user",
                    listOf(
                        ChatContentPartDto.Text("Hello"),
                        ChatContentPartDto.ImageUrl(ImageUrlDto("data:image/png;base64,first.png")),
                        ChatContentPartDto.ImageUrl(ImageUrlDto("data:image/png;base64,second.jpg"))
                    )
                )
            )
        }

        test("encodeImage is called with relativePath and mimeType and its result becomes the ImageUrl url") {
            val calls = mutableListOf<Pair<String, String>>()
            val request = chatRequest(
                prompt = prompt(query = "", images = listOf(ImageAttachment("test.png", "image/png"))),
                encodeImage = { path, mime ->
                    calls += path to mime
                    "data:$mime;base64,encoded"
                }
            )

            calls shouldBe listOf("test.png" to "image/png")
            request.messages shouldBe listOf(
                ChatMessageDto(
                    "user",
                    listOf(ChatContentPartDto.ImageUrl(ImageUrlDto("data:image/png;base64,encoded")))
                )
            )
        }

        test("every tuning parameter lands in the matching DTO field") {
            val request = chatRequest(
                tuningParameters = mapOf(
                    TuningParameter.TEMPERATURE to 0.7,
                    TuningParameter.TOP_P to 0.9,
                    TuningParameter.TOP_K to 40.0,
                    TuningParameter.MAX_TOKENS to 1000.0,
                    TuningParameter.FREQUENCY_PENALTY to 0.1,
                    TuningParameter.PRESENCE_PENALTY to 0.2,
                    TuningParameter.REPETITION_PENALTY to 1.1,
                    TuningParameter.SEED to 42.0
                )
            )

            request.temperature shouldBe 0.7
            request.topP shouldBe 0.9
            request.topK shouldBe 40
            request.maxTokens shouldBe 1000
            request.frequencyPenalty shouldBe 0.1
            request.presencePenalty shouldBe 0.2
            request.repetitionPenalty shouldBe 1.1
            request.seed shouldBe 42
        }

        test("topK, maxTokens and seed are converted to Int") {
            val request = chatRequest(
                tuningParameters = mapOf(
                    TuningParameter.TOP_K to 40.9,
                    TuningParameter.MAX_TOKENS to 1000.7,
                    TuningParameter.SEED to 42.3
                )
            )

            request.topK shouldBe 40
            request.maxTokens shouldBe 1000
            request.seed shouldBe 42
        }

        test("absent parameters are null") {
            val request = chatRequest()

            request.temperature.shouldBeNull()
            request.topP.shouldBeNull()
            request.topK.shouldBeNull()
            request.maxTokens.shouldBeNull()
            request.frequencyPenalty.shouldBeNull()
            request.presencePenalty.shouldBeNull()
            request.repetitionPenalty.shouldBeNull()
            request.seed.shouldBeNull()
        }

        test("thinkingEnabled true and false map to reasoning.enabled") {
            chatRequest(thinkingEnabled = true).reasoning shouldBe ReasoningConfigDto(enabled = true)
            chatRequest(thinkingEnabled = false).reasoning shouldBe ReasoningConfigDto(enabled = false)
        }

        test("webSearchEnabled true gives the web plugin and false gives null") {
            chatRequest(webSearchEnabled = true).plugins?.map { it.id } shouldBe listOf(WEB_PLUGIN_ID)
            chatRequest(webSearchEnabled = false).plugins.shouldBeNull()
        }

        test("stream is true") {
            chatRequest().stream shouldBe true
        }
    }
}
