package io.merman

import io.merman.internal.decodeMermanOperationMetadata
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlinx.serialization.json.JsonPrimitive

class MermanOperationResultTest {
    @Test
    fun metadataAndUtf8TextDecodeWithoutPlatformApis() {
        val bytes = "雪だるま ☃".encodeToByteArray()
        val result = MermanOperationResult(
            operationId = "svg",
            mediaType = "image/svg+xml",
            data = bytes,
            metadataJson = metadataJson(byteLength = bytes.size),
        )

        assertEquals("雪だるま ☃", result.utf8Text)
        assertEquals("svg", result.metadata.operationId)
        assertEquals(
            "future-value",
            (result.metadata.jsonObject["future_field"] as JsonPrimitive).content,
        )
        val plan = assertIs<MermanRasterOutputPlan>(result.metadata.outputPlan)
        assertEquals(640, plan.widthPx)
        assertEquals(0.5, plan.effectiveScale)
    }

    @Test
    fun utf8TextRejectsMalformedInput() {
        val bytes = byteArrayOf(0xC3.toByte(), 0x28)
        val result = MermanOperationResult(
            operationId = "svg",
            mediaType = "image/svg+xml",
            data = bytes,
            metadataJson = metadataJson(byteLength = bytes.size),
        )

        val error = assertFailsWith<MermanException> { result.utf8Text }
        assertEquals(9, error.code)
        assertEquals("MERMAN_INTERNAL_ERROR", error.codeName)
    }

    @Test
    fun resultEnvelopeRejectsMetadataLengthMismatch() {
        val error = assertFailsWith<MermanException> {
            MermanOperationResult(
                operationId = "svg",
                mediaType = "image/svg+xml",
                data = byteArrayOf(1),
                metadataJson = metadataJson(byteLength = 2),
            )
        }
        assertEquals(9, error.code)
    }

    @Test
    fun metadataRequiresJsonIntegersRatherThanNumericStrings() {
        val error = assertFailsWith<MermanException> {
            decodeMermanOperationMetadata(
                metadataJson(byteLength = 0).replace("\"byte_length\":0", "\"byte_length\":\"0\""),
            )
        }
        assertEquals("Merman operation metadata field `byte_length` must be a JSON integer", error.message)
    }

    private fun metadataJson(byteLength: Int): String =
        """{"version":1,"operation_id":"svg","media_type":"image/svg+xml","runtime_policy":"strict","byte_length":$byteLength,"output_plan":{"kind":"raster","requested_width_px":1280.0,"requested_height_px":720.0,"width_px":640,"height_px":360,"requested_scale":1.0,"effective_scale":0.5,"limited":true},"future_field":"future-value"}"""
}
