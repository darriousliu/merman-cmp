package io.merman

import io.merman.internal.MermanBindingMetadataId
import io.merman.internal.MermanBindingOperationId
import io.merman.internal.bridge.MermanNativeBridge

/** Stateless iOS entry point backed by Merman's native C ABI v4 table. */
actual object Merman {
    actual val TRANSPORT_API_VERSION: Int = 4

    actual val transportApiVersion: Int
        get() = TRANSPORT_API_VERSION

    private val runtimeCatalogJsonCache: String by lazy {
        MermanNativeBridge.runtimeCatalogJson()
    }

    actual suspend fun initialize() = ensureNativeReady()

    actual val packageVersion: String
        get() = MermanNativeBridge.packageVersion

    actual fun execute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = withOneShotEngine { engine ->
        engine.execute(operationId, source, optionsJson, uri)
    }

    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = withOneShotEngine { engine ->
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

    actual fun supportedDiagramsJson(): String =
        metadataJson(MermanBindingMetadataId.SUPPORTED_DIAGRAMS)

    actual fun runtimeCatalogJson(): String = runtimeCatalogJsonCache

    actual fun metadataJson(id: String): String = MermanNativeBridge.metadataJson(id)

    actual fun diagramFamilyCapabilitiesJson(): String =
        metadataJson(MermanBindingMetadataId.DIAGRAM_FAMILY_CAPABILITIES)

    actual fun supportedThemesJson(): String =
        metadataJson(MermanBindingMetadataId.SUPPORTED_THEMES)

    actual fun themeCatalogJson(): String =
        metadataJson(MermanBindingMetadataId.THEME_CATALOG)

    internal fun ensureNativeReady() {
        runtimeCatalogJsonCache
    }

    private fun executeText(
        operationId: String,
        source: String,
        optionsJson: String? = null,
        uri: String? = null,
    ): String = execute(operationId, source, optionsJson, uri).utf8Text

    private inline fun <T> withOneShotEngine(block: (MermanEngine) -> T): T {
        val engine = MermanEngine(optionsJson = null, services = null)
        return try {
            block(engine)
        } finally {
            engine.close()
        }
    }
}
