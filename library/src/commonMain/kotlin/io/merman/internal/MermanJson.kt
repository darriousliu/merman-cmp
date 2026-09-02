package io.merman.internal

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

internal val mermanJson: Json = Json {
    isLenient = false
    ignoreUnknownKeys = false
}

internal fun parseMermanJsonObjectOrNull(json: String): JsonObject? = runCatching {
    mermanJson.parseToJsonElement(json) as? JsonObject
}.getOrNull()

internal fun JsonObject.strictString(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content

internal fun JsonObject.strictNonEmptyString(key: String): String? =
    strictString(key)?.takeIf(String::isNotEmpty)

internal fun JsonObject.strictBoolean(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.takeUnless(JsonPrimitive::isString)?.booleanOrNull

internal fun JsonObject.strictLong(key: String): Long? =
    this[key]?.strictIntegralContentOrNull()?.toLongOrNull()

internal fun JsonElement.strictIntegralContentOrNull(): String? {
    val primitive = this as? JsonPrimitive ?: return null
    if (primitive.isString || primitive.booleanOrNull != null) return null
    return primitive.content.takeIf(JSON_INTEGER_PATTERN::matches)
}

internal fun JsonObject.unsignedDecimal(key: String): String? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    val decimal = primitive.content
    if ((!primitive.isString && primitive.booleanOrNull != null) ||
        decimal.isEmpty() ||
        decimal.any { it !in '0'..'9' }
    ) {
        return null
    }
    return decimal.toULongOrNull()?.toString()
}

private val JSON_INTEGER_PATTERN = Regex("-?(0|[1-9][0-9]*)")
