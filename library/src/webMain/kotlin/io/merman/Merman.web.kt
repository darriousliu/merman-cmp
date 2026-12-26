@file:OptIn(ExperimentalWasmJsInterop::class)

package io.merman

import io.merman.internal.MermanBindingMetadataId
import io.merman.internal.MermanBindingOperationId
import io.merman.internal.bridge.awaitMerman
import io.merman.internal.bridge.extractWebBindingErrorJsonOrNull
import io.merman.internal.bridge.initMermanWeb
import io.merman.internal.bridge.mermanWebDrawListBinary
import io.merman.internal.bridge.mermanWebDrawListJson
import io.merman.internal.bridge.mermanWebEdgeGeometryJson
import io.merman.internal.bridge.mermanWebExportThemePresetJson
import io.merman.internal.bridge.mermanWebLayoutJson
import io.merman.internal.bridge.mermanWebMetadataJson
import io.merman.internal.bridge.mermanWebPackageVersion
import io.merman.internal.bridge.mermanWebParseJson
import io.merman.internal.bridge.mermanWebRenderSvg
import io.merman.internal.bridge.mermanWebResolveThemeJson
import io.merman.internal.bridge.mermanWebRuntimeCatalogJson
import io.merman.internal.bridge.mermanWebSvgPlanJson
import io.merman.internal.bridge.mermanWebTransportApiVersion
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.Promise

