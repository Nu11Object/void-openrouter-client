package com.nullo.voidapp.core.data.chat.data

import com.nullo.voidapp.core.data.chat.domain.AttachmentStorage
import com.nullo.voidapp.core.model.ImageAttachment
import io.github.vinceglb.filekit.PlatformFile

internal class FakeAttachmentStorage : AttachmentStorage {

    val saveGeneratedCalls = mutableListOf<Pair<ByteArray, String>>()

    override suspend fun listFiles(): List<String> = error("Not used in tests")

    override suspend fun import(source: PlatformFile): ImageAttachment = error("Not used in tests")

    override suspend fun export(relativePath: String, destination: PlatformFile): Unit = error("Not used in tests")

    override suspend fun saveGenerated(bytes: ByteArray, mimeType: String): ImageAttachment {
        saveGeneratedCalls += bytes to mimeType
        return ImageAttachment("generated-${saveGeneratedCalls.size}.png", mimeType)
    }

    override suspend fun delete(relativePath: String): Unit = error("Not used in tests")
}
