@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.merman.internal.bridge

import io.merman.MermanException
import io.merman.MermanOperationResult
import io.merman.internal.MERMAN_BINDING_METADATA_SPECS
import io.merman.internal.MERMAN_RUNTIME_CATALOG_SCHEMA_VERSION
import io.merman.internal.MermanBindingMetadataSpec
import io.merman.internal.MermanBindingOperationId
import io.merman.internal.mermanJson
import io.merman.internal.parseMermanJsonObjectOrNull
import io.merman.internal.strictLong
import io.merman.internal.strictNonEmptyString
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.ULongVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readValue
import kotlinx.cinterop.set
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import merman.MERMAN_NATIVE_ABI_MINIMUM_PREFIX_LAYOUT_DIGEST
import merman.MERMAN_NATIVE_ABI_VERSION
import merman.MERMAN_NATIVE_API_EXECUTE_COLLECT_CONTROLLED_PREFIX_SIZE
import merman.MERMAN_NATIVE_OPERATION_ANALYSIS_FACTS_JSON
import merman.MERMAN_NATIVE_OPERATION_ANALYSIS_JSON
import merman.MERMAN_NATIVE_OPERATION_ASCII
import merman.MERMAN_NATIVE_OPERATION_DOCUMENT_ANALYSIS_FACTS_JSON
import merman.MERMAN_NATIVE_OPERATION_DOCUMENT_ANALYSIS_JSON
import merman.MERMAN_NATIVE_OPERATION_JPEG
import merman.MERMAN_NATIVE_OPERATION_LAYOUT_JSON
import merman.MERMAN_NATIVE_OPERATION_NONE
import merman.MERMAN_NATIVE_OPERATION_PDF
import merman.MERMAN_NATIVE_OPERATION_PNG
import merman.MERMAN_NATIVE_OPERATION_SCENE_JSON
import merman.MERMAN_NATIVE_OPERATION_SEMANTIC_JSON
import merman.MERMAN_NATIVE_OPERATION_SVG
import merman.MERMAN_NATIVE_OPERATION_SVG_PLAN_JSON
import merman.MERMAN_NATIVE_OPERATION_VALIDATION_JSON
import merman.MERMAN_NATIVE_STATUS_INTERNAL_ERROR
import merman.MERMAN_NATIVE_STATUS_OK
import merman.MermanNativeApi
import merman.MermanNativeApiRequest
import merman.MermanNativeBuffer
import merman.MermanNativeEngineConfig
import merman.MermanNativeOperationRequest
import merman.MermanNativeResult
import merman.MermanNativeSlice
import merman.merman_get_native_api
import platform.posix.memset

/** Thin, ownership-safe adapter over the discovered native C ABI v3 table. */
internal object MermanNativeBridge {
    internal val STATUS_OK: Int = MERMAN_NATIVE_STATUS_OK.toInt()

    private val api = nativeHeap.alloc<MermanNativeApi>()

    internal val packageVersion: String

    private val operationCodes: Map<String, Int> = mapOf(
        MermanBindingOperationId.SVG to MERMAN_NATIVE_OPERATION_SVG.toInt(),
        MermanBindingOperationId.PNG to MERMAN_NATIVE_OPERATION_PNG.toInt(),
        MermanBindingOperationId.JPEG to MERMAN_NATIVE_OPERATION_JPEG.toInt(),
        MermanBindingOperationId.PDF to MERMAN_NATIVE_OPERATION_PDF.toInt(),
        MermanBindingOperationId.ASCII to MERMAN_NATIVE_OPERATION_ASCII.toInt(),
        MermanBindingOperationId.SEMANTIC_JSON to MERMAN_NATIVE_OPERATION_SEMANTIC_JSON.toInt(),
        MermanBindingOperationId.LAYOUT_JSON to MERMAN_NATIVE_OPERATION_LAYOUT_JSON.toInt(),
        MermanBindingOperationId.ANALYSIS_JSON to MERMAN_NATIVE_OPERATION_ANALYSIS_JSON.toInt(),
        MermanBindingOperationId.ANALYSIS_FACTS_JSON to
            MERMAN_NATIVE_OPERATION_ANALYSIS_FACTS_JSON.toInt(),
        MermanBindingOperationId.VALIDATION_JSON to MERMAN_NATIVE_OPERATION_VALIDATION_JSON.toInt(),
        MermanBindingOperationId.DOCUMENT_ANALYSIS_JSON to
            MERMAN_NATIVE_OPERATION_DOCUMENT_ANALYSIS_JSON.toInt(),
        MermanBindingOperationId.DOCUMENT_ANALYSIS_FACTS_JSON to
            MERMAN_NATIVE_OPERATION_DOCUMENT_ANALYSIS_FACTS_JSON.toInt(),
        MermanBindingOperationId.SVG_PLAN_JSON to MERMAN_NATIVE_OPERATION_SVG_PLAN_JSON.toInt(),
        MermanBindingOperationId.SCENE_JSON to MERMAN_NATIVE_OPERATION_SCENE_JSON.toInt(),
    )

