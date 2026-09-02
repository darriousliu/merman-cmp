@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.merman.internal.bridge

import io.merman.MermanTextDirection
import io.merman.MermanTextMeasureRequest
import io.merman.MermanTextMeasurementPhase
import io.merman.MermanTextMeasurer
import io.merman.MermanTextWhiteSpace
import io.merman.MermanTextWrapMode
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.pointed
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.staticCFunction
import merman.MERMAN_NATIVE_STATUS_OK
import merman.MERMAN_TEXT_MEASUREMENT_PROTOCOL_VERSION
import merman.MermanNativeSlice
import merman.MermanNativeTextMeasureCallback
import merman.MermanNativeTextMeasureRequest
import merman.MermanNativeTextMeasureResult

/**
 * Keeps a [MermanTextMeasurer] reachable for as long as the native engine holds its `user_data`.
 *
 * `staticCFunction` cannot capture state, so the measurer travels through the callback's
 * `user_data` pointer. [dispose] must run exactly once, after the engine that borrows it is closed.
 */
internal class MermanNativeTextMeasureBridge(measurer: MermanTextMeasurer) {
    private val reference: StableRef<MermanTextMeasurer> = StableRef.create(measurer)

    val userData: COpaquePointer = reference.asCPointer()

    val callback: MermanNativeTextMeasureCallback = staticCFunction(::respondToHostTextMeasurement)

    fun dispose() {
        reference.dispose()
    }
}

private fun respondToHostTextMeasurement(
    request: CPointer<MermanNativeTextMeasureRequest>?,
    outResult: CPointer<MermanNativeTextMeasureResult>?,
    userData: COpaquePointer?,
): Int {
    val result = outResult?.pointed ?: return MERMAN_NATIVE_STATUS_OK.toInt()
    result.handled = 0u
    val measurer = userData?.asStableRef<MermanTextMeasurer>()?.get()
    val decoded = request?.pointed?.let(::decodeRequest)
    if (measurer == null || decoded == null) return MERMAN_NATIVE_STATUS_OK.toInt()

    // A failed host request falls back to Merman's built-in measurement for that request only.
    val measured = runCatching { measurer.measure(decoded) }.getOrNull()
        ?: return MERMAN_NATIVE_STATUS_OK.toInt()

    result.handled = 1u
    result.result_kind = measured.resultKind
    result.width = measured.width
    result.height = measured.height
    result.length = measured.length
    result.bbox_left = measured.bboxLeft
    result.bbox_right = measured.bboxRight
    result.has_raw_width = if (measured.hasRawWidth) 1u else 0u
    result.raw_width = measured.rawWidth
    result.line_count = measured.lineCount.toULong()
    return MERMAN_NATIVE_STATUS_OK.toInt()
}

private fun decodeRequest(request: MermanNativeTextMeasureRequest): MermanTextMeasureRequest? {
    if (request.text_measurement_protocol_version !=
        MERMAN_TEXT_MEASUREMENT_PROTOCOL_VERSION.toUInt()
    ) {
        return null
    }
    val wrapMode = MermanTextWrapMode.fromCode(request.wrap_mode) ?: return null
    val direction = MermanTextDirection.fromCode(request.direction) ?: return null
    val whiteSpace = MermanTextWhiteSpace.fromCode(request.white_space) ?: return null
    val phase = MermanTextMeasurementPhase.fromCode(request.phase) ?: return null
    return MermanTextMeasureRequest(
        text = request.text.utf8OrEmpty(),
        fontFamily = request.font_family.utf8OrEmpty(),
        fontSize = request.font_size,
        fontWeight = request.font_weight.utf8OrEmpty(),
        fontStyle = request.font_style.utf8OrEmpty(),
        maxWidth = request.max_width.takeIf { request.has_max_width != ZERO_BYTE },
        lineHeight = request.line_height,
        letterSpacing = request.letter_spacing,
        wordSpacing = request.word_spacing,
        wrapMode = wrapMode,
        direction = direction,
        whiteSpace = whiteSpace,
        phase = phase,
        operation = request.operation,
    )
}

private fun MermanNativeSlice.utf8OrEmpty(): String {
    val length = len.toInt()
    if (length <= 0) return ""
    val bytes = data?.readBytes(length) ?: return ""
    return bytes.decodeToString(throwOnInvalidSequence = false)
}

private val ZERO_BYTE: UByte = 0u
