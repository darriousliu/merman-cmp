package io.merman

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MermanExceptionTest {
    @Test
    fun bindingResourcePayloadPreservesUnsignedCountsLosslessly() {
        val error = MermanException(
            """{"version":1,"ok":false,"code":10,"code_name":"MERMAN_RESOURCE_LIMIT_EXCEEDED","kind":"generic","capability_id":null,"details":{"resource":{"cause":"ceiling","limit_id":"max_layout_work_units","phase":"layout_model","actual":"18446744073709551615","max":"9223372036854775808","profile":"interactive"}},"message":"layout work exceeded"}""",
        )

        assertEquals(10, error.code)
        assertEquals("MERMAN_RESOURCE_LIMIT_EXCEEDED", error.codeName)
        assertNull(error.resourceDetails)
        assertEquals("18446744073709551615", error.exactResourceDetails?.actual)
        assertEquals("9223372036854775808", error.exactResourceDetails?.max)
    }

    @Test
    fun nativeCStatusNumbersDecodeBusyReentrantAndCancelledStrictly() {
        val busy = MermanException(nativePayload(16, "busy", "busy"))
        assertEquals(16, busy.code)
        assertEquals("busy", busy.codeName)
        assertEquals(MermanErrorKind.BUSY, busy.kind)

        val reentrant = MermanException(nativePayload(14, "reentrant-call", "reentrant-call"))
        assertEquals(14, reentrant.code)
        assertEquals(MermanErrorKind.REENTRANT_CALL, reentrant.kind)

        val cancelled = MermanException(
            """{"version":1,"ok":false,"status":17,"status_name":"cancelled","kind":"generic","capability_id":null,"details":{"cancellation":{"reason":"deadline_exceeded","phase":"admission"}},"message":"operation cancelled"}""",
        )
        assertEquals(17, cancelled.code)
        assertEquals("deadline_exceeded", cancelled.cancellationDetails?.reason)
    }

    @Test
    fun webBindingReentrantNumberRemainsCompatible() {
        val error = MermanException(
            """{"version":1,"ok":false,"code":1,"code_name":"MERMAN_INVALID_ARGUMENT","kind":"reentrant-call","capability_id":null,"message":"re-entered"}""",
        )
        assertEquals(1, error.code)
        assertEquals(MermanErrorKind.REENTRANT_CALL, error.kind)
    }

    @Test
    fun contradictoryOrMixedStatusProjectionBecomesTypedInternalFailure() {
        val contradictory = MermanException(
            """{"version":1,"ok":false,"status":16,"status_name":"busy","kind":"generic","capability_id":null,"message":"bad kind"}""",
        )
        assertEquals(9, contradictory.code)
        assertEquals("MERMAN_INTERNAL_ERROR", contradictory.codeName)

        val mixed = MermanException(
            """{"version":1,"ok":false,"code":11,"code_name":"MERMAN_BUSY","status":16,"status_name":"busy","kind":"busy","capability_id":null,"message":"ambiguous"}""",
        )
        assertEquals(9, mixed.code)
    }

    private fun nativePayload(status: Int, statusName: String, kind: String): String =
        """{"version":1,"ok":false,"status":$status,"status_name":"$statusName","kind":"$kind","capability_id":null,"message":"native failure"}"""
}