    init {
        memScoped {
            memset(api.ptr, 0, sizeOf<MermanNativeApi>().toULong())
            val request = alloc<MermanNativeApiRequest>()
            memset(request.ptr, 0, sizeOf<MermanNativeApiRequest>().toULong())
            request.struct_size = sizeOf<MermanNativeApiRequest>().toUInt()
            request.expected_abi_version = MERMAN_NATIVE_ABI_VERSION
            fillSlice(
                request.expected_minimum_prefix_layout_digest,
                MERMAN_NATIVE_ABI_MINIMUM_PREFIX_LAYOUT_DIGEST,
            )
            api.struct_size = sizeOf<MermanNativeApi>().toUInt()

            val status = merman_get_native_api(request.ptr, api.ptr)
            if (status != STATUS_OK) {
                throw MermanException.internalContract(
                    "merman_get_native_api rejected the ABI v3 request with status $status",
                )
            }
        }

        if (api.struct_size < MERMAN_NATIVE_API_EXECUTE_COLLECT_CONTROLLED_PREFIX_SIZE) {
            throw MermanException.internalContract(
                "native API table does not include the complete ABI v3 operation-control prefix",
            )
        }
        if (api.abi_version != MERMAN_NATIVE_ABI_VERSION) {
            throw MermanException.internalContract(
                "native API version ${api.abi_version} does not match ABI v3",
            )
        }
        if (
            copySliceUtf8(api.minimum_prefix_layout_digest, "minimum-prefix layout digest") !=
            MERMAN_NATIVE_ABI_MINIMUM_PREFIX_LAYOUT_DIGEST
        ) {
            throw MermanException.internalContract(
                "native API minimum-prefix digest does not match the generated header",
            )
        }
        if (copySliceUtf8(api.full_descriptor_digest, "full descriptor digest").isEmpty()) {
            throw MermanException.internalContract("native API full descriptor digest is empty")
        }
        if (copySliceUtf8(api.capability_catalog_digest, "capability catalog digest").isEmpty()) {
            throw MermanException.internalContract("native API capability catalog digest is empty")
        }
        packageVersion = copySliceUtf8(api.package_version, "package version")
        if (packageVersion.isEmpty()) {
            throw MermanException.internalContract("native API package version is empty")
        }

        requireFunction(api.runtime_catalog, "runtime_catalog")
        requireFunction(api.engine_new, "engine_new")
        requireFunction(api.engine_try_close, "engine_try_close")
        requireFunction(api.execute_collect, "execute_collect")
        requireFunction(api.result_free, "result_free")
        requireFunction(api.metadata_collect, "metadata_collect")
        requireFunction(api.engine_new_with_services, "engine_new_with_services")
        requireFunction(api.operation_control_new, "operation_control_new")
        requireFunction(api.operation_control_cancel, "operation_control_cancel")
        requireFunction(api.operation_control_release, "operation_control_release")
        requireFunction(api.execute_collect_controlled, "execute_collect_controlled")

        if (operationCodes.size != 14 || operationCodes.values.toSet() != (1..14).toSet()) {
            throw MermanException.internalContract(
                "generated operation IDs do not cover native operation codes 1 through 14",
            )
        }
    }

    internal fun runtimeCatalogJson(): String {
        val payload = producingCall { result ->
            requireNotNull(api.runtime_catalog).invoke(result)
        }
        requireDiscoveryPayload(payload, "runtime catalog")
        val json = payload.metadataJson
        val catalog = parseMermanJsonObjectOrNull(json)
            ?: throw MermanException.internalContract("native runtime catalog is not a JSON object")
        validateRuntimeCatalog(catalog)
        return json
    }

