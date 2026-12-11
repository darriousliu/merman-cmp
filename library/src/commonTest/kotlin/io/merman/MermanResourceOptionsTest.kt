package io.merman

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame

class MermanResourceOptionsTest {
    @Test
    fun defaultOptionsContainOnlyTheSchemaVersion() {
        assertEquals("{\"version\":4}", MermanResourceOptions().toOptionsJson())
    }

    @Test
    fun builderProducesDeterministicContractOrder() {
        val options = MermanResourceOptionsBuilder()
            .limit(MermanResourceOverrideId.MAX_LAYOUT_JSON_BYTES, 65_536)
            .limit(MermanResourceOverrideId.MAX_SVG_BYTES, 4_096)
            .profile(MermanResourceProfile.CONSTRAINED)
            .limit(MermanResourceOverrideId.MAX_SOURCE_BYTES, 1_024)
            .build()

        assertEquals(
            "{\"version\":4,\"resources\":{" +
                "\"profile\":\"constrained\"," +
                "\"limits\":{\"max_source_bytes\":1024,\"max_svg_bytes\":4096,\"max_layout_json_bytes\":65536}}}",
            options.toOptionsJson(),
        )
    }

    @Test
    fun overrideMinimumsAreEnforced() {
        assertFailsWith<IllegalArgumentException> {
            MermanResourceOptionsBuilder()
                .limit(MermanResourceOverrideId.MAX_SOURCE_BYTES, 0)
        }
    }

    @Test
    fun resourceLimitIdsPreserveKnownAndUnknownVocabulary() {
        assertSame(
            MermanResourceLimitId.MAX_SOURCE_BYTES,
            MermanResourceLimitId.fromId("max_source_bytes"),
        )
        assertSame(
            MermanResourceLimitId.MAX_LAYOUT_JSON_BYTES,
            MermanResourceLimitId.fromId("max_layout_json_bytes"),
        )
        val future = MermanResourceLimitId.fromId("future_limit")
        assertEquals("future_limit", future.id)
        assertFalse(future.isKnown)
    }
}
