package io.merman.internal.bridge

import kotlinx.coroutines.await
import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
internal actual suspend fun <T> Promise<T>.awaitMerman(): T = await()

internal actual fun Throwable.extractWebBindingErrorJsonOrNull(): String? {
    val dyn = asDynamic()
    if (dyn == null || dyn.ok !== false || jsTypeOf(dyn.code) != "number") return null
    return js(
        "(function(e) {" +
            "var out = {" +
            "version: e.version," +
            "ok: false," +
            "code: e.code," +
            "code_name: e.code_name," +
            "kind: e.kind," +
            "capability_id: e.capability_id === undefined ? null : e.capability_id," +
            "message: e.message" +
            "};" +
            "if (e.details !== undefined) out.details = e.details;" +
            "return JSON.stringify(out);" +
            "})(dyn)",
    ) as? String
}

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
internal actual fun kotlin.js.JsAny.toMermanByteArray(): ByteArray = copyUint8Array(this)

@Suppress("UNUSED_PARAMETER")
@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
private fun copyUint8Array(u8: kotlin.js.JsAny): ByteArray =
    js("new Int8Array(u8.buffer, u8.byteOffset, u8.byteLength).slice()").unsafeCast<ByteArray>()
