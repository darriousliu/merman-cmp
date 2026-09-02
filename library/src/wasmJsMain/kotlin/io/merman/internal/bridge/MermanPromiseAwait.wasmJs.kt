package io.merman.internal.bridge

import kotlinx.coroutines.await
import kotlin.js.JsAny
import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
internal actual suspend fun <T : JsAny?> Promise<T>.awaitMerman(): T = await()
