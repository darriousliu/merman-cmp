@file:OptIn(ExperimentalWasmJsInterop::class)

package io.merman

import io.merman.internal.MermanBindingMetadataId
import io.merman.internal.bridge.awaitMerman
import io.merman.internal.bridge.initMermanWeb
import io.merman.internal.bridge.mermanWebMetadataJson
import io.merman.internal.bridge.mermanWebPackageVersion
import io.merman.internal.bridge.mermanWebRenderSceneJson
import io.merman.internal.bridge.mermanWebRuntimeCatalogJson
import io.merman.internal.bridge.mermanWebTransportApiVersion
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.Promise

actual object Merman {
    actual val TRANSPORT_API_VERSION: Int = 5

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
                    "Merman Web transport API is ${actualVersion}; expected " +
                        TRANSPORT_API_VERSION,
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
    ): MermanOperationResult = throw MermanException.unsupportedOperation(
        "The Web transport has no generic result-envelope operation for ${operationId}; " +
            "use the typed Merman function instead.",
    )

    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = throw MermanException.unsupportedOperation(
        "The Web transport does not expose controlled generic execution for ${operationId}.",
    )

    actual fun renderSvg(source: String, optionsJson: String?): String =
        throw unsupportedOperation("SVG output")

    actual fun renderSceneJson(source: String, optionsJson: String?): String =
        initializedCall("render a native scene") { mermanWebRenderSceneJson(source, optionsJson) }

    /** Renders a scene whose layout is measured by [textMeasurer] instead of the built-in model. */
    internal fun renderSceneJson(
        source: String,
        optionsJson: String?,
        textMeasurer: MermanTextMeasurer,
    ): String = initializedCall("render a host-measured native scene") {
        mermanWebRenderSceneJson(source, optionsJson, textMeasurer)
    }

    actual fun renderAscii(source: String, optionsJson: String?): String =
        throw unsupportedOperation("ASCII output")

    actual fun renderPng(source: String, optionsJson: String?): ByteArray =
        throw unsupportedBinary("PNG")

    actual fun renderPngResult(
        source: String,
        optionsJson: String?,
    ): MermanOperationResult = throw unsupportedBinary("PNG")

    actual fun renderJpeg(source: String, optionsJson: String?): ByteArray =
        throw unsupportedBinary("JPEG")

    actual fun renderJpegResult(
        source: String,
        optionsJson: String?,
    ): MermanOperationResult = throw unsupportedBinary("JPEG")

    actual fun renderPdf(source: String, optionsJson: String?): ByteArray =
        throw unsupportedBinary("PDF")

    actual fun renderPdfResult(
        source: String,
        optionsJson: String?,
    ): MermanOperationResult = throw unsupportedBinary("PDF")

    actual fun parseJson(source: String, optionsJson: String?): String =
        throw unsupportedOperation("semantic JSON output")

    actual fun layoutJson(source: String, optionsJson: String?): String =
        throw unsupportedOperation("layout JSON output")

    actual fun analyzeJson(source: String, optionsJson: String?): String =
        throw unsupportedOperation("analysis output")

    actual fun analysisFactsJson(source: String, optionsJson: String?): String =
        throw unsupportedOperation("analysis facts output")

    actual fun analyzeDocumentJson(
        source: String,
        uri: String,
        optionsJson: String?,
    ): String = throw unsupportedOperation("document analysis output")

    actual fun analyzeDocumentFactsJson(
        source: String,
        uri: String,
        optionsJson: String?,
    ): String = throw unsupportedOperation("document analysis facts output")

    actual fun validateJson(source: String, optionsJson: String?): String =
        throw unsupportedOperation("validation output")

    actual fun svgPlanJson(source: String, optionsJson: String?): String =
        throw unsupportedOperation("SVG plan output")

    actual fun supportedDiagramsJson(): String =
        metadataJson(MermanBindingMetadataId.SUPPORTED_DIAGRAMS)

    actual fun runtimeCatalogJson(): String =
        initializedCall("read the runtime catalog") { mermanWebRuntimeCatalogJson() }

    actual fun metadataJson(id: String): String =
        initializedCall("read metadata ${id}") { mermanWebMetadataJson(id) }

    actual fun asciiCapabilitiesJson(): String =
        throw unsupportedOperation("ASCII capability metadata")

    actual fun diagramFamilyCapabilitiesJson(): String =
        metadataJson(MermanBindingMetadataId.DIAGRAM_FAMILY_CAPABILITIES)

    actual fun lintRuleCatalogJson(): String =
        throw unsupportedOperation("lint rule metadata")

    actual fun supportedThemesJson(): String =
        metadataJson(MermanBindingMetadataId.SUPPORTED_THEMES)

    actual fun presentationCatalogJson(): String =
        metadataJson(MermanBindingMetadataId.PRESENTATION_CATALOG)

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

    private fun unsupportedBinary(format: String): MermanException =
        unsupportedOperation("${format} output")

    private fun unsupportedOperation(operation: String): MermanException =
        MermanException.unsupportedOperation(
            "The @mermanjs/web-scene artifact does not expose ${operation}.",
        )
}

internal inline fun <T> webCall(action: String, call: () -> T): T = try {
    call()
} catch (error: Throwable) {
    throw error.asMermanWebException(action)
}

internal fun Throwable.asMermanWebException(action: String): MermanException =
    this as? MermanException
        ?: MermanException(message ?: "Merman failed to ${action}")
