package io.merman

import io.merman.internal.MERMAN_REQUIRED_PAYLOAD_SCHEMA_VERSIONS
import io.merman.internal.MermanBindingConstructorResourceLimitSpec
import io.merman.internal.parseMermanJsonObjectOrNull
import io.merman.internal.strictBoolean
import io.merman.internal.strictLong
import io.merman.internal.strictNonEmptyString
import io.merman.internal.strictString
import io.merman.internal.unsignedDecimal
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** Compatibility projection for resource counts that fit a signed [Long]. */
data class MermanResourceErrorDetails(
    val cause: String,
    val limitId: String,
    val phase: String,
    val actual: Long,
    val max: Long,
    val profile: String,
)

/** Lossless projection for native unsigned 64-bit resource counts. */
data class MermanExactResourceErrorDetails(
    val cause: String,
    val limitId: String,
    val phase: String,
    val actual: String,
    val max: String,
    val profile: String,
)

private data class ParsedResourceErrorDetails(
    val exact: MermanExactResourceErrorDetails,
    val compatible: MermanResourceErrorDetails?,
)

private data class DecodedMermanErrorMessage(
    val message: String,
    val payload: JsonObject?,
    val localCode: Int?,
    val localCodeName: String?,
)

private enum class MermanStatusDomain { BINDING, NATIVE_C }

private data class MermanStatusProjection(
    val domain: MermanStatusDomain,
    val code: Int,
    val codeName: String,
)

data class MermanDiagnosticSpan(
    val start: Long,
    val end: Long,
    val kind: String,
)

data class MermanDiagnosticErrorDetails(
    val code: String,
    val span: MermanDiagnosticSpan?,
    val field: String?,
    val diagramType: String?,
)

data class MermanIconRegistryErrorDetails(
    val kindId: String,
    val packIndex: Long?,
    val registrationName: String?,
)

data class MermanCancelledDetails(
    val reason: String,
    val phase: String,
)

