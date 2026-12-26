package io.merman

import io.merman.internal.ANDROID_TRANSPORT_API_VERSION
import io.merman.internal.MermanBindingMetadataId
import io.merman.internal.MermanBindingOperationId
import io.merman.internal.MermanRuntimeCatalogValidator
import org.json.JSONObject

/**
 * Stateless Android entry point for discovery and one-shot rendering operations.
 *
 * Native methods are registered during `JNI_OnLoad`; no Java-name-derived JNI symbols are part of
 * the public native library contract. The package validates the runtime catalog before use so the
 * Kotlin and native slices must come from the same AAR.
 */
actual object Merman {
    actual val TRANSPORT_API_VERSION: Int = ANDROID_TRANSPORT_API_VERSION

    actual val transportApiVersion: Int
        get() = TRANSPORT_API_VERSION

    private val runtimeCatalogJsonCache: String by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        validateRuntimeCatalogPayload(nativeRuntimeCatalogJson())
    }

    init {
        System.loadLibrary("merman_android_jni")
        runtimeCatalogJsonCache
    }

    @JvmStatic
    internal fun ensureNativeReady() = Unit

    actual suspend fun initialize() = ensureNativeReady()

    actual val packageVersion: String
        get() = JSONObject(runtimeCatalogJson()).getString("package_version")

    private val supportedDiagramsJsonCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.SUPPORTED_DIAGRAMS)
    }

    private val diagramFamilyCapabilitiesJsonCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.DIAGRAM_FAMILY_CAPABILITIES)
    }

    private val supportedThemesJsonCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.SUPPORTED_THEMES)
    }

    private val themeCatalogJsonCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.THEME_CATALOG)
    }

    /** Executes any operation ID exposed by [runtimeCatalogJson]. */
    @JvmStatic
    actual fun execute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = nativeExecute(operationId, source, optionsJson, uri)

    /** Executes an operation with caller-owned cooperative cancellation or a relative deadline. */
    @JvmStatic
    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = control.withToken { token ->
        nativeExecuteControlled(operationId, source, optionsJson, uri, token)
    }

    @JvmStatic
    actual fun drawListJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.DRAW_LIST_JSON, source, optionsJson)

    @JvmStatic
    actual fun drawListBinary(source: String, optionsJson: String?): ByteArray =
        execute(MermanBindingOperationId.DRAW_LIST_BIN, source, optionsJson).data

    @JvmStatic
    actual fun renderSvg(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SVG, source, optionsJson)

    @JvmStatic
    actual fun parseJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SEMANTIC_JSON, source, optionsJson)

    @JvmStatic
    actual fun layoutJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.LAYOUT_JSON, source, optionsJson)

    @JvmStatic
    actual fun edgeGeometryJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.EDGE_GEOMETRY_JSON, source, optionsJson)

    @JvmStatic
    actual fun svgPlanJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SVG_PLAN_JSON, source, optionsJson)

    @JvmStatic
    actual fun exportThemePresetJson(presetId: String): String =
        executeText(MermanBindingOperationId.EXPORT_THEME_PRESET, presetId)

    @JvmStatic
    actual fun resolveThemeJson(requestJson: String): String =
        executeText(MermanBindingOperationId.RESOLVE_THEME, requestJson)

    @JvmStatic
    actual fun supportedDiagramsJson(): String = supportedDiagramsJsonCache

    @JvmStatic
    actual fun runtimeCatalogJson(): String = runtimeCatalogJsonCache

    @JvmStatic
    actual fun metadataJson(id: String): String = nativeMetadataJson(id)

    @JvmStatic
    actual fun diagramFamilyCapabilitiesJson(): String = diagramFamilyCapabilitiesJsonCache

    @JvmStatic
    actual fun supportedThemesJson(): String = supportedThemesJsonCache

    @JvmStatic
    actual fun themeCatalogJson(): String = themeCatalogJsonCache

    private fun executeText(
        operationId: String,
        source: String,
        optionsJson: String? = null,
        uri: String? = null,
    ): String = execute(operationId, source, optionsJson, uri).utf8Text

    internal fun validateRuntimeCatalogPayload(json: String): String =
        MermanRuntimeCatalogValidator.validate(json)

    @JvmStatic
    private external fun nativeRuntimeCatalogJson(): String

    @JvmStatic
    private external fun nativeExecute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult

    @JvmStatic
    private external fun nativeExecuteControlled(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
        controlToken: Long,
    ): MermanOperationResult

    @JvmStatic
    private external fun nativeMetadataJson(id: String): String
}
