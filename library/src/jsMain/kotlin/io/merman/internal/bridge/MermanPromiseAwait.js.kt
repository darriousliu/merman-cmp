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
