@file:OptIn(ExperimentalWasmJsInterop::class)

package io.merman.internal.bridge

import io.merman.MermanException
import io.merman.MermanTextMeasurer
import io.merman.internal.MermanBindingMetadataId
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsModule
import kotlin.js.Promise
import kotlin.js.js

@JsModule("@mermanjs/web-render")
private external object MermanWebModule {
    fun initMerman(): Promise<JsAny?>
    fun transportApiVersion(): Int
    fun packageVersion(): String
    fun runtimeCatalog(): JsAny?
    fun themeCatalog(): JsAny?
    fun supportedDiagrams(): JsAny?
    fun diagramFamilyCapabilities(): JsAny?
    fun supportedThemes(): JsAny?

    fun drawListJson(source: String): String
    fun drawListJson(source: String, options: String): String
    fun drawListJsonWithTextMeasurer(source: String, measurer: (JsAny) -> JsAny): String
    fun drawListJsonWithTextMeasurer(
        source: String,
        measurer: (JsAny) -> JsAny,
        options: String,
    ): String

    fun drawListBinary(source: String): JsAny
    fun drawListBinary(source: String, options: String): JsAny
    fun drawListBinaryWithTextMeasurer(source: String, measurer: (JsAny) -> JsAny): JsAny
    fun drawListBinaryWithTextMeasurer(
        source: String,
        measurer: (JsAny) -> JsAny,
        options: String,
    ): JsAny

    fun renderSvg(source: String): String
    fun renderSvg(source: String, options: String): String
    fun renderSvgWithTextMeasurer(source: String, measurer: (JsAny) -> JsAny): String
    fun renderSvgWithTextMeasurer(
        source: String,
        measurer: (JsAny) -> JsAny,
        options: String,
    ): String

    fun parseJson(source: String): String
    fun parseJson(source: String, options: String): String

    fun layoutJson(source: String): String
    fun layoutJson(source: String, options: String): String
    fun layoutJsonWithTextMeasurer(source: String, measurer: (JsAny) -> JsAny): String
    fun layoutJsonWithTextMeasurer(
        source: String,
        measurer: (JsAny) -> JsAny,
        options: String,
    ): String

    fun edgeGeometryJson(source: String): String
    fun edgeGeometryJson(source: String, options: String): String
    fun edgeGeometryJsonWithTextMeasurer(source: String, measurer: (JsAny) -> JsAny): String
    fun edgeGeometryJsonWithTextMeasurer(
        source: String,
        measurer: (JsAny) -> JsAny,
        options: String,
    ): String

    fun svgPlanJson(source: String): JsAny?
    fun svgPlanJson(source: String, options: String): JsAny?

    fun exportThemePreset(presetId: String): JsAny?
    fun resolveTheme(document: JsAny?, options: JsAny?): JsAny?
}

internal fun initMermanWeb(): Promise<JsAny?> = MermanWebModule.initMerman()

internal fun mermanWebTransportApiVersion(): Int = MermanWebModule.transportApiVersion()

internal fun mermanWebPackageVersion(): String = MermanWebModule.packageVersion()

internal fun mermanWebRuntimeCatalogJson(): String =
    stringifyMermanWebValue(MermanWebModule.runtimeCatalog())

internal fun mermanWebMetadataJson(id: String): String = stringifyMermanWebValue(
    when (id) {
        MermanBindingMetadataId.SUPPORTED_DIAGRAMS -> MermanWebModule.supportedDiagrams()
        MermanBindingMetadataId.DIAGRAM_FAMILY_CAPABILITIES ->
            MermanWebModule.diagramFamilyCapabilities()
        MermanBindingMetadataId.SUPPORTED_THEMES -> MermanWebModule.supportedThemes()
        MermanBindingMetadataId.THEME_CATALOG -> MermanWebModule.themeCatalog()
        else -> throw MermanException.unsupportedOperation(
            "The @mermanjs/web-render transport does not expose metadata collection $id.",
        )
    },
)

internal fun mermanWebDrawListJson(source: String, optionsJson: String?): String =
    if (optionsJson == null) {
        MermanWebModule.drawListJson(source)
    } else {
        MermanWebModule.drawListJson(source, optionsJson)
    }

internal fun mermanWebDrawListJson(
    source: String,
    optionsJson: String?,
    measurer: MermanTextMeasurer,
): String {
    val callback = measurer.asWebCallback()
    return if (optionsJson == null) {
        MermanWebModule.drawListJsonWithTextMeasurer(source, callback)
    } else {
        MermanWebModule.drawListJsonWithTextMeasurer(source, callback, optionsJson)
    }
}

internal fun mermanWebDrawListBinary(source: String, optionsJson: String?): ByteArray =
    (if (optionsJson == null) {
        MermanWebModule.drawListBinary(source)
    } else {
        MermanWebModule.drawListBinary(source, optionsJson)
    }).toMermanByteArray()

