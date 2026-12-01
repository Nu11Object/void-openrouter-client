package com.nullo.voidapp.core.data.chat.data.mapper

import com.nullo.voidapp.core.data.chat.data.dto.image.ImageReferenceDto
import com.nullo.voidapp.core.data.chat.data.dto.image.ImageReferenceUrlDto
import com.nullo.voidapp.core.data.chat.generatedImage
import com.nullo.voidapp.core.data.chat.imageResponse
import com.nullo.voidapp.core.model.ImageAttachment
import com.nullo.voidapp.core.model.imagemodel.ImageParameter
import com.nullo.voidapp.core.model.imagemodel.ImageParameterValue
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

val ImageMapperTest by testSuite {

    testSuite("buildImageGenerationRequest") {

        test("each ImageParameter maps from Text or Number into the matching DTO field") {
            val request = buildImageGenerationRequest(
                modelId = "test/model",
                prompt = "A cat",
                referenceImages = emptyList(),
                parameters = mapOf(
                    ImageParameter.N to ImageParameterValue.Number(3.0),
                    ImageParameter.RESOLUTION to ImageParameterValue.Text("high"),
                    ImageParameter.ASPECT_RATIO to ImageParameterValue.Text("16:9"),
                    ImageParameter.SIZE to ImageParameterValue.Text("1024x1024"),
                    ImageParameter.QUALITY to ImageParameterValue.Text("hd"),
                    ImageParameter.OUTPUT_FORMAT to ImageParameterValue.Text("png"),
                    ImageParameter.BACKGROUND to ImageParameterValue.Text("transparent"),
                    ImageParameter.OUTPUT_COMPRESSION to ImageParameterValue.Number(80.0),
                    ImageParameter.SEED to ImageParameterValue.Number(123.0)
                )
            )

            request.model shouldBe "test/model"
            request.prompt shouldBe "A cat"
            request.n shouldBe 3
            request.resolution shouldBe "high"
            request.aspectRatio shouldBe "16:9"
            request.size shouldBe "1024x1024"
            request.quality shouldBe "hd"
            request.outputFormat shouldBe "png"
            request.background shouldBe "transparent"
            request.outputCompression shouldBe 80
            request.seed shouldBe 123
        }

        test("Number values for n, seed and outputCompression become Int") {
            val request = buildImageGenerationRequest(
                modelId = "test/model",
                prompt = "A cat",
                referenceImages = emptyList(),
                parameters = mapOf(
                    ImageParameter.N to ImageParameterValue.Number(2.7),
                    ImageParameter.SEED to ImageParameterValue.Number(42.9),
                    ImageParameter.OUTPUT_COMPRESSION to ImageParameterValue.Number(95.1)
                )
            )

            request.n shouldBe 2
            request.seed shouldBe 42
            request.outputCompression shouldBe 95
        }

        test("a value of the wrong type for a parameter is ignored") {
            val request = buildImageGenerationRequest(
                modelId = "test/model",
                prompt = "A cat",
                referenceImages = emptyList(),
                parameters = mapOf(
                    ImageParameter.N to ImageParameterValue.Text("not-a-number"),
                    ImageParameter.RESOLUTION to ImageParameterValue.Number(1.0)
                )
            )

            request.n.shouldBeNull()
            request.resolution.shouldBeNull()
        }

        test("empty parameters give all nulls") {
            val request = buildImageGenerationRequest(
                modelId = "test/model",
                prompt = "A cat",
                referenceImages = emptyList(),
                parameters = emptyMap()
            )

            request.n.shouldBeNull()
            request.resolution.shouldBeNull()
            request.aspectRatio.shouldBeNull()
            request.size.shouldBeNull()
            request.quality.shouldBeNull()
            request.outputFormat.shouldBeNull()
            request.background.shouldBeNull()
            request.outputCompression.shouldBeNull()
            request.seed.shouldBeNull()
        }

        test("empty referenceImages give inputReferences null") {
            val request = buildImageGenerationRequest(
                modelId = "test/model",
                prompt = "A cat",
                referenceImages = emptyList(),
                parameters = emptyMap()
            )

            request.inputReferences.shouldBeNull()
        }

        test("non-empty referenceImages give wrapped references in the same order") {
            val request = buildImageGenerationRequest(
                modelId = "test/model",
                prompt = "A cat",
                referenceImages = listOf("data:image/png;base64,aaa", "data:image/jpeg;base64,bbb"),
                parameters = emptyMap()
            )

            request.inputReferences shouldBe listOf(
                ImageReferenceDto(imageUrl = ImageReferenceUrlDto("data:image/png;base64,aaa")),
                ImageReferenceDto(imageUrl = ImageReferenceUrlDto("data:image/jpeg;base64,bbb"))
            )
        }
    }

    testSuite("toDomain") {

        test("saveImage is called once per image in order with decoded bytes and the media type") {
            val saved = mutableListOf<Pair<String, String>>()
            val saveImage: suspend (ByteArray, String) -> ImageAttachment = { bytes, mimeType ->
                saved += bytes.decodeToString() to mimeType
                ImageAttachment("saved-${bytes.decodeToString()}.png", mimeType)
            }

            val result = imageResponse(
                listOf(
                    generatedImage("aGVsbG8=", "image/png"),
                    generatedImage("d29ybGQ=", "image/jpeg")
                )
            ).toDomain(messageId = 42, saveImage = saveImage)

            saved shouldBe listOf("hello" to "image/png", "world" to "image/jpeg")
            result.id shouldBe 42
            result.images shouldBe listOf(
                ImageAttachment("saved-hello.png", "image/png"),
                ImageAttachment("saved-world.png", "image/jpeg")
            )
        }

        test("missing mediaType falls back to image/png") {
            val savedMimeTypes = mutableListOf<String>()
            val saveImage: suspend (ByteArray, String) -> ImageAttachment = { _, mimeType ->
                savedMimeTypes += mimeType
                ImageAttachment("saved.png", mimeType)
            }

            imageResponse(listOf(generatedImage(mediaType = null)))
                .toDomain(messageId = 1, saveImage = saveImage)

            savedMimeTypes shouldBe listOf("image/png")
        }

        test("empty data gives empty images and no saves") {
            val saveCalls = mutableListOf<Pair<ByteArray, String>>()
            val saveImage: suspend (ByteArray, String) -> ImageAttachment = { bytes, mimeType ->
                saveCalls += bytes to mimeType
                ImageAttachment("x.png", mimeType)
            }

            val result = imageResponse(emptyList()).toDomain(messageId = 1, saveImage = saveImage)

            saveCalls.shouldBeEmpty()
            result.images.shouldBeEmpty()
        }
    }
}
