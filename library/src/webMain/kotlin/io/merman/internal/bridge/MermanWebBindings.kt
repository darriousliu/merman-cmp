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

@JsModule("@mermanjs/web-scene")
private external object MermanWebModule {
    fun initMerman(): Promise<JsAny?>
    fun transportApiVersion(): Int
    fun packageVersion(): String
    fun runtimeCatalog(): JsAny?
    fun presentationCatalog(): JsAny?
    fun supportedDiagrams(): JsAny?
    fun diagramFamilyCapabilities(): JsAny?
    fun supportedThemes(): JsAny?
    fun renderSceneJson(source: String): String
    fun renderSceneJson(source: String, options: String): String
    // The measurer precedes the options JSON, and options are omitted rather than passed as
    // `null`: the facade only treats `undefined` as absent and would encode `null` as the
    // literal options document `"null"`.
    fun renderSceneJsonWithTextMeasurer(source: String, measurer: (JsAny) -> JsAny): String
    fun renderSceneJsonWithTextMeasurer(
        source: String,
        measurer: (JsAny) -> JsAny,
        options: String,
    ): String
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
        MermanBindingMetadataId.PRESENTATION_CATALOG -> MermanWebModule.presentationCatalog()
        else -> throw MermanException.unsupportedOperation(
            "The Merman Web transport does not expose metadata collection ${id}.",
        )
    },
)

internal fun mermanWebRenderSceneJson(source: String, optionsJson: String?): String =
    if (optionsJson == null) {
        MermanWebModule.renderSceneJson(source)
    } else {
        MermanWebModule.renderSceneJson(source, optionsJson)
    }

internal fun mermanWebRenderSceneJson(
    source: String,
    optionsJson: String?,
    measurer: MermanTextMeasurer,
): String {
    val callback = measurer.asWebCallback()
    return if (optionsJson == null) {
        MermanWebModule.renderSceneJsonWithTextMeasurer(source, callback)
    } else {
        MermanWebModule.renderSceneJsonWithTextMeasurer(source, callback, optionsJson)
    }
}

@Suppress("UNUSED_PARAMETER")
private fun stringifyMermanWebValue(value: JsAny?): String =
    js("JSON.stringify(value)")

internal expect suspend fun <T : JsAny?> Promise<T>.awaitMerman(): T