internal fun mermanWebDrawListBinary(
    source: String,
    optionsJson: String?,
    measurer: MermanTextMeasurer,
): ByteArray {
    val callback = measurer.asWebCallback()
    return (if (optionsJson == null) {
        MermanWebModule.drawListBinaryWithTextMeasurer(source, callback)
    } else {
        MermanWebModule.drawListBinaryWithTextMeasurer(source, callback, optionsJson)
    }).toMermanByteArray()
}

internal fun mermanWebRenderSvg(source: String, optionsJson: String?): String =
    if (optionsJson == null) {
        MermanWebModule.renderSvg(source)
    } else {
        MermanWebModule.renderSvg(source, optionsJson)
    }

internal fun mermanWebRenderSvg(
    source: String,
    optionsJson: String?,
    measurer: MermanTextMeasurer,
): String {
    val callback = measurer.asWebCallback()
    return if (optionsJson == null) {
        MermanWebModule.renderSvgWithTextMeasurer(source, callback)
    } else {
        MermanWebModule.renderSvgWithTextMeasurer(source, callback, optionsJson)
    }
}

internal fun mermanWebParseJson(source: String, optionsJson: String?): String =
    if (optionsJson == null) {
        MermanWebModule.parseJson(source)
    } else {
        MermanWebModule.parseJson(source, optionsJson)
    }

internal fun mermanWebLayoutJson(source: String, optionsJson: String?): String =
    if (optionsJson == null) {
        MermanWebModule.layoutJson(source)
    } else {
        MermanWebModule.layoutJson(source, optionsJson)
    }

internal fun mermanWebLayoutJson(
    source: String,
    optionsJson: String?,
    measurer: MermanTextMeasurer,
): String {
    val callback = measurer.asWebCallback()
    return if (optionsJson == null) {
        MermanWebModule.layoutJsonWithTextMeasurer(source, callback)
    } else {
        MermanWebModule.layoutJsonWithTextMeasurer(source, callback, optionsJson)
    }
}

internal fun mermanWebEdgeGeometryJson(source: String, optionsJson: String?): String =
    if (optionsJson == null) {
        MermanWebModule.edgeGeometryJson(source)
    } else {
        MermanWebModule.edgeGeometryJson(source, optionsJson)
    }

internal fun mermanWebEdgeGeometryJson(
    source: String,
    optionsJson: String?,
    measurer: MermanTextMeasurer,
): String {
    val callback = measurer.asWebCallback()
    return if (optionsJson == null) {
        MermanWebModule.edgeGeometryJsonWithTextMeasurer(source, callback)
    } else {
        MermanWebModule.edgeGeometryJsonWithTextMeasurer(source, callback, optionsJson)
    }
}

internal fun mermanWebSvgPlanJson(source: String, optionsJson: String?): String =
    stringifyMermanWebValue(
        if (optionsJson == null) {
            MermanWebModule.svgPlanJson(source)
        } else {
            MermanWebModule.svgPlanJson(source, optionsJson)
        },
    )

internal fun mermanWebExportThemePresetJson(presetId: String): String =
    stringifyMermanWebValue(MermanWebModule.exportThemePreset(presetId))

internal fun mermanWebResolveThemeJson(requestJson: String): String {
    val parsed = parseThemeResolveRequest(requestJson)
    val document = extractThemeResolveDocument(parsed)
    val options = extractThemeResolveOptions(parsed)
    return stringifyMermanWebValue(MermanWebModule.resolveTheme(document, options))
}

@Suppress("UNUSED_PARAMETER")
private fun stringifyMermanWebValue(value: JsAny?): String =
    js("JSON.stringify(value)")

@Suppress("UNUSED_PARAMETER")
private fun parseThemeResolveRequest(requestJson: String): JsAny =
    js("JSON.parse(requestJson)")

@Suppress("UNUSED_PARAMETER")
private fun extractThemeResolveDocument(parsed: JsAny): JsAny? =
    js("parsed != null && typeof parsed === 'object' && 'document' in parsed ? parsed.document : parsed")

@Suppress("UNUSED_PARAMETER")
private fun extractThemeResolveOptions(parsed: JsAny): JsAny? = js(
    "parsed != null && typeof parsed === 'object' && 'document' in parsed " +
        "? (function(src) { var copy = Object.assign({}, src); delete copy.document; return copy; })(parsed) " +
        ": undefined",
)

internal expect suspend fun <T : JsAny?> Promise<T>.awaitMerman(): T

internal expect fun Throwable.extractWebBindingErrorJsonOrNull(): String?

internal expect fun JsAny.toMermanByteArray(): ByteArray
