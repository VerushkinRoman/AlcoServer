package ru.alcoserver.optimizer.feature_scan.data.repository

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun Map<String, Any>?.toJsonText(): String =
    (this?.toJsonElement() ?: JsonObject(emptyMap())).toString()

private fun Any?.toJsonElement(): JsonElement = when (this) {
    null -> JsonNull
    is JsonElement -> this
    is Map<*, *> -> JsonObject(
        entries.associate { (key, value) -> key.toString() to value.toJsonElement() },
    )
    is Iterable<*> -> JsonArray(map { it.toJsonElement() })
    is Array<*> -> JsonArray(map { it.toJsonElement() })
    is Number, is Boolean -> JsonPrimitive(this.toString())
    else -> JsonPrimitive(toString())
}
