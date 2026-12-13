package com.nullo.voidapp.core.fakes

import com.nullo.voidapp.core.data.chat.domain.AttachmentStorage
import com.nullo.voidapp.core.model.ImageAttachment
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.name
import kotlin.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

class FakeAttachmentStorage : AttachmentStorage {

    val calls: List<String>
        field = mutableListOf<String>()

    val saveGeneratedCalls: List<Pair<ByteArray, String>>
        field = mutableListOf<Pair<ByteArray, String>>()

    val paths = mutableListOf<String>()

    val deleteCalls: List<String>
        field = mutableListOf<String>()

    val failingDeletes = mutableSetOf<String>()

    var importFailureNames: Set<String> = emptySet()
    var deleteFailure: Throwable? = null
    var exportFailure: Throwable? = null
    var deleteGate: CompletableDeferred<Unit>? = null
    var importDelay: Duration = Duration.ZERO

    override suspend fun listFiles(): List<String> = paths.toList()

    override suspend fun import(source: PlatformFile): ImageAttachment {
        calls += "import:${source.name}"
        delay(importDelay)
        if (source.name in importFailureNames) {
            throw Exception("Cannot import ${source.name}")
        }
        return ImageAttachment(relativePath = source.name, mimeType = "image/png")
    }

    override suspend fun export(relativePath: String, destination: PlatformFile) {
        calls += "export:$relativePath"
        exportFailure?.let { throw it }
    }

    override suspend fun saveGenerated(bytes: ByteArray, mimeType: String): ImageAttachment {
        calls += "saveGenerated:${bytes.size}:$mimeType"
        saveGeneratedCalls += bytes to mimeType
        return ImageAttachment(
            relativePath = "generated-${saveGeneratedCalls.size}.png",
            mimeType = mimeType
        )
    }

    override suspend fun delete(relativePath: String) {
        calls += "delete:$relativePath"
        deleteCalls += relativePath
        deleteGate?.await()
        if (relativePath in failingDeletes) {
            throw IllegalStateException("Failed to delete $relativePath")
        }
        deleteFailure?.let { throw it }
        paths.remove(relativePath)
    }
}
