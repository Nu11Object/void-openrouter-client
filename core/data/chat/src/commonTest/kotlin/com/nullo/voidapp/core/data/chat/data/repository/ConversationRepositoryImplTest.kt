package com.nullo.voidapp.core.data.chat.data.repository

import com.nullo.voidapp.core.data.chat.data.FakeChatStore
import com.nullo.voidapp.core.data.chat.data.FakeClock
import com.nullo.voidapp.core.data.chat.data.FakeConversationDao
import com.nullo.voidapp.core.data.chat.data.FakeMessageDao
import com.nullo.voidapp.core.database.entity.ConversationEntity
import com.nullo.voidapp.core.database.entity.MessageEntity
import com.nullo.voidapp.core.database.entity.MessageImageEntity
import com.nullo.voidapp.core.database.entity.MessageType
import com.nullo.voidapp.core.fakes.FakeAttachmentStorage
import com.nullo.voidapp.core.model.Conversation
import com.nullo.voidapp.core.model.ImageAttachment
import com.nullo.voidapp.core.model.Message
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch

private val blankTexts = listOf("empty" to "", "spaces-only" to "   ", "newline and tab" to "\n\t")

private class ConversationRepositoryEnv {
    val store = FakeChatStore()
    val conversationDao = FakeConversationDao(store)
    val messageDao = FakeMessageDao(store)
    val attachmentStorage = FakeAttachmentStorage()
    val clock = FakeClock()
    val repository = ConversationRepositoryImpl(
        conversationDao = conversationDao,
        messageDao = messageDao,
        attachmentStorage = attachmentStorage,
        clock = clock
    )

    fun messageStates() = store.messages.value.map { it.messageType to it.isGenerating }
}

