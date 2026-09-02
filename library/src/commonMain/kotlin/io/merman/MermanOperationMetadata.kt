package io.merman

import io.merman.internal.parseMermanJsonObjectOrNull
import kotlinx.serialization.json.JsonObject

/** Typed schema-1 metadata returned with every operation result. */
data class MermanOperationMetadata(
    val version: Int,
    val operationId: String,
    val mediaType: String,
    val runtimePolicy: String,
    val byteLength: Long,
    val outputPlan: MermanOutputPlan?,
    val rawJson: String,
) {
    /**
     * Complete metadata document, including fields unknown to this SDK version.
     *
     * Compose Multiplatform API note: this is a kotlinx.serialization [JsonObject], replacing the
     * Android-only `org.json.JSONObject` returned by the original Android binding.
     */
    val jsonObject: JsonObject
        get() = checkNotNull(parseMermanJsonObjectOrNull(rawJson)) {
            "Validated Merman operation metadata is no longer a JSON object"
        }
}

/** Open output-plan vocabulary carried by [MermanOperationMetadata]. */
abstract class MermanOutputPlan internal constructor() {
    abstract val kind: String
}

/** Effective raster dimensions after resource-limit planning. */
data class MermanRasterOutputPlan(
    val requestedWidthPx: Double,
    val requestedHeightPx: Double,
    val widthPx: Int,
    val heightPx: Int,
    val requestedScale: Double,
    val effectiveScale: Double,
    val limited: Boolean,
) : MermanOutputPlan() {
    override val kind: String = "raster"
}

/** Effective rasterization budget for SVG filter groups embedded in a PDF. */
data class MermanPdfFilterImagesOutputPlan(
    val filteredGroups: Long,
    val requestedScale: Double,
    val effectiveScale: Double,
    val requestedImagePixels: Long,
    val effectiveImagePixels: Long,
    val limited: Boolean,
) : MermanOutputPlan() {
    override val kind: String = "pdf-filter-images"
}

/** Future output-plan kind preserved without forcing exhaustive source switches. */
data class MermanUnknownOutputPlan(
    override val kind: String,
    val rawJson: String,
) : MermanOutputPlan() {
    /**
     * Compose Multiplatform API note: this is a kotlinx.serialization [JsonObject], replacing the
     * Android-only `org.json.JSONObject` returned by the original Android binding.
     */
    val jsonObject: JsonObject
        get() = checkNotNull(parseMermanJsonObjectOrNull(rawJson)) {
            "Validated Merman output plan is no longer a JSON object"
        }
}