/** A typed failure decoded from an Android/Web binding or native-C transport payload. */
class MermanException private constructor(
    rawMessage: String,
    payload: JsonObject?,
    localCode: Int?,
    localCodeName: String?,
    localResourceDetails: MermanResourceErrorDetails?,
    localDiagnosticDetails: MermanDiagnosticErrorDetails?,
    localIconRegistryDetails: MermanIconRegistryErrorDetails?,
) : RuntimeException(payload?.strictNonEmptyString("message") ?: rawMessage) {
    private constructor(decoded: DecodedMermanErrorMessage) : this(
        rawMessage = decoded.message,
        payload = decoded.payload,
        localCode = decoded.localCode,
        localCodeName = decoded.localCodeName,
        localResourceDetails = null,
        localDiagnosticDetails = null,
        localIconRegistryDetails = null,
    )

    /**
     * Creates a failure from a transport error string. Object-looking malformed JSON is converted
     * to a typed internal-contract failure instead of being accepted as an unstructured message.
     */
    constructor(message: String) : this(decodeErrorMessage(message))

    /** Binding `code`, or native-C `status`, depending on the decoded payload. */
    val code: Int? = payload?.statusProjection()?.code ?: localCode

    /** Binding `code_name`, or native-C `status_name`, depending on the decoded payload. */
    val codeName: String? = payload?.statusProjection()?.codeName ?: localCodeName

    val kind: MermanErrorKind = MermanErrorKind.fromWireName(payload?.strictString("kind"))
    val capabilityId: String? = payload?.strictNonEmptyString("capability_id")

    private val parsedResourceDetails = payload?.let(::parseResourceDetails)
    val exactResourceDetails: MermanExactResourceErrorDetails? =
        parsedResourceDetails?.exact ?: localResourceDetails?.toExactResourceDetails()
    val resourceDetails: MermanResourceErrorDetails? =
        parsedResourceDetails?.compatible ?: localResourceDetails
    val diagnosticDetails: MermanDiagnosticErrorDetails? =
        payload?.let(::parseDiagnosticDetails) ?: localDiagnosticDetails
    val iconRegistryDetails: MermanIconRegistryErrorDetails? =
        payload?.let(::parseIconRegistryDetails) ?: localIconRegistryDetails
    val cancellationDetails: MermanCancelledDetails? = payload?.let(::parseCancellationDetails)

    internal companion object {
        private const val INTERNAL_ERROR_CODE = 9
        private const val INTERNAL_ERROR_CODE_NAME = "MERMAN_INTERNAL_ERROR"
        private const val RESOURCE_LIMIT_ERROR_CODE = 10
        private const val RESOURCE_LIMIT_ERROR_CODE_NAME = "MERMAN_RESOURCE_LIMIT_EXCEEDED"
        private const val INVALID_NATIVE_ERROR_MESSAGE =
            "Merman transport returned an invalid error payload"

        /** Android and Web use the binding-result status projection. */
        private val BINDING_STATUS_CODE_NAMES = mapOf(
            1 to "MERMAN_INVALID_ARGUMENT",
            2 to "MERMAN_UTF8_ERROR",
            3 to "MERMAN_OPTIONS_JSON_ERROR",
            4 to "MERMAN_NO_DIAGRAM",
            5 to "MERMAN_PARSE_ERROR",
            6 to "MERMAN_RENDER_ERROR",
            7 to "MERMAN_UNSUPPORTED_OPERATION",
            8 to "MERMAN_PANIC",
            9 to "MERMAN_INTERNAL_ERROR",
            10 to "MERMAN_RESOURCE_LIMIT_EXCEEDED",
            11 to "MERMAN_BUSY",
            12 to "MERMAN_CANCELLED",
        )

        /** Native ABI 3 uses a wider status space and lowercase `status_name` values. */
        private val NATIVE_STATUS_CODE_NAMES = mapOf(
            1 to "invalid-argument",
            2 to "utf8-error",
            3 to "options-json-error",
            4 to "no-diagram",
            5 to "parse-error",
            6 to "render-error",
            7 to "unsupported-operation",
            8 to "panic",
            9 to "internal-error",
            10 to "resource-limit-exceeded",
            11 to "abi-mismatch",
            12 to "abi-layout-mismatch",
            13 to "callback-error",
            14 to "reentrant-call",
            15 to "invalid-engine",
            16 to "busy",
            17 to "cancelled",
        )

        private val CANCELLATION_REASONS = setOf("requested", "deadline_exceeded")
        private val CANCELLATION_PHASE_PATTERN = Regex("^[a-z][a-z0-9_-]{0,63}$")

        fun iconPackCountLimit(
            limit: MermanBindingConstructorResourceLimitSpec,
            actual: Long,
        ): MermanException = MermanException(
            rawMessage = "icon pack count exceeds the fixed registry ceiling",
            payload = null,
            localCode = RESOURCE_LIMIT_ERROR_CODE,
            localCodeName = RESOURCE_LIMIT_ERROR_CODE_NAME,
            localResourceDetails = MermanResourceErrorDetails(
                cause = "ceiling",
                limitId = limit.id,
                phase = limit.phase,
                actual = actual,
                max = limit.value,
                profile = "constructor-fixed",
            ),
            localDiagnosticDetails = null,
            localIconRegistryDetails = MermanIconRegistryErrorDetails(
                kindId = "resource_limit_exceeded",
                packIndex = null,
                registrationName = null,
            ),
        )

        fun internalContract(message: String): MermanException = localTyped(
            message = message,
            code = INTERNAL_ERROR_CODE,
            codeName = INTERNAL_ERROR_CODE_NAME,
        )

        /** Used by platform actuals for an API that the selected transport cannot expose. */
        fun unsupportedOperation(message: String): MermanException = localTyped(
            message = message,
            code = 7,
            codeName = "MERMAN_UNSUPPORTED_OPERATION",
        )

        private fun localTyped(message: String, code: Int, codeName: String) = MermanException(
            rawMessage = message,
            payload = null,
            localCode = code,
            localCodeName = codeName,
            localResourceDetails = null,
            localDiagnosticDetails = null,
            localIconRegistryDetails = null,
        )

        private fun decodeErrorMessage(message: String): DecodedMermanErrorMessage {
            val looksLikeJsonObject = message.dropWhile(Char::isWhitespace).startsWith('{')
            val payload = parseMermanJsonObjectOrNull(message)
            if (payload == null) {
                return if (looksLikeJsonObject) invalidNativeErrorMessage() else {
                    DecodedMermanErrorMessage(message, null, null, null)
                }
            }
            return if (isValidNativeErrorPayload(payload)) {
                DecodedMermanErrorMessage(message, payload, null, null)
            } else {
                invalidNativeErrorMessage()
            }
        }

        private fun invalidNativeErrorMessage() = DecodedMermanErrorMessage(
            message = INVALID_NATIVE_ERROR_MESSAGE,
            payload = null,
            localCode = INTERNAL_ERROR_CODE,
            localCodeName = INTERNAL_ERROR_CODE_NAME,
        )

        private fun isValidNativeErrorPayload(payload: JsonObject): Boolean {
            if (
                payload.strictInt("version") !=
                MERMAN_REQUIRED_PAYLOAD_SCHEMA_VERSIONS["binding-result"] ||
                payload.strictBoolean("ok") != false
            ) {
                return false
            }
            val status = payload.statusProjection() ?: return false
            val kind = payload.strictString("kind") ?: return false
            if (!payload.containsKey("capability_id")) return false
            val capabilityId = when (val value = payload["capability_id"]) {
                JsonNull -> null
                else -> payload.strictNonEmptyString("capability_id") ?: return false
            }
            if (payload.strictString("message") == null) return false
            if (!hasValidKindRelation(status, kind, capabilityId)) return false
            return hasValidDetailsRelation(payload, status, kind, capabilityId)
        }

        /** Rejects mixed or partial binding/native status projections. */
        private fun JsonObject.statusProjection(): MermanStatusProjection? {
            val hasBinding = containsKey("code") || containsKey("code_name")
            val hasNative = containsKey("status") || containsKey("status_name")
            if (hasBinding == hasNative) return null
            return if (hasBinding) {
                val code = strictInt("code") ?: return null
                val name = strictString("code_name") ?: return null
                if (BINDING_STATUS_CODE_NAMES[code] != name) return null
                MermanStatusProjection(MermanStatusDomain.BINDING, code, name)
            } else {
                val code = strictInt("status") ?: return null
                val name = strictString("status_name") ?: return null
                if (NATIVE_STATUS_CODE_NAMES[code] != name) return null
                MermanStatusProjection(MermanStatusDomain.NATIVE_C, code, name)
            }
        }

        private fun hasValidKindRelation(
            status: MermanStatusProjection,
            kind: String,
            capabilityId: String?,
        ): Boolean = when (kind) {
            "generic" -> capabilityId == null && when (status.domain) {
                MermanStatusDomain.BINDING -> status.code != 11
                MermanStatusDomain.NATIVE_C -> status.code != 14 && status.code != 16
            }
            "unknown-operation" -> status.code == 7 && capabilityId == null
            "missing-capability" -> status.code == 7 && capabilityId != null
            "busy" -> isBusy(status) && capabilityId == null
            "reentrant-call" -> isReentrant(status) && capabilityId == null
            else -> false
        }

        private fun hasValidDetailsRelation(
            payload: JsonObject,
            status: MermanStatusProjection,
            kind: String,
            capabilityId: String?,
        ): Boolean {
            val details = if (payload.containsKey("details")) {
                payload["details"] as? JsonObject ?: return false
            } else {
                null
            }
            val hasResource = details?.containsKey("resource") == true
            val hasDiagnostic = details?.containsKey("diagnostic") == true
            val hasIconRegistry = details?.containsKey("icon_registry") == true
            val hasCancellation = details?.containsKey("cancellation") == true
            if (hasResource && parseResourceDetails(payload) == null) return false
            if (hasDiagnostic && parseDiagnosticDetails(payload) == null) return false
            if (hasIconRegistry && parseIconRegistryDetails(payload) == null) return false
            if (hasCancellation && parseCancellationDetails(payload) == null) return false
            if (hasResource && (!isResourceLimit(status) || kind != "generic")) return false
            if (isResourceLimit(status) && !hasResource) return false
            if (hasIconRegistry && capabilityId != null) return false
            return if (isCancelled(status)) {
                kind == "generic" &&
                    capabilityId == null &&
                    hasCancellation &&
                    !hasResource &&
                    !hasDiagnostic &&
                    !hasIconRegistry
            } else {
                !hasCancellation
            }
        }

        private fun isResourceLimit(status: MermanStatusProjection) = status.code == 10

        private fun isBusy(status: MermanStatusProjection) = when (status.domain) {
            MermanStatusDomain.BINDING -> status.code == 11
            MermanStatusDomain.NATIVE_C -> status.code == 16
        }

        private fun isReentrant(status: MermanStatusProjection) = when (status.domain) {
            MermanStatusDomain.BINDING -> status.code == 1
            MermanStatusDomain.NATIVE_C -> status.code == 14
        }

        private fun isCancelled(status: MermanStatusProjection) = when (status.domain) {
            MermanStatusDomain.BINDING -> status.code == 12
            MermanStatusDomain.NATIVE_C -> status.code == 17
        }

        private fun JsonObject.strictInt(key: String): Int? =
            strictLong(key)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

        private fun parseResourceDetails(payload: JsonObject): ParsedResourceErrorDetails? {
            val resource = (payload["details"] as? JsonObject)?.get("resource") as? JsonObject
                ?: return null
            val cause = resource.strictNonEmptyString("cause") ?: return null
            val limitId = resource.strictNonEmptyString("limit_id") ?: return null
            val phase = resource.strictNonEmptyString("phase") ?: return null
            val actual = resource.unsignedDecimal("actual") ?: return null
            val max = resource.unsignedDecimal("max") ?: return null
            val profile = resource.strictNonEmptyString("profile") ?: return null
            return ParsedResourceErrorDetails(
                exact = MermanExactResourceErrorDetails(cause, limitId, phase, actual, max, profile),
                compatible = actual.toLongOrNull()?.let { actualLong ->
                    max.toLongOrNull()?.let { maxLong ->
                        MermanResourceErrorDetails(
                            cause,
                            limitId,
                            phase,
                            actualLong,
                            maxLong,
                            profile,
                        )
                    }
                },
            )
        }

        private fun MermanResourceErrorDetails.toExactResourceDetails() =
            MermanExactResourceErrorDetails(
                cause = cause,
                limitId = limitId,
                phase = phase,
                actual = actual.toString(),
                max = max.toString(),
                profile = profile,
            )

        private fun parseDiagnosticDetails(payload: JsonObject): MermanDiagnosticErrorDetails? {
            val diagnostic = (payload["details"] as? JsonObject)?.get("diagnostic") as? JsonObject
                ?: return null
            val code = diagnostic.strictNonEmptyString("code") ?: return null
            val span = when (val value = diagnostic["span"]) {
                null, JsonNull -> null
                is JsonObject -> {
                    val start = value.strictLong("start")?.takeIf { it >= 0 } ?: return null
                    val end = value.strictLong("end")?.takeIf { it >= start } ?: return null
                    val spanKind = value.strictNonEmptyString("kind")?.takeIf {
                        it == "exact" || it == "insertion-point" || it == "fallback"
                    } ?: return null
                    if (spanKind == "insertion-point" && end != start) return null
                    MermanDiagnosticSpan(start, end, spanKind)
                }
                else -> return null
            }
            val field = diagnostic.optionalStrictString("field") ?: return null
            val diagramType = diagnostic.optionalStrictString("diagram_type") ?: return null
            return MermanDiagnosticErrorDetails(
                code = code,
                span = span,
                field = field.value,
                diagramType = diagramType.value,
            )
        }

        private fun parseIconRegistryDetails(payload: JsonObject): MermanIconRegistryErrorDetails? {
            val iconRegistry =
                (payload["details"] as? JsonObject)?.get("icon_registry") as? JsonObject
                    ?: return null
            val kindId = iconRegistry.strictNonEmptyString("kind_id") ?: return null
            val packIndex = iconRegistry.optionalStrictLong("pack_index") ?: return null
            val registrationName = iconRegistry.optionalStrictString("registration_name")
                ?: return null
            if (packIndex.value != null && packIndex.value < 0) return null
            return MermanIconRegistryErrorDetails(
                kindId = kindId,
                packIndex = packIndex.value,
                registrationName = registrationName.value,
            )
        }

        private fun parseCancellationDetails(payload: JsonObject): MermanCancelledDetails? {
            val cancellation =
                (payload["details"] as? JsonObject)?.get("cancellation") as? JsonObject
                    ?: return null
            val reason = cancellation.strictNonEmptyString("reason")
                ?.takeIf(CANCELLATION_REASONS::contains) ?: return null
            val phase = cancellation.strictNonEmptyString("phase")
                ?.takeIf(CANCELLATION_PHASE_PATTERN::matches) ?: return null
            return MermanCancelledDetails(reason, phase)
        }

        private data class OptionalValue<T>(val value: T?)

        private fun JsonObject.optionalStrictString(key: String): OptionalValue<String>? =
            when (this[key]) {
                null, JsonNull -> OptionalValue(null)
                else -> strictString(key)?.let(::OptionalValue)
            }

        private fun JsonObject.optionalStrictLong(key: String): OptionalValue<Long>? =
            when (this[key]) {
                null, JsonNull -> OptionalValue(null)
                else -> strictLong(key)?.let(::OptionalValue)
            }
    }
}