    internal fun metadataJson(id: String): String = memScoped {
        val idSlice = alloc<MermanNativeSlice>()
        fillSlice(idSlice, id)
        val payload = producingCall { result ->
            requireNotNull(api.metadata_collect).invoke(idSlice.readValue(), result)
        }
        requireDiscoveryPayload(payload, "metadata collection")
        if (payload.metadataJson.isEmpty()) {
            throw MermanException.internalContract("native metadata `$id` is empty")
        }
        runCatching { mermanJson.parseToJsonElement(payload.metadataJson) }
            .getOrElse {
                throw MermanException.internalContract("native metadata `$id` is not valid JSON")
            }
        payload.metadataJson
    }

    internal fun createEngine(
        optionsJson: String?,
        textMeasure: MermanNativeTextMeasureBridge?,
    ): ULong = memScoped {
        val config = alloc<MermanNativeEngineConfig>()
        memset(config.ptr, 0, sizeOf<MermanNativeEngineConfig>().toULong())
        config.struct_size = sizeOf<MermanNativeEngineConfig>().toUInt()
        fillSlice(config.options_json, optionsJson)
        config.text_measure = textMeasure?.callback
        config.text_measure_user_data = textMeasure?.userData

        val engine = alloc<ULongVar>()
        engine.value = 0uL
        var issuedToken = 0uL
        try {
            val payload = producingCall { result ->
                requireNotNull(api.engine_new).invoke(config.ptr, engine.ptr, result)
            }
            issuedToken = engine.value
            requireDiscoveryPayload(payload, "engine creation")
            if (issuedToken == 0uL) {
                throw MermanException.internalContract(
                    "native engine creation succeeded without an engine token",
                )
            }
            issuedToken
        } catch (failure: Throwable) {
            if (issuedToken != 0uL) {
                requireNotNull(api.engine_try_close).invoke(issuedToken)
            }
            throw failure
        }
    }

    internal fun tryCloseEngine(engine: ULong): Int =
        requireNotNull(api.engine_try_close).invoke(engine)

    internal fun createOperationControl(timeoutMs: Long?): ULong = memScoped {
        val control = alloc<ULongVar>()
        control.value = 0uL
        var issuedToken = 0uL
        try {
            val payload = producingCall { result ->
                requireNotNull(api.operation_control_new).invoke(
                    timeoutMs?.toULong() ?: 0uL,
                    if (timeoutMs == null) 0u else 1u,
                    control.ptr,
                    result,
                )
            }
            issuedToken = control.value
            requireDiscoveryPayload(payload, "operation-control creation")
            if (issuedToken == 0uL) {
                throw MermanException.internalContract(
                    "native operation-control creation succeeded without a token",
                )
            }
            issuedToken
        } catch (failure: Throwable) {
            if (issuedToken != 0uL) {
                requireNotNull(api.operation_control_release).invoke(issuedToken)
            }
            throw failure
        }
    }

    internal fun cancelOperationControl(control: ULong): Int =
        requireNotNull(api.operation_control_cancel).invoke(control)

    internal fun releaseOperationControl(control: ULong): Int =
        requireNotNull(api.operation_control_release).invoke(control)

    internal fun execute(
        engine: ULong,
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
        control: ULong?,
    ): MermanOperationResult = memScoped {
        val operationCode = operationCodes[operationId]
            ?: throw nativeStatusException(
                action = "unknown Merman operation `$operationId`",
                status = 7,
                kind = "unknown-operation",
            )
        val request = alloc<MermanNativeOperationRequest>()
        memset(request.ptr, 0, sizeOf<MermanNativeOperationRequest>().toULong())
        request.struct_size = sizeOf<MermanNativeOperationRequest>().toUInt()
        request.operation = operationCode
        fillSlice(request.source, source)
        fillSlice(request.uri, uri)
        fillSlice(request.options_json, optionsJson)

        val payload = producingCall { result ->
            if (control == null) {
                requireNotNull(api.execute_collect).invoke(engine, request.ptr, result)
            } else {
                requireNotNull(api.execute_collect_controlled).invoke(
                    engine,
                    control,
                    request.ptr,
                    result,
                )
            }
        }
        if (payload.operation != operationCode) {
            throw MermanException.internalContract(
                "native result operation does not match requested operation `$operationId`",
            )
        }
        if (payload.mediaType.isEmpty()) {
            throw MermanException.internalContract("native operation returned an empty media type")
        }
        MermanOperationResult(
            operationId = operationId,
            mediaType = payload.mediaType,
            data = payload.data,
            metadataJson = payload.metadataJson,
        )
    }

    internal fun statusException(action: String, status: Int): MermanException =
        nativeStatusException(action, status)