private fun conversationEntity(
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

private fun messageEntity(
    id: Long = 0,
    conversationId: Long = 1,
    messageType: MessageType = MessageType.PROMPT,
    promptId: Long? = null,
    text: String? = null,
    reasoning: String? = null,
    isGenerating: Boolean = false,
    modelId: String? = null,
    createdAt: Long? = null,
) = MessageEntity(
    id = id,
    conversationId = conversationId,
    messageType = messageType,
    promptId = promptId,
    text = text,
    reasoning = reasoning,
    isGenerating = isGenerating,
    modelId = modelId,
    createdAt = createdAt
)

private fun imageEntity(
    messageId: Long,
    relativePath: String,
    position: Int,
    mimeType: String = "image/png",
) = MessageImageEntity(
    messageId = messageId,
    relativePath = relativePath,
    mimeType = mimeType,
    position = position
)

private fun ConversationRepositoryEnv.seedTwoConversationsWithImages() {
    store.addConversation(conversationEntity(id = 1, title = "First", createdAt = 1, updatedAt = 1))
    store.addConversation(conversationEntity(id = 2, title = "Second", createdAt = 2, updatedAt = 2))
    store.addMessage(
        messageEntity(id = 10, conversationId = 1, messageType = MessageType.PROMPT, text = "First")
    )
    store.addImages(
        listOf(
            imageEntity(messageId = 10, relativePath = "first/first.png", position = 1),
            imageEntity(messageId = 10, relativePath = "first/second.png", position = 2)
        )
    )
    store.addMessage(
        messageEntity(id = 20, conversationId = 2, messageType = MessageType.PROMPT, text = "Second")
    )
    store.addImages(
        listOf(imageEntity(messageId = 20, relativePath = "second/image.png", position = 1))
    )
    attachmentStorage.paths += listOf("first/first.png", "first/second.png", "second/image.png")
}

private fun ConversationRepositoryEnv.seedCleanupScenario() {
    store.addConversation(conversationEntity(id = 1, title = "Chat", createdAt = 1, updatedAt = 1))
    store.addConversation(conversationEntity(id = 2, title = "Empty", createdAt = 2, updatedAt = 2))
    store.addMessage(
        messageEntity(
            id = 10,
            conversationId = 1,
            messageType = MessageType.PROMPT,
            text = "Query",
            createdAt = 10
        )
    )
    store.addImages(
        listOf(imageEntity(messageId = 10, relativePath = "referenced.png", position = 0))
    )
    store.addMessage(
        messageEntity(
            id = 11,
            conversationId = 1,
            messageType = MessageType.COMPLETION,
            promptId = 10,
            text = "Partial",
            isGenerating = true,
            createdAt = 11
        )
    )
    attachmentStorage.paths += listOf("referenced.png", "orphan-a.png", "orphan-b.png")
}

val ConversationRepositoryImplTest by testSuite {
    testFixture { ConversationRepositoryEnv() } asParameterForEach {

        testSuite("observeConversations") {
            test("maps entities to domain conversations and re-emits when the DAO data changes") { env ->
                env.store.addConversation(
                    conversationEntity(title = "First", createdAt = 1, updatedAt = 1)
                )
                val emissions = mutableListOf<List<Conversation>>()

                coroutineScope {
                    val job = launch(start = CoroutineStart.UNDISPATCHED) {
                        env.repository.observeConversations().take(2).toList(emissions)
                    }
                    env.store.addConversation(
                        conversationEntity(title = "Second", createdAt = 2, updatedAt = 2)
                    )
                    job.join()
                }

                emissions shouldBe listOf(
                    listOf(Conversation(id = 1, title = "First", createdAt = 1, updatedAt = 1)),
                    listOf(
                        Conversation(id = 1, title = "First", createdAt = 1, updatedAt = 1),
                        Conversation(id = 2, title = "Second", createdAt = 2, updatedAt = 2)
                    )
                )
            }
        }

        testSuite("observeConversationById") {
            test("maps an existing entity to a domain conversation") { env ->
                env.store.addConversation(
                    conversationEntity(id = 7, title = "Title", createdAt = 10, updatedAt = 20)
                )

                env.repository.observeConversationById(7).first() shouldBe Conversation(
                    id = 7,
                    title = "Title",
                    createdAt = 10,
                    updatedAt = 20
                )
            }

            test("emits null for a missing id") { env ->
                env.store.addConversation(
                    conversationEntity(id = 7, title = "Title", createdAt = 10, updatedAt = 20)
                )

                env.repository.observeConversationById(8).first() shouldBe null
            }
        }

        testSuite("observeMessages") {
            test("maps a prompt with its images and a completion") { env ->
                val promptId = env.store.addMessage(
                    messageEntity(
                        conversationId = 1,
                        messageType = MessageType.PROMPT,
                        text = "Query",
                        createdAt = 10
                    )
                )
                env.store.addImages(
                    listOf(
                        imageEntity(messageId = promptId, relativePath = "first.png", position = 0),
                        imageEntity(messageId = promptId, relativePath = "second.png", position = 1)
                    )
                )
                val completionId = env.store.addMessage(
                    messageEntity(
                        conversationId = 1,
                        messageType = MessageType.COMPLETION,
                        promptId = promptId,
                        text = "Answer",
                        reasoning = "Reasoning",
                        modelId = "model/x",
                        createdAt = 20
                    )
                )

                env.repository.observeMessages(1).first() shouldBe listOf(
                    Message.Prompt(
                        id = promptId,
                        query = "Query",
                        images = listOf(
                            ImageAttachment("first.png", "image/png"),
                            ImageAttachment("second.png", "image/png")
                        ),
                        createdAt = 10
                    ),
                    Message.Completion(
                        id = completionId,
                        text = "Answer",
                        reasoning = "Reasoning",
                        isStreaming = false,
                        modelId = "model/x",
                        createdAt = 20
                    )
                )
            }
        }

        testSuite("findConversationIdsByText") {
            blankTexts.forEach { (label, query) ->
                test("$label query returns an empty set without calling the DAO") { env ->
                    env.repository.findConversationIdsByText(query) shouldBe emptySet()
                    env.messageDao.findConversationIdsByTextQueries shouldBe emptyList()
                }
            }

            test("trims, lowercases and escapes the query") { env ->
                env.messageDao.findConversationIdsByTextResult = listOf(1)

                env.repository.findConversationIdsByText("  A_b%C\\  ")

                env.messageDao.findConversationIdsByTextQueries shouldBe listOf("a\\_b\\%c\\\\")
            }

            test("collapses duplicate conversation ids into a set") { env ->
                env.messageDao.findConversationIdsByTextResult = listOf(7, 7, 9)

                env.repository.findConversationIdsByText("query") shouldBe setOf(7L, 9L)
            }
        }

        testSuite("createConversation") {
            test("trims leading whitespace and truncates the title to 50 characters") { env ->
                val id = env.repository.createConversation("   " + "a".repeat(55))

                env.store.conversations.value.single { it.id == id }.title shouldBe "a".repeat(50)
            }

            test("trims trailing whitespace exposed by truncation") { env ->
                val id = env.repository.createConversation("a".repeat(49) + "   b")

                env.store.conversations.value.single { it.id == id }.title shouldBe "a".repeat(49)
            }

            test("drops a dangling high surrogate at the truncation boundary") { env ->
                val id = env.repository.createConversation("a".repeat(49) + "\uD83D\uDE00")

                env.store.conversations.value.single { it.id == id }.title shouldBe "a".repeat(49)
            }

            blankTexts.forEach { (label, query) ->
                test("$label first query gives a null title") { env ->
                    val id = env.repository.createConversation(query)

                    env.store.conversations.value.single { it.id == id }.title shouldBe null
                }
            }

            test("uses the clock time for timestamps and returns the inserted id") { env ->
                env.clock.currentInstant = Instant.fromEpochMilliseconds(123_456)

                val id = env.repository.createConversation("Hello")

                env.store.conversations.value.single { it.id == id } shouldBe ConversationEntity(
                    id = id,
                    title = "Hello",
                    createdAt = 123_456,
                    updatedAt = 123_456
                )
            }
        }

        testSuite("rename") {
            blankTexts.forEach { (label, title) ->
                test("$label title throws without calling the DAO") { env ->
                    shouldThrow<IllegalArgumentException> {
                        env.repository.rename(1, title)
                    }
                    env.conversationDao.renameCalls shouldBe emptyList()
                }
            }

            test("passes the title to the DAO without trimming") { env ->
                env.repository.rename(1, "  New title  ")

                env.conversationDao.renameCalls shouldBe listOf(1L to "  New title  ")
            }
        }

        testSuite("delete") {
            test("deletes the conversation and only its image files") { env ->
                env.seedTwoConversationsWithImages()
                env.attachmentStorage.paths += "unreferenced.png"

                env.repository.delete(1)

                env.store.conversations.value.map { it.id } shouldContainExactlyInAnyOrder
                    listOf(2L)
                env.attachmentStorage.deleteCalls shouldContainExactlyInAnyOrder
                    listOf("first/first.png", "first/second.png")
                env.attachmentStorage.paths shouldContainExactlyInAnyOrder
                    listOf("second/image.png", "unreferenced.png")
            }

            test("continues deleting files when one deletion fails") { env ->
                env.seedTwoConversationsWithImages()
                env.attachmentStorage.failingDeletes += "first/first.png"

                env.repository.delete(1)

                env.attachmentStorage.deleteCalls shouldContainExactlyInAnyOrder
                    listOf("first/first.png", "first/second.png")
                env.attachmentStorage.paths shouldContainExactlyInAnyOrder
                    listOf("first/first.png", "second/image.png")
            }

            test("propagates a DAO failure and deletes no files") { env ->
                env.seedTwoConversationsWithImages()
                env.conversationDao.deleteFailure = IllegalStateException("delete failed")

                shouldThrow<IllegalStateException> { env.repository.delete(1) }

                env.attachmentStorage.deleteCalls shouldBe emptyList()
                env.store.conversations.value.map { it.id } shouldContainExactlyInAnyOrder
                    listOf(1L, 2L)
            }
        }

        testSuite("deleteAll") {
            test("deletes all conversations, messages and referenced files") { env ->
                env.seedTwoConversationsWithImages()
                env.attachmentStorage.paths += "unreferenced.png"

                env.repository.deleteAll()

                env.store.conversations.value shouldBe emptyList()
                env.store.messages.value shouldBe emptyList()
                env.store.images.value shouldBe emptyList()
                env.attachmentStorage.deleteCalls shouldContainExactlyInAnyOrder
                    listOf("first/first.png", "first/second.png", "second/image.png")
                env.attachmentStorage.paths shouldContainExactlyInAnyOrder
                    listOf("unreferenced.png")
            }

            test("continues deleting files when one deletion fails") { env ->
                env.seedTwoConversationsWithImages()
                env.attachmentStorage.failingDeletes += "first/first.png"

                env.repository.deleteAll()

                env.attachmentStorage.deleteCalls shouldContainExactlyInAnyOrder
                    listOf("first/first.png", "first/second.png", "second/image.png")
                env.attachmentStorage.paths shouldContainExactlyInAnyOrder
                    listOf("first/first.png")
            }

            test("propagates a failure from clearing conversations and deletes no files") { env ->
                env.seedTwoConversationsWithImages()
                env.conversationDao.clearAllFailure = IllegalStateException("clear failed")

                shouldThrow<IllegalStateException> { env.repository.deleteAll() }

                env.attachmentStorage.deleteCalls shouldBe emptyList()
                env.store.conversations.value.map { it.id } shouldContainExactlyInAnyOrder
                    listOf(1L, 2L)
            }

            test("propagates a failure from clearing messages and deletes no files") { env ->
                env.seedTwoConversationsWithImages()
                env.messageDao.clearAllFailure = IllegalStateException("clear failed")

                shouldThrow<IllegalStateException> { env.repository.deleteAll() }

                env.attachmentStorage.deleteCalls shouldBe emptyList()
            }
        }

        testSuite("cleanUpAfterPreviousSession") {
            test(
                "closes interrupted generations, deletes empty conversations and orphan files"
            ) { env ->
                env.seedCleanupScenario()

                env.repository.cleanUpAfterPreviousSession()

                env.messageStates() shouldBe listOf(MessageType.PROMPT to false, MessageType.INTERRUPTED to false)
                env.store.conversations.value.map { it.id } shouldContainExactlyInAnyOrder
                    listOf(1L)
                env.attachmentStorage.deleteCalls shouldBe listOf("orphan-a.png", "orphan-b.png")
                env.attachmentStorage.paths shouldBe listOf("referenced.png")
            }

            test(
                "continues with the other steps when closing interrupted generations fails"
            ) { env ->
                env.seedCleanupScenario()
                env.messageDao.closeInterruptedGenerationsFailure =
                    IllegalStateException("close failed")

                env.repository.cleanUpAfterPreviousSession()

                env.messageStates() shouldBe listOf(MessageType.PROMPT to false, MessageType.COMPLETION to true)
                env.store.conversations.value.map { it.id } shouldContainExactlyInAnyOrder
                    listOf(1L)
                env.attachmentStorage.deleteCalls shouldBe listOf("orphan-a.png", "orphan-b.png")
                env.attachmentStorage.paths shouldBe listOf("referenced.png")
            }

            test(
                "continues with the other steps when deleting empty conversations fails"
            ) { env ->
                env.seedCleanupScenario()
                env.conversationDao.deleteEmptyFailure = IllegalStateException("delete empty failed")

                env.repository.cleanUpAfterPreviousSession()

                env.messageStates() shouldBe listOf(MessageType.PROMPT to false, MessageType.INTERRUPTED to false)
                env.store.conversations.value.map { it.id } shouldContainExactlyInAnyOrder
                    listOf(1L, 2L)
                env.attachmentStorage.deleteCalls shouldBe listOf("orphan-a.png", "orphan-b.png")
                env.attachmentStorage.paths shouldBe listOf("referenced.png")
            }

            test(
                "continues with the other steps when reading referenced image paths fails"
            ) { env ->
                env.seedCleanupScenario()
                env.conversationDao.getAllImagePathsFailure =
                    IllegalStateException("paths failed")

                env.repository.cleanUpAfterPreviousSession()

                env.messageStates() shouldBe listOf(MessageType.PROMPT to false, MessageType.INTERRUPTED to false)
                env.store.conversations.value.map { it.id } shouldContainExactlyInAnyOrder
                    listOf(1L)
                env.attachmentStorage.deleteCalls shouldBe emptyList()
                env.attachmentStorage.paths shouldBe listOf(
                    "referenced.png",
                    "orphan-a.png",
                    "orphan-b.png"
                )
            }

            test("rethrows a CancellationException from a DAO") { env ->
                env.messageDao.closeInterruptedGenerationsFailure =
                    CancellationException("cancelled")

                val thrown = shouldThrow<CancellationException> {
                    env.repository.cleanUpAfterPreviousSession()
                }

                thrown.message shouldBe "cancelled"
            }
        }
    }
}
