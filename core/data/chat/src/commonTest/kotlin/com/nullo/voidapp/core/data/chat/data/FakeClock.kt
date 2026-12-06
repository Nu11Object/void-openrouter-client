package com.nullo.voidapp.core.data.chat.data

import kotlin.time.Clock
import kotlin.time.Instant

internal class FakeClock(var currentInstant: Instant = Instant.fromEpochMilliseconds(0)) : Clock {

    override fun now(): Instant = currentInstant
}