    private inline fun producingCall(
        call: (CPointer<MermanNativeResult>) -> Int,
    ): NativePayload = memScoped {
        val result = alloc<MermanNativeResult>()
        memset(result.ptr, 0, sizeOf<MermanNativeResult>().toULong())
        result.struct_size = sizeOf<MermanNativeResult>().toUInt()
        try {
            val callStatus = call(result.ptr)
            if (result.struct_size != sizeOf<MermanNativeResult>().toUInt()) {
                throw MermanException.internalContract(
                    "native result has an unexpected struct size ${result.struct_size}",
                )
            }
            if (result.allocation_token == 0uL) {
                val message = if (callStatus == MERMAN_NATIVE_STATUS_INTERNAL_ERROR.toInt()) {
                    "native call exhausted result allocation tokens"
                } else {
                    "native producing call returned without an allocation token"
                }
                throw MermanException.internalContract(message)
            }
            if (result.status != callStatus) {
                throw MermanException.internalContract(
                    "native call status $callStatus does not match result status ${result.status}",
                )
            }

            val metadataOrError = copyBufferUtf8(
                result.metadata_or_error_json,
                "metadata or error JSON",
            )
            if (callStatus != STATUS_OK) {
                if (metadataOrError.isEmpty()) {
                    throw statusException("native producing call", callStatus)
                }
                // Preserve the native JSON byte-for-byte after strict UTF-8 decoding.
                throw MermanException(metadataOrError)
            }

            NativePayload(
                operation = result.operation,
                mediaType = copySliceUtf8(result.media_type, "result media type"),
                data = copyBuffer(result.data, "result data"),
                metadataJson = metadataOrError,
            )
        } finally {
            requireNotNull(api.result_free).invoke(result.ptr)
        }
    }

    private fun validateRuntimeCatalog(catalog: JsonObject) {
        val requiredKeys = setOf(
            "schema_version",
            "transport_api_version",
            "package_version",
            "options_schema_versions",
            "payload_schemas",
            "metadata_ids",
            "capabilities",
            "output_contracts",
            "registry",
            "resources",
        )
        if (!catalog.keys.containsAll(requiredKeys)) {
            throw MermanException.internalContract("native runtime catalog is incomplete")
        }
        if (catalog.strictLong("schema_version") != MERMAN_RUNTIME_CATALOG_SCHEMA_VERSION.toLong()) {
            throw MermanException.internalContract("native runtime catalog schema is unsupported")
        }
        if (catalog.strictLong("transport_api_version") != MERMAN_NATIVE_ABI_VERSION.toLong()) {
            throw MermanException.internalContract(
                "native runtime catalog transport API does not match ABI v3",
            )
        }
        if (catalog.strictNonEmptyString("package_version") != packageVersion) {
            throw MermanException.internalContract(
                "native runtime catalog package version does not match API discovery",
            )
        }
        val metadataIds = catalog["metadata_ids"] as? JsonArray
            ?: throw MermanException.internalContract("native runtime metadata IDs are missing")
        val advertisedMetadataIds = metadataIds.stringValues()
        val capabilityIds = (catalog["capabilities"] as? JsonObject)
            ?.get("capability_ids")
            ?.let { it as? JsonArray }
            ?.stringValues()
            ?: throw MermanException.internalContract(
                "native runtime catalog capability IDs are missing",
            )

        // Metadata is capability-gated, and this artifact compiles a Scene-only feature set, so an
        // ID only has to be advertised when the capability that produces it is present.
        for (id in advertisedMetadataIds) {
            val spec = MERMAN_BINDING_METADATA_SPECS[id]
                ?: throw MermanException.internalContract(
                    "native runtime catalog advertises unknown metadata ID `$id`",
                )
            val requiredCapability = spec.requiredCapabilityId ?: continue
            if (requiredCapability !in capabilityIds) {
                throw MermanException.internalContract(
                    "native runtime metadata `$id` requires capability `$requiredCapability`",
                )
            }
        }
        val missing = MERMAN_BINDING_METADATA_SPECS.values
            .filter { spec ->
                val required = spec.requiredCapabilityId
                (required == null || required in capabilityIds) && spec.id !in advertisedMetadataIds
            }
            .map(MermanBindingMetadataSpec::id)
        if (missing.isNotEmpty()) {
            throw MermanException.internalContract(
                "native runtime catalog omits available metadata IDs ${missing.joinToString()}",
            )
        }
    }

