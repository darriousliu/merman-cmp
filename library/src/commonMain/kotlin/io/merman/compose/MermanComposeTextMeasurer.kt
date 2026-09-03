package io.merman.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import io.merman.MermanTextMeasureRequest
import io.merman.MermanTextMeasureResult
import io.merman.MermanTextMeasurementOperation
import io.merman.MermanTextMeasurer
import io.merman.MermanTextWrapMode
import kotlin.math.ceil
import kotlin.math.max

/**
 * Answers Merman's text-measurement protocol with the Compose text stack that draws the diagram.
 *
 * Merman sizes every label box before the host paints anything. Without a host answer it falls back
 * to a font-agnostic estimate, which is 10-25% narrower than a real sans-serif, so labels overflow
 * their backgrounds. Measuring here with the same font stack, size, and shaper that
 * [MermanSceneCanvas] later draws with keeps the two in agreement by construction.
 *
 * Operations that only report vertical geometry are deliberately left unanswered: Merman falls back
 * per request, and its built-in vertical model already matches Mermaid. Only widths move.
 */
class MermanComposeTextMeasurer internal constructor(
    private val measurer: TextMeasurer,
) : MermanTextMeasurer {

    override fun measure(request: MermanTextMeasureRequest): MermanTextMeasureResult? =
        when (request.operation) {
            MermanTextMeasurementOperation.MEASURE -> unwrappedMetrics(request)

            MermanTextMeasurementOperation.COMPUTED_LENGTH,
            MermanTextMeasurementOperation.SIMPLE_BBOX_WIDTH,
            MermanTextMeasurementOperation.RAW_BBOX_WIDTH,
            MermanTextMeasurementOperation.TSPAN_BBOX_WIDTH,
            MermanTextMeasurementOperation.WRAP_PROBE_BBOX_WIDTH,
            MermanTextMeasurementOperation.BOUNDING_CLIENT_RECT_WIDTH,
            MermanTextMeasurementOperation.CANVAS_MEASURE_TEXT_WIDTH,
            -> MermanTextMeasureResult.length(naturalWidth(request))

            MermanTextMeasurementOperation.BBOX_X,
            MermanTextMeasurementOperation.BBOX_X_WITH_ASCII_OVERHANG,
            MermanTextMeasurementOperation.TITLE_BBOX_X,
            -> {
                // Merman's own default models this bbox as symmetric around the anchor, and
                // Compose reports advances rather than glyph outlines, so both halves are equal.
                val half = naturalWidth(request) / 2.0
                MermanTextMeasureResult.horizontalExtents(left = half, right = half)
            }

            MermanTextMeasurementOperation.MERMAID_CALCULATE_TEXT_DIMENSIONS ->
                MermanTextMeasureResult.metrics(
                    width = measureWidth(collapseSvgWhitespace(request.text), request),
                    height = simpleBBoxHeight(request),
                    lineCount = 1,
                )

            MermanTextMeasurementOperation.WRAPPED -> {
                val wrapped = wrap(request)
                MermanTextMeasureResult.metrics(
                    width = wrapped.width,
                    height = wrapped.height,
                    lineCount = wrapped.lineCount.toLong(),
                )
            }

            MermanTextMeasurementOperation.WRAPPED_WITH_RAW_WIDTH -> {
                val wrapped = wrap(request)
                MermanTextMeasureResult.wrappedWithRawWidth(
                    width = wrapped.width,
                    height = wrapped.height,
                    lineCount = wrapped.lineCount.toLong(),
                    rawWidth = wrapped.rawWidth,
                )
            }

            // Vertical-only operations keep Merman's Mermaid-parity model.
            else -> null
        }

    private fun unwrappedMetrics(request: MermanTextMeasureRequest): MermanTextMeasureResult {
        val lines = normalizedTextLines(request.text)
        return MermanTextMeasureResult.metrics(
            width = lines.maxOf { measureWidth(it, request) },
            height = lines.size * fontSize(request) * lineHeightFactor(request.wrapMode),
            lineCount = lines.size.toLong(),
        )
    }

    private fun naturalWidth(request: MermanTextMeasureRequest): Double =
        normalizedTextLines(request.text).maxOf { measureWidth(it, request) }

    private fun wrap(request: MermanTextMeasureRequest): WrappedMetrics {
        val fontSize = fontSize(request)
        val lineHeightFactor = lineHeightFactor(request.wrapMode)
        val htmlLike = request.wrapMode == MermanTextWrapMode.HTML_LIKE
        val rawLines = normalizedTextLines(request.text)
        val rawWidth = rawLines.maxOf { measureWidth(it, request) }
        val maxWidth = request.maxWidth?.takeIf { it.isFinite() && it > 0.0 }
        if (maxWidth == null || rawWidth <= maxWidth) {
            return WrappedMetrics(
                width = rawWidth,
                height = rawLines.size * fontSize * lineHeightFactor,
                lineCount = rawLines.size,
                rawWidth = rawWidth.takeIf { htmlLike },
            )
        }

        // Compose owns the line breaking so the reported box matches the text the canvas paints.
        val layout = measurer.measure(
            text = rawLines.joinToString("\n"),
            style = textStyle(request),
            softWrap = true,
            constraints = Constraints(maxWidth = ceil(maxWidth).toInt().coerceAtLeast(1)),
        )
        val lineCount = max(1, layout.lineCount)
        val widest = (0 until lineCount).maxOf { layout.multiParagraph.getLineWidth(it).toDouble() }
        return WrappedMetrics(
            // Mermaid switches an overflowing HTML label to a fixed-width table, so breakable text
            // occupies the whole configured width instead of shrinking to its longest line.
            width = if (htmlLike) max(widest, maxWidth) else widest,
            height = lineCount * fontSize * lineHeightFactor,
            lineCount = lineCount,
            rawWidth = rawWidth.takeIf { htmlLike },
        )
    }

    private fun measureWidth(text: String, request: MermanTextMeasureRequest): Double {
        if (text.isEmpty()) return 0.0
        val layout = measurer.measure(
            text = text,
            style = textStyle(request),
            softWrap = false,
            maxLines = 1,
        )
        return layout.multiParagraph.getLineWidth(0).toDouble().coerceAtLeast(0.0)
    }

    private fun textStyle(request: MermanTextMeasureRequest): TextStyle {
        val weight = request.fontWeight.sceneFontWeight()
        val style = request.fontStyle.sceneFontStyle()
        return TextStyle(
            fontSize = fontSize(request).toFloat().sp,
            fontWeight = weight,
            fontStyle = style,
            fontFamily = request.fontFamily.sceneFontFamily(weight, style),
            letterSpacing = request.letterSpacing.toFloat().sp,
        )
    }

    private fun simpleBBoxHeight(request: MermanTextMeasureRequest): Double =
        if (trimHtmlWhitespace(request.text).isEmpty()) {
            0.0
        } else {
            fontSize(request) * SVG_LINE_HEIGHT_FACTOR
        }

    private fun fontSize(request: MermanTextMeasureRequest): Double =
        if (request.fontSize.isFinite()) max(1.0, request.fontSize) else 1.0

    private fun lineHeightFactor(wrapMode: MermanTextWrapMode): Double = when (wrapMode) {
        MermanTextWrapMode.SVG_LIKE,
        MermanTextWrapMode.SVG_LIKE_SINGLE_RUN,
        -> SVG_LINE_HEIGHT_FACTOR
        MermanTextWrapMode.HTML_LIKE -> HTML_LINE_HEIGHT_FACTOR
    }

    private class WrappedMetrics(
        val width: Double,
        val height: Double,
        val lineCount: Int,
        val rawWidth: Double?,
    )

    private companion object {
        /** Merman's `svg-like` and `html-like` default line-height factors. */
        const val SVG_LINE_HEIGHT_FACTOR = 1.1
        const val HTML_LINE_HEIGHT_FACTOR = 1.5
    }
}

