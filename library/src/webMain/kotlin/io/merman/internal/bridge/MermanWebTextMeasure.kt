@file:OptIn(ExperimentalWasmJsInterop::class)

package io.merman.internal.bridge

import io.merman.MermanTextDirection
import io.merman.MermanTextMeasureRequest
import io.merman.MermanTextMeasureResult
import io.merman.MermanTextMeasurementOperation
import io.merman.MermanTextMeasurementPhase
import io.merman.MermanTextMeasurementResultKind
import io.merman.MermanTextMeasurer
import io.merman.MermanTextWhiteSpace
import io.merman.MermanTextWrapMode
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

/**
 * Adapts a Kotlin [MermanTextMeasurer] to the Web transport's host text-measurement callback.
 *
 * The WASM binding hands the request over as a plain JS record of the protocol's external names and
 * reads the answer back the same way, so both directions are translated field by field here.
 * Returning `handled: false` lets Merman fall back to its built-in measurement for that request.
 */
internal fun MermanTextMeasurer.asWebCallback(): (JsAny) -> JsAny = { request ->
    val decoded = decodeWebTextMeasureRequest(request)
    val measured = decoded?.let { runCatching { measure(it) }.getOrNull() }
    measured?.let(::encodeWebTextMeasureResult) ?: unhandledWebTextMeasureResult()
}

private fun decodeWebTextMeasureRequest(request: JsAny): MermanTextMeasureRequest? {
    val operation = MermanTextMeasurementOperation.ALL.firstOrNull {
        MermanTextMeasurementOperation.externalName(it) == webTextMeasureOperation(request)
    } ?: return null
    val phase = MermanTextMeasurementPhase.entries
        .firstOrNull { it.externalName == webTextMeasurePhase(request) } ?: return null
    val wrapMode = MermanTextWrapMode.entries
        .firstOrNull { it.externalName == webTextMeasureWrapMode(request) } ?: return null
    val direction = MermanTextDirection.entries
        .firstOrNull { it.externalName == webTextMeasureDirection(request) } ?: return null
    val whiteSpace = MermanTextWhiteSpace.entries
        .firstOrNull { it.externalName == webTextMeasureWhiteSpace(request) } ?: return null
    return MermanTextMeasureRequest(
        text = webTextMeasureText(request),
        fontFamily = webTextMeasureFontFamily(request),
        fontSize = webTextMeasureFontSize(request),
        fontWeight = webTextMeasureFontWeight(request),
        fontStyle = webTextMeasureFontStyle(request),
        maxWidth = webTextMeasureMaxWidth(request).takeIf { webTextMeasureHasMaxWidth(request) },
        lineHeight = webTextMeasureLineHeight(request),
        letterSpacing = webTextMeasureLetterSpacing(request),
        wordSpacing = webTextMeasureWordSpacing(request),
        wrapMode = wrapMode,
        direction = direction,
        whiteSpace = whiteSpace,
        phase = phase,
        operation = operation,
    )
}

private fun encodeWebTextMeasureResult(result: MermanTextMeasureResult): JsAny =
    when (result.resultKind) {
        MermanTextMeasurementResultKind.METRICS -> webTextMetricsResult(
            width = result.width,
            height = result.height,
            lineCount = result.lineCount.toDouble(),
        )
        MermanTextMeasurementResultKind.LENGTH -> webTextLengthResult(result.length)
        MermanTextMeasurementResultKind.HORIZONTAL_EXTENTS -> webTextExtentsResult(
            bboxLeft = result.bboxLeft,
            bboxRight = result.bboxRight,
        )
        MermanTextMeasurementResultKind.WRAPPED_WITH_RAW_WIDTH -> webTextWrappedResult(
            width = result.width,
            height = result.height,
            lineCount = result.lineCount.toDouble(),
            rawWidth = result.rawWidth,
            hasRawWidth = result.hasRawWidth,
        )
        else -> unhandledWebTextMeasureResult()
    }

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureOperation(request: JsAny): String = js("request.operation")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasurePhase(request: JsAny): String = js("request.phase")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureWrapMode(request: JsAny): String = js("request.wrap_mode")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureDirection(request: JsAny): String = js("request.direction")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureWhiteSpace(request: JsAny): String = js("request.white_space")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureText(request: JsAny): String = js("request.text")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureFontFamily(request: JsAny): String =
    js("request.font_family == null ? '' : request.font_family")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureFontWeight(request: JsAny): String =
    js("request.font_weight == null ? 'normal' : request.font_weight")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureFontStyle(request: JsAny): String =
    js("request.font_style == null ? 'normal' : request.font_style")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureFontSize(request: JsAny): Double = js("request.font_size")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureHasMaxWidth(request: JsAny): Boolean =
    js("request.has_max_width === true && request.max_width != null")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureMaxWidth(request: JsAny): Double = js("request.max_width")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureLineHeight(request: JsAny): Double =
    js("request.line_height == null ? 0 : request.line_height")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureLetterSpacing(request: JsAny): Double =
    js("request.letter_spacing == null ? 0 : request.letter_spacing")

@Suppress("UNUSED_PARAMETER")
private fun webTextMeasureWordSpacing(request: JsAny): Double =
    js("request.word_spacing == null ? 0 : request.word_spacing")

@Suppress("UNUSED_PARAMETER")
private fun webTextMetricsResult(width: Double, height: Double, lineCount: Double): JsAny =
    js("({ kind: 'metrics', width: width, height: height, line_count: lineCount })")

@Suppress("UNUSED_PARAMETER")
private fun webTextLengthResult(length: Double): JsAny =
    js("({ kind: 'length', length: length })")

@Suppress("UNUSED_PARAMETER")
private fun webTextExtentsResult(bboxLeft: Double, bboxRight: Double): JsAny =
    js("({ kind: 'horizontal-extents', bbox_left: bboxLeft, bbox_right: bboxRight })")

@Suppress("UNUSED_PARAMETER")
private fun webTextWrappedResult(
    width: Double,
    height: Double,
    lineCount: Double,
    rawWidth: Double,
    hasRawWidth: Boolean,
): JsAny = js(
    "({ kind: 'wrapped-with-raw-width', width: width, height: height, " +
        "line_count: lineCount, raw_width: hasRawWidth ? rawWidth : null })",
)

private fun unhandledWebTextMeasureResult(): JsAny = js("({ handled: false })")