    private fun JsonArray.stringValues(): Set<String> = mapNotNullTo(mutableSetOf()) { element ->
        (element as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
    }

    private fun requireDiscoveryPayload(payload: NativePayload, label: String) {
        if (
            payload.operation != MERMAN_NATIVE_OPERATION_NONE.toInt() ||
            payload.mediaType.isNotEmpty() ||
            payload.data.isNotEmpty()
        ) {
            throw MermanException.internalContract(
                "native $label returned an unexpected operation payload",
            )
        }
    }

    private fun nativeStatusException(
        action: String,
        status: Int,
        kind: String = when (status) {
            14 -> "reentrant-call"
            16 -> "busy"
            else -> "generic"
        },
    ): MermanException {
        val statusName = when (status) {
            1 -> "invalid-argument"
            2 -> "utf8-error"
            3 -> "options-json-error"
            4 -> "no-diagram"
            5 -> "parse-error"
            6 -> "render-error"
            7 -> "unsupported-operation"
            8 -> "panic"
            9 -> "internal-error"
            10 -> "resource-limit-exceeded"
            11 -> "abi-mismatch"
            12 -> "abi-layout-mismatch"
            13 -> "callback-error"
            14 -> "reentrant-call"
            15 -> "invalid-engine"
            16 -> "busy"
            17 -> "cancelled"
            else -> return MermanException.internalContract(
                "$action failed with unknown native status $status",
            )
        }
        // Both statuses require structured details in the ABI v3 error schema. A status-only
        // fallback is itself a transport-contract failure, rather than a weaker untyped error.
        if (status == 10 || status == 17) {
            return MermanException.internalContract(
                "$action failed with native status $statusName",
            )
        }
        val payload = JsonObject(
            mapOf(
                "version" to JsonPrimitive(1),
                "ok" to JsonPrimitive(false),
                "status" to JsonPrimitive(status),
                "status_name" to JsonPrimitive(statusName),
                "kind" to JsonPrimitive(kind),
                "capability_id" to JsonNull,
                "message" to JsonPrimitive("$action failed with native status $status"),
            ),
        )
        return MermanException(payload.toString())
    }

    private fun MemScope.fillSlice(slice: MermanNativeSlice, value: String?) {
        val bytes = value?.encodeToByteArray() ?: ByteArray(0)
        slice.struct_size = sizeOf<MermanNativeSlice>().toUInt()
        slice.len = bytes.size.toULong()
        if (bytes.isEmpty()) {
            slice.data = null
            return
        }
        val storage = allocArray<UByteVar>(bytes.size)
        for (index in bytes.indices) {
            storage[index] = bytes[index].toUByte()
        }
        slice.data = storage
    }

    private fun copySliceUtf8(slice: MermanNativeSlice, label: String): String =
        copyNativeBytes(slice.struct_size, slice.data, slice.len, label).strictUtf8(label)

    private fun copyBufferUtf8(buffer: MermanNativeBuffer, label: String): String =
        copyBuffer(buffer, label).strictUtf8(label)

    private fun copyBuffer(buffer: MermanNativeBuffer, label: String): ByteArray =
        copyNativeBytes(buffer.struct_size, buffer.data, buffer.len, label)

    private fun copyNativeBytes(
        structSize: UInt,
        data: CPointer<UByteVar>?,
        length: ULong,
        label: String,
    ): ByteArray {
        if (structSize != sizeOf<MermanNativeSlice>().toUInt()) {
            throw MermanException.internalContract("native $label has an unexpected slice size")
        }
        if (length > Int.MAX_VALUE.toULong()) {
            throw MermanException.internalContract("native $label exceeds Kotlin array limits")
        }
        if (length == 0uL) {
            if (data != null) {
                throw MermanException.internalContract("native empty $label has a non-null pointer")
            }
            return ByteArray(0)
        }
        val pointer = data
            ?: throw MermanException.internalContract("native non-empty $label has a null pointer")
        return ByteArray(length.toInt()) { index -> pointer[index].toByte() }
    }

    private fun ByteArray.strictUtf8(label: String): String = try {
        decodeToString(throwOnInvalidSequence = true)
    } catch (_: Throwable) {
        throw MermanException.internalContract("native $label is not valid UTF-8")
    }

    private fun requireFunction(pointer: CPointer<*>?, name: String) {
        if (pointer == null) {
            throw MermanException.internalContract("native API function `$name` is missing")
        }
    }

    private data class NativePayload(
        val operation: Int,
        val mediaType: String,
        val data: ByteArray,
        val metadataJson: String,
    )
}
