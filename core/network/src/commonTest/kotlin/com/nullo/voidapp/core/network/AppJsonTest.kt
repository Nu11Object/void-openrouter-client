package com.nullo.voidapp.core.network

import de.infix.testBalloon.framework.core.testSuite
import io.kotest.matchers.shouldBe
import kotlinx.serialization.Serializable

@Serializable
private data class TestData(
    val required: String,
    val nullable: String? = null,
    val withDefault: String = "default",
)

private val json = createAppJson()

val AppJsonTest by testSuite {

    testSuite("decoding") {
        test("unknown keys are ignored") {
            val result = json.decodeFromString<TestData>("""{"required":"x","unknown":123}""")

            result shouldBe TestData(required = "x")
        }
    }

    testSuite("encoding") {
        test("null property is omitted") {
            val data = TestData(required = "x", nullable = null, withDefault = "default")

            val output = json.encodeToString(data)

            output shouldBe """{"required":"x","withDefault":"default"}"""
        }

        test("property with default value is encoded") {
            val data = TestData(required = "x", nullable = "y", withDefault = "default")

            val output = json.encodeToString(data)

            output shouldBe """{"required":"x","nullable":"y","withDefault":"default"}"""
        }
    }
}
