package com.nullo.voidapp.core.data.chat.data.mapper

import com.nullo.voidapp.core.data.chat.chunk
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatCompletionChunkDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatDeltaDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatStreamChoiceDto
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatUsageDto
import com.nullo.voidapp.core.model.Message
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList

private suspend fun chatMessages(upstream: Flow<ChatCompletionChunkDto>): List<Message.Completion> =
    upstream.toCompletionMessageFlow(messageId = 1).toList()

val ChatResponseMapperTest by testSuite {

    testSuite("toCompletionMessageFlow") {

        test("an empty upstream emits an initial empty streaming Completion and a final empty one") {
            val messages = chatMessages(flow { })

            messages shouldBe listOf(
                Message.Completion(id = 1, text = "", isStreaming = true),
                Message.Completion(id = 1, text = "", isStreaming = false)
            )
        }

        test("text accumulates across chunks as cumulative snapshots") {
            val messages = chatMessages(
                flow {
                    emit(chunk(content = "Hello"))
                    emit(chunk(content = " world"))
                }
            )

            messages.map { it.text } shouldBe listOf("", "Hello", "Hello world", "Hello world")
            messages.map { it.reasoning } shouldBe listOf(null, null, null, null)
            messages.map { it.isStreaming } shouldBe listOf(true, true, true, false)
        }

        test("reasoning accumulates across chunks") {
            val messages = chatMessages(
                flow {
                    emit(chunk(reasoning = "reasoning "))
                    emit(chunk(reasoning = "part"))
                }
            )

            messages.map { it.reasoning } shouldBe
                listOf(null, "reasoning ", "reasoning part", "reasoning part")
            messages.map { it.text } shouldBe listOf("", "", "", "")
        }

        test("a reasoning-only chunk emits a snapshot with reasoning and unchanged text") {
            val messages = chatMessages(
                flow {
                    emit(chunk(content = "text"))
                    emit(chunk(reasoning = "reasoning"))
                }
            )

            messages.size shouldBe 4
            messages[2].text shouldBe "text"
            messages[2].reasoning shouldBe "reasoning"
        }

        test("chunks without choices or with an empty delta produce no emission") {
            val messages = chatMessages(
                flow {
                    emit(ChatCompletionChunkDto(id = "no-choices"))
                    emit(chunk(content = "a"))
                    emit(
                        ChatCompletionChunkDto(
                            id = "null-delta",
                            choices = listOf(ChatStreamChoiceDto(index = 0, delta = ChatDeltaDto()))
                        )
                    )
                    emit(chunk(content = "b"))
                    emit(chunk(content = "", reasoning = ""))
                    emit(chunk(content = "c"))
                    emit(ChatCompletionChunkDto(id = "usage", usage = ChatUsageDto(totalTokens = 10)))
                }
            )

            messages.map { it.text } shouldBe listOf("", "a", "ab", "abc", "abc")
        }

        test("only the first choice is used") {
            val messages = chatMessages(
                flow {
                    emit(
                        ChatCompletionChunkDto(
                            id = "test",
                            choices = listOf(
                                ChatStreamChoiceDto(index = 0, delta = ChatDeltaDto(content = "first")),
                                ChatStreamChoiceDto(index = 1, delta = ChatDeltaDto(content = "second"))
                            )
                        )
                    )
                }
            )

            messages.last().text shouldBe "first"
        }

        test("an upstream failure emits the snapshots so far and a final snapshot, then rethrows the same exception") {
            val exception = RuntimeException("upstream failed")
            val messages = mutableListOf<Message.Completion>()

            val caught = shouldThrow<RuntimeException> {
                flow {
                    emit(chunk(content = "before"))
                    throw exception
                }.toCompletionMessageFlow(messageId = 1)
                    .onEach { messages += it }
                    .collect()
            }

            caught shouldBeSameInstanceAs exception
            messages.map { it.text } shouldBe listOf("", "before", "before")
            messages.last().isStreaming shouldBe false
        }

        test(
            "an upstream failure before any chunk emits the initial and final snapshots, then rethrows the same exception"
        ) {
            val exception = RuntimeException("upstream failed")
            val messages = mutableListOf<Message.Completion>()

            val caught = shouldThrow<RuntimeException> {
                flow<ChatCompletionChunkDto> { throw exception }
                    .toCompletionMessageFlow(messageId = 1)
                    .onEach { messages += it }
                    .collect()
            }

            caught shouldBeSameInstanceAs exception
            messages.map { it.text } shouldBe listOf("", "")
            messages.last().isStreaming shouldBe false
        }

        test("messageId is the same in all emissions") {
            val messages = chatMessages(
                flow {
                    emit(chunk(content = "a"))
                    emit(chunk(content = "b"))
                }
            )

            messages.map { it.id }.distinct() shouldBe listOf(1L)
        }
    }
}