/**
 * Remembers a [MermanTextMeasurer] backed by the current composition's font resolver.
 *
 * Measurement runs in Merman's own coordinate space, so the density is fixed at 1: a request for
 * `font-size: 14` is measured as 14 scene units, exactly the size [MermanSceneCanvas] resolves for
 * the same run before the viewport fit transform scales it.
 */
@Composable
fun rememberMermanTextMeasurer(cacheSize: Int = 256): MermanTextMeasurer {
    val fontFamilyResolver = LocalFontFamilyResolver.current
    return remember(fontFamilyResolver, cacheSize) {
        MermanComposeTextMeasurer(
            TextMeasurer(
                defaultFontFamilyResolver = fontFamilyResolver,
                defaultDensity = Density(density = 1f, fontScale = 1f),
                defaultLayoutDirection = LayoutDirection.Ltr,
                cacheSize = cacheSize,
            ),
        )
    }
}

/**
 * Splits a label the way Merman does before measuring: `<br>` variants and newlines start a line,
 * and trailing blank lines are dropped so a Mermaid block scalar does not inflate the height.
 */
private fun normalizedTextLines(text: String): List<String> {
    val lines = BR_PATTERN.replace(text, "\n").split('\n').toMutableList()
    while (lines.size > 1 && trimHtmlWhitespace(lines.last()).isEmpty()) {
        lines.removeAt(lines.size - 1)
    }
    return if (lines.isEmpty()) listOf("") else lines
}

/** Mirrors SVG's whitespace handling: runs collapse to one space, and the edges are dropped. */
private fun collapseSvgWhitespace(text: String): String {
    val collapsed = StringBuilder(text.length)
    var pendingSpace = false
    text.forEach { character ->
        if (character == ' ' || character == '\t' || character == '\r' || character == '\n') {
            pendingSpace = collapsed.isNotEmpty()
        } else {
            if (pendingSpace) {
                collapsed.append(' ')
                pendingSpace = false
            }
            collapsed.append(character)
        }
    }
    return collapsed.toString()
}

private fun trimHtmlWhitespace(text: String): String =
    text.trim('\t', '\n', '\u000C', '\r', ' ')

/** Mirrors Mermaid's `lineBreakRegex`, which allows ASCII whitespace only before `/` or `>`. */
private val BR_PATTERN = Regex("<br[ \\t\\r\\n]*/?>", RegexOption.IGNORE_CASE)
