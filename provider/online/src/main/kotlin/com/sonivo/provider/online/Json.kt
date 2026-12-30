package com.sonivo.provider.online

import com.sonivo.core.model.CatalogException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.*

internal val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
internal fun parse(text: String): JsonElement = try { json.parseToJsonElement(text) } catch (e: SerializationException) { throw CatalogException("The source sent an unexpected answer", e) }

// These sources send a field as text, number or list depending on the item.
internal fun JsonElement?.text(): String = when (this) { is JsonPrimitive -> contentOrNull.orEmpty(); is JsonArray -> firstOrNull().text(); else -> "" }
internal fun JsonElement?.texts(): List<String> = when (this) { is JsonPrimitive -> listOfNotNull(contentOrNull); is JsonArray -> mapNotNull { (it as? JsonPrimitive)?.contentOrNull }; else -> emptyList() }
internal fun JsonElement?.list(): List<JsonObject> = (this as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject

internal fun plain(html: String): String = html.replace("\r", "").replace(Regex("(?i)</?(?:br|p|div|li)(?:\\s[^<>]{0,300})?/?>"), "\n").replace(Regex("<[^<>]{0,1000}>"), "")
    .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
    .replace(Regex("[ \\t]+"), " ").replace(Regex(" ?\\n[ \\n]*"), "\n").trim()
