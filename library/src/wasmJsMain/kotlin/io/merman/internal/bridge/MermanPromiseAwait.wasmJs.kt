@file:OptIn(ExperimentalWasmJsInterop::class)

package io.merman.internal.bridge

import kotlinx.coroutines.await
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsException
import kotlin.js.Promise
import kotlin.js.js

internal actual suspend fun <T : JsAny?> Promise<T>.awaitMerman(): T = await()

internal actual fun Throwable.extractWebBindingErrorJsonOrNull(): String? {
    val thrown = (this as? JsException)?.thrownValue ?: return null
    return serializeWebBindingErrorOrNull(thrown)
}

@Suppress("UNUSED_PARAMETER")
private fun serializeWebBindingErrorOrNull(value: JsAny): String? = js(
    "value != null && value.ok === false && typeof value.code === 'number' " +
        "? JSON.stringify({" +
        "version: value.version," +
        "ok: false," +
        "code: value.code," +
        "code_name: value.code_name," +
        "kind: value.kind," +
        "capability_id: value.capability_id === undefined ? null : value.capability_id," +
        "...(value.details !== undefined ? { details: value.details } : {})," +
        "message: value.message" +
        "}) " +
        ": null",
)
