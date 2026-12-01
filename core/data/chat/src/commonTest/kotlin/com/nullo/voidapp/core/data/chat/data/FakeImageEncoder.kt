package com.nullo.voidapp.core.data.chat.data

import com.nullo.voidapp.core.data.chat.domain.ImageEncoder

internal class FakeImageEncoder : ImageEncoder {

    val calls = mutableListOf<Pair<String, String>>()

    override suspend fun encodeAsDataUrl(fileUri: String, mimeType: String): String {
        calls += fileUri to mimeType
        return "data:$mimeType;base64,fake-$fileUri"
    }
}
