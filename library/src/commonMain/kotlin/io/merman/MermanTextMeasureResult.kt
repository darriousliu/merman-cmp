package io.merman

/**
 * A handled host text-measurement result with a protocol-complete shape.
 *
 * Keep the property names and private constructor shape stable: the Android JNI bridge reads these
 * fields directly. Use the named factories so every field required by [resultKind] is explicit.
 */
class MermanTextMeasureResult private constructor(
    val resultKind: Int,
    val width: Double,
    val height: Double,
    val length: Double,
    val lineCount: Long,
    val bboxLeft: Double,
    val bboxRight: Double,
    val rawWidth: Double,
    val hasRawWidth: Boolean,
) {
    companion object {
        /** Creates a metrics result with every required field. */
        fun metrics(
            width: Double,
            height: Double,
            lineCount: Long,
        ): MermanTextMeasureResult {
            requireNonNegativeFinite(width, "width")
            requireNonNegativeFinite(height, "height")
            require(lineCount > 0) { "lineCount must be greater than 0" }
            return MermanTextMeasureResult(
                resultKind = MermanTextMeasurementResultKind.METRICS,
                width = width,
                height = height,
                length = 0.0,
                lineCount = lineCount,
                bboxLeft = 0.0,
                bboxRight = 0.0,
                rawWidth = 0.0,
                hasRawWidth = false,
            )
        }

        /** Creates a finite scalar result. */
        fun length(length: Double): MermanTextMeasureResult {
            require(length.isFinite()) { "length must be finite" }
            return MermanTextMeasureResult(
                resultKind = MermanTextMeasurementResultKind.LENGTH,
                width = 0.0,
                height = 0.0,
                length = length,
                lineCount = 0,
                bboxLeft = 0.0,
                bboxRight = 0.0,
                rawWidth = 0.0,
                hasRawWidth = false,
            )
        }

        /** Creates a non-negative horizontal-extents result. */
        fun horizontalExtents(
            left: Double,
            right: Double,
        ): MermanTextMeasureResult {
            requireNonNegativeFinite(left, "left")
            requireNonNegativeFinite(right, "right")
            return MermanTextMeasureResult(
                resultKind = MermanTextMeasurementResultKind.HORIZONTAL_EXTENTS,
                width = 0.0,
                height = 0.0,
                length = 0.0,
                lineCount = 0,
                bboxLeft = left,
                bboxRight = right,
                rawWidth = 0.0,
                hasRawWidth = false,
            )
        }

        /** Creates wrapped metrics with an optional natural, unwrapped width. */
        fun wrappedWithRawWidth(
            width: Double,
            height: Double,
            lineCount: Long,
            rawWidth: Double? = null,
        ): MermanTextMeasureResult {
            requireNonNegativeFinite(width, "width")
            requireNonNegativeFinite(height, "height")
            require(lineCount > 0) { "lineCount must be greater than 0" }
            if (rawWidth != null) {
                requireNonNegativeFinite(rawWidth, "rawWidth")
            }
            return MermanTextMeasureResult(
                resultKind = MermanTextMeasurementResultKind.WRAPPED_WITH_RAW_WIDTH,
                width = width,
                height = height,
                length = 0.0,
                lineCount = lineCount,
                bboxLeft = 0.0,
                bboxRight = 0.0,
                rawWidth = rawWidth ?: 0.0,
                hasRawWidth = rawWidth != null,
            )
        }

        private fun requireNonNegativeFinite(value: Double, name: String) {
            require(value.isFinite()) { "$name must be finite" }
            require(value >= 0.0) { "$name must be non-negative" }
        }
    }
}
