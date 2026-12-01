package com.nullo.voidapp.core.data.chat

import kotlinx.serialization.json.Json

internal val chatTestJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}
