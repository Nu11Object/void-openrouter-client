package com.nullo.voidapp.core.network

import kotlinx.serialization.json.Json

fun createAppJson(): Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}
