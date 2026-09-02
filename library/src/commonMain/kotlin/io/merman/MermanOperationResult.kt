package io.merman

import io.merman.internal.decodeMermanOperationMetadata

/** Complete binary-safe result envelope returned by a catalog operation. */
class MermanOperationResult internal constructor(
    val operationId: String,
    val mediaType: String,
    val data: ByteArray,
    metadataJson: String,
) {
    val metadata: MermanOperationMetadata = decodeMermanOperationMetadata(metadataJson)

    init {
        if (metadata.operationId != operationId) {
            throw MermanException.internalContract(
                "Merman result operation ID does not match its metadata",
            )
        }
        if (metadata.mediaType != mediaType) {
            throw MermanException.internalContract(
                "Merman result media type does not match its metadata",
            )
        }
        if (metadata.byteLength != data.size.toLong()) {
            throw MermanException.internalContract(
                "Merman result byte length does not match its metadata",
            )
        }
    }

    /** Decodes a textual SVG, ASCII, or JSON result using strict UTF-8 validation. */
    val utf8Text: String
        get() = try {
            data.decodeToString(throwOnInvalidSequence = true)
        } catch (_: Exception) {
            throw MermanException.internalContract(
                "Merman operation result data is not valid UTF-8",
            )
        }
}