actual object Merman {
    actual val TRANSPORT_API_VERSION: Int = 12

    actual val transportApiVersion: Int
        get() = if (initialized) {
            webCall("read the transport API version") { mermanWebTransportApiVersion() }
        } else {
            TRANSPORT_API_VERSION
        }

    private var initPromise: Promise<JsAny?>? = null
    private var initialized: Boolean = false

    actual suspend fun initialize() {
        if (initialized) return
        val promise = initPromise ?: initMermanWeb().also { initPromise = it }
        try {
            promise.awaitMerman()
            val actualVersion = mermanWebTransportApiVersion()
            if (actualVersion != TRANSPORT_API_VERSION) {
                throw MermanException.internalContract(
                    "Merman Web transport API is $actualVersion; expected $TRANSPORT_API_VERSION",
                )
            }
            initialized = true
        } catch (error: Throwable) {
            if (initPromise === promise) initPromise = null
            throw error.asMermanWebException("initialize the WebAssembly module")
        }
    }

    actual val packageVersion: String
        get() {
            ensureInitialized()
            return webCall("read the package version") { mermanWebPackageVersion() }
        }

    actual fun execute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult {
        val (mediaType, data) = when (operationId) {
            MermanBindingOperationId.DRAW_LIST_BIN ->
                "application/vnd.merman.draw-list+bin" to drawListBinary(source, optionsJson)
            MermanBindingOperationId.DRAW_LIST_JSON ->
                "application/json" to drawListJson(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.SVG ->
                "image/svg+xml" to renderSvg(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.SEMANTIC_JSON ->
                "application/json" to parseJson(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.LAYOUT_JSON ->
                "application/json" to layoutJson(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.EDGE_GEOMETRY_JSON ->
                "application/json" to edgeGeometryJson(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.SVG_PLAN_JSON ->
                "application/json" to svgPlanJson(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.EXPORT_THEME_PRESET ->
                "application/json" to exportThemePresetJson(source).encodeToByteArray()
            MermanBindingOperationId.RESOLVE_THEME ->
                "application/json" to resolveThemeJson(source).encodeToByteArray()
            else -> throw MermanException.unsupportedOperation(
                "The @mermanjs/web-render transport does not expose operation `$operationId`.",
            )
        }
        val metadataJson = "{\"version\":1,\"operation_id\":\"$operationId\"," +
            "\"media_type\":\"$mediaType\",\"runtime_policy\":\"deterministic\"," +
            "\"byte_length\":${data.size},\"output_plan\":null}"
        return MermanOperationResult(
            operationId = operationId,
            mediaType = mediaType,
            data = data,
            metadataJson = metadataJson,
        )
    }

    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult {
        control.throwIfCancelled()
        return execute(operationId, source, optionsJson, uri)
    }

    actual fun drawListJson(source: String, optionsJson: String?): String =
        initializedCall("render DrawList JSON") { mermanWebDrawListJson(source, optionsJson) }

    internal fun drawListJson(
        source: String,
        optionsJson: String?,
        textMeasurer: MermanTextMeasurer,
    ): String = initializedCall("render host-measured DrawList JSON") {
        mermanWebDrawListJson(source, optionsJson, textMeasurer)
    }

    actual fun drawListBinary(source: String, optionsJson: String?): ByteArray =
        initializedCall("render DrawListBin v1") { mermanWebDrawListBinary(source, optionsJson) }

    internal fun drawListBinary(
        source: String,
        optionsJson: String?,
        textMeasurer: MermanTextMeasurer,
    ): ByteArray = initializedCall("render host-measured DrawListBin v1") {
        mermanWebDrawListBinary(source, optionsJson, textMeasurer)
    }

    actual fun renderSvg(source: String, optionsJson: String?): String =
        initializedCall("render SVG") { mermanWebRenderSvg(source, optionsJson) }

    internal fun renderSvg(
        source: String,
        optionsJson: String?,
        textMeasurer: MermanTextMeasurer,
    ): String = initializedCall("render host-measured SVG") {
        mermanWebRenderSvg(source, optionsJson, textMeasurer)
    }

    actual fun parseJson(source: String, optionsJson: String?): String =
        initializedCall("parse semantic JSON") { mermanWebParseJson(source, optionsJson) }

    actual fun layoutJson(source: String, optionsJson: String?): String =
        initializedCall("render layout JSON") { mermanWebLayoutJson(source, optionsJson) }

    internal fun layoutJson(
        source: String,
        optionsJson: String?,
        textMeasurer: MermanTextMeasurer,
    ): String = initializedCall("render host-measured layout JSON") {
        mermanWebLayoutJson(source, optionsJson, textMeasurer)
    }

    actual fun edgeGeometryJson(source: String, optionsJson: String?): String =
        initializedCall("render edge geometry JSON") {
            mermanWebEdgeGeometryJson(source, optionsJson)
        }

    internal fun edgeGeometryJson(
        source: String,
        optionsJson: String?,
        textMeasurer: MermanTextMeasurer,
    ): String = initializedCall("render host-measured edge geometry JSON") {
        mermanWebEdgeGeometryJson(source, optionsJson, textMeasurer)
    }

    actual fun svgPlanJson(source: String, optionsJson: String?): String =
        initializedCall("plan SVG output") { mermanWebSvgPlanJson(source, optionsJson) }

    actual fun exportThemePresetJson(presetId: String): String =
        initializedCall("export Theme v2 preset") { mermanWebExportThemePresetJson(presetId) }

    actual fun resolveThemeJson(requestJson: String): String =
        initializedCall("resolve Theme v2 document") { mermanWebResolveThemeJson(requestJson) }

    actual fun supportedDiagramsJson(): String =
        metadataJson(MermanBindingMetadataId.SUPPORTED_DIAGRAMS)

    actual fun runtimeCatalogJson(): String =
        initializedCall("read the runtime catalog") { mermanWebRuntimeCatalogJson() }

    actual fun metadataJson(id: String): String =
        initializedCall("read metadata $id") { mermanWebMetadataJson(id) }

    actual fun diagramFamilyCapabilitiesJson(): String =
        metadataJson(MermanBindingMetadataId.DIAGRAM_FAMILY_CAPABILITIES)

    actual fun supportedThemesJson(): String =
        metadataJson(MermanBindingMetadataId.SUPPORTED_THEMES)

    actual fun themeCatalogJson(): String =
        metadataJson(MermanBindingMetadataId.THEME_CATALOG)

    internal fun ensureInitialized() {
        if (!initialized) {
            throw MermanException(
                "Merman WebAssembly is not initialized; call Merman.initialize() first",
            )
        }
    }

    private inline fun <T> initializedCall(action: String, call: () -> T): T {
        ensureInitialized()
        return webCall(action, call)
    }
}

internal inline fun <T> webCall(action: String, call: () -> T): T = try {
    call()
} catch (error: Throwable) {
    throw error.asMermanWebException(action)
}

internal fun Throwable.asMermanWebException(action: String): MermanException {
    if (this is MermanException) return this
    extractWebBindingErrorJsonOrNull()?.let { return MermanException(it) }
    return MermanException(message ?: "Merman failed to $action")
}
