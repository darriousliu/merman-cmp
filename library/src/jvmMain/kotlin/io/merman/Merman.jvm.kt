package io.merman

import io.merman.internal.MermanBindingMetadataId
import io.merman.internal.MermanBindingOperationId
import io.merman.internal.bridge.MermanNativeRuntime

/** Stateless JVM entry point backed by the desktop native-C ABI v4. */
actual object Merman {
    actual val TRANSPORT_API_VERSION: Int = 4

    actual val transportApiVersion: Int
        get() = TRANSPORT_API_VERSION

    private val runtimeCatalogCache: String by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        MermanNativeRuntime.runtimeCatalogJson()
    }

    private val supportedDiagramsCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.SUPPORTED_DIAGRAMS)
    }

    private val diagramFamilyCapabilitiesCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.DIAGRAM_FAMILY_CAPABILITIES)
    }

    private val supportedThemesCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.SUPPORTED_THEMES)
    }

    private val themeCatalogCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.THEME_CATALOG)
    }

    actual suspend fun initialize() {
        MermanNativeRuntime.ensureLoaded()
    }

    actual val packageVersion: String
        get() = MermanNativeRuntime.packageVersion

    actual fun execute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = MermanEngine(null, null).use { engine ->
        engine.execute(operationId, source, optionsJson, uri)
    }

    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = MermanEngine(null, null).use { engine ->
        engine.execute(operationId, source, control, optionsJson, uri)
    }

    actual fun drawListJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.DRAW_LIST_JSON, source, optionsJson)

    actual fun drawListBinary(source: String, optionsJson: String?): ByteArray =
        execute(MermanBindingOperationId.DRAW_LIST_BIN, source, optionsJson).data

    actual fun renderSvg(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SVG, source, optionsJson)

    actual fun parseJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SEMANTIC_JSON, source, optionsJson)

    actual fun layoutJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.LAYOUT_JSON, source, optionsJson)

    actual fun edgeGeometryJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.EDGE_GEOMETRY_JSON, source, optionsJson)

    actual fun svgPlanJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SVG_PLAN_JSON, source, optionsJson)

    actual fun exportThemePresetJson(presetId: String): String =
        executeText(MermanBindingOperationId.EXPORT_THEME_PRESET, presetId)

    actual fun resolveThemeJson(requestJson: String): String =
        executeText(MermanBindingOperationId.RESOLVE_THEME, requestJson)

    actual fun supportedDiagramsJson(): String = supportedDiagramsCache

    actual fun runtimeCatalogJson(): String = runtimeCatalogCache

    actual fun metadataJson(id: String): String = MermanNativeRuntime.metadataJson(id)

    actual fun diagramFamilyCapabilitiesJson(): String = diagramFamilyCapabilitiesCache

    actual fun supportedThemesJson(): String = supportedThemesCache

    actual fun themeCatalogJson(): String = themeCatalogCache

    private fun executeText(
        operationId: String,
        source: String,
        optionsJson: String? = null,
        uri: String? = null,
    ): String = execute(operationId, source, optionsJson, uri).utf8Text
}
