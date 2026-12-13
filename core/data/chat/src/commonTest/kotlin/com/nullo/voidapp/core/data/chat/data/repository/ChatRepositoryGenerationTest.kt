package com.nullo.voidapp.core.data.chat.data.repository

import com.nullo.voidapp.core.data.chat.chunk
import com.nullo.voidapp.core.data.chat.data.UpdateContentCall
import com.nullo.voidapp.core.data.chat.data.dto.chat.ChatCompletionChunkDto
import com.nullo.voidapp.core.testing.StoreTestScope
import com.nullo.voidapp.core.testing.withStoreTestScope
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

private fun ChatRepositoryEnv.openChatStream(): Channel<ChatCompletionChunkDto> {
    val channel = Channel<ChatCompletionChunkDto>(Channel.UNLIMITED)
    chatApi.chatCompletionFlow = channel.receiveAsFlow()
    return channel
}

private fun StoreTestScope.startChatStream(env: ChatRepositoryEnv): Pair<Channel<ChatCompletionChunkDto>, Job> {
    env.seedConversation()
    val channel = env.openChatStream()
    val job = backgroundScope.launch { env.sendChat("Hi") }
    idle()
    return channel to job
}

val ChatRepositoryGenerationTest by testSuite {
    testFixture { ChatRepositoryEnv() } asParameterForEach {

        testSuite("checkpoints") {
            test("writes the streamed text at most once per 300 ms window") { env ->
                withStoreTestScope {
                    val (channel, job) = startChatStream(env)

                    channel.send(chunk(content = "A"))
                    idle()
                    advanceBy(100.milliseconds)
                    channel.send(chunk(content = "B"))
                    idle()
                    advanceBy(100.milliseconds)
                    channel.send(chunk(content = "C"))
                    idle()

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        generatedCompletion(id = 2, promptId = 1, text = null, isGenerating = true)
                    )
                    env.messageDao.updateContentCalls shouldBe emptyList()

                    advanceBy(100.milliseconds)

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        generatedCompletion(id = 2, promptId = 1, text = "ABC", isGenerating = true)
                    )
                    env.messageDao.updateContentCalls shouldBe listOf(
                        UpdateContentCall(messageId = 2, text = "ABC", reasoning = null, isGenerating = true)
                    )

                    channel.close()
                    idle()
                    job.join()
                }
            }

            test("a chunk after a checkpoint waits for the next checkpoint") { env ->
                withStoreTestScope {
                    val (channel, job) = startChatStream(env)

                    channel.send(chunk(content = "A"))
                    idle()
                    advanceBy(100.milliseconds)
                    channel.send(chunk(content = "B"))
                    idle()
                    advanceBy(100.milliseconds)
                    channel.send(chunk(content = "C"))
                    idle()
                    advanceBy(200.milliseconds)
                    channel.send(chunk(content = "D"))
                    idle()

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        generatedCompletion(id = 2, promptId = 1, text = "ABC", isGenerating = true)
                    )
                    env.messageDao.updateContentCalls.size shouldBe 1

                    advanceBy(200.milliseconds)

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        generatedCompletion(id = 2, promptId = 1, text = "ABCD", isGenerating = true)
                    )
                    env.messageDao.updateContentCalls shouldBe listOf(
                        UpdateContentCall(messageId = 2, text = "ABC", reasoning = null, isGenerating = true),
                        UpdateContentCall(messageId = 2, text = "ABCD", reasoning = null, isGenerating = true)
                    )

                    channel.close()
                    idle()
                    job.join()
                }
            }

            test("a stream that completes inside the first window writes only the final snapshot") { env ->
                withStoreTestScope {
                    val (channel, job) = startChatStream(env)

                    channel.send(chunk(content = "A"))
                    idle()
                    channel.send(chunk(content = "B"))
                    idle()
                    advanceBy(100.milliseconds)
                    channel.close()
                    idle()
                    job.join()

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        generatedCompletion(id = 2, promptId = 1, text = "AB")
                    )
                    env.messageDao.updateContentCalls shouldBe listOf(
                        UpdateContentCall(messageId = 2, text = "AB", reasoning = null, isGenerating = false)
                    )
                }
            }
        }

        testSuite("cancellation") {
            test(
                "cancelling a running stream keeps the latest received text and marks the response INTERRUPTED"
            ) { env ->
                withStoreTestScope {
                    val (channel, job) = startChatStream(env)

                    channel.send(chunk(content = "Hel"))
                    idle()
                    advanceBy(300.milliseconds)
                    channel.send(chunk(content = "lo"))
                    idle()
                    advanceBy(50.milliseconds)

                    job.cancel()
                    idle()
                    job.join()

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        generatedInterrupted(id = 2, promptId = 1, text = "Hello")
                    )
                }
            }

            test("cancelling before any text turns the empty response into INTERRUPTED") { env ->
                withStoreTestScope {
                    val (_, job) = startChatStream(env)

                    job.cancel()
                    idle()
                    job.join()

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        generatedInterrupted(id = 2, promptId = 1)
                    )
                }
            }

            test("cancelling an image generation turns the placeholder into INTERRUPTED") { env ->
                withStoreTestScope {
                    env.seedConversation()
                    env.chatApi.imageGenerationGate = CompletableDeferred()
                    val job = backgroundScope.launch { env.sendImage("A cat") }
                    idle()

                    job.cancel()
                    idle()
                    job.join()

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "A cat"),
                        generatedInterrupted(id = 2, promptId = 1, modelId = "test/image-model")
                    )
                    env.store.images.value shouldBe emptyList()
                    env.attachmentStorage.saveGeneratedCalls shouldBe emptyList()
                }
            }

            test("cancelling a regeneration drops the old answer and leaves the new response INTERRUPTED") { env ->
                withStoreTestScope {
                    env.seedConversation()
                    env.store.addMessage(promptEntity(id = 10, text = "Old"))
                    env.store.addMessage(completionEntity(id = 11, promptId = 10, text = "old"))
                    val channel = env.openChatStream()
                    val job = backgroundScope.launch { env.regenerateChat() }
                    idle()

                    channel.send(chunk(content = "x"))
                    idle()

                    job.cancel()
                    idle()
                    job.join()

                    env.store.messages.value shouldBe listOf(
                        promptEntity(id = 10, text = "Old"),
                        generatedInterrupted(id = 12, promptId = 10, text = "x")
                    )
                }
            }

            test("cancelling while the history is being loaded marks the response INTERRUPTED") { env ->
                withStoreTestScope {
                    env.seedConversation()
                    env.messageDao.getMessagesBeforeGate = CompletableDeferred()
                    val job = backgroundScope.launch { env.sendChat("Hi") }
                    idle()

                    job.cancel()
                    idle()
                    job.join()

                    env.store.messages.value shouldBe listOf(
                        sentPrompt(id = 1, text = "Hi"),
                        generatedInterrupted(id = 2, promptId = 1)
                    )
                }
            }

            test(
                "cancelling a regeneration while stale files are being deleted marks the new response INTERRUPTED"
            ) { env ->
                withStoreTestScope {
                    env.seedConversation()
                    env.seedPromptWithImagesResponse(listOf("old1.png", "old2.png"))
                    env.attachmentStorage.deleteGate = CompletableDeferred()
                    val job = backgroundScope.launch { env.regenerateImage() }
                    idle()

                    job.cancel()
                    idle()
                    job.join()

                    env.store.messages.value shouldBe listOf(
                        promptEntity(id = 10, text = "Old"),
                        generatedInterrupted(id = 12, promptId = 10, modelId = "test/image-model")
                    )
                    env.store.images.value shouldBe emptyList()
                }
            }
        }
    }
}
