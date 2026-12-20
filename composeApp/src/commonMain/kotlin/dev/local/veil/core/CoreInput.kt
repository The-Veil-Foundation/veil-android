package dev.local.veil.core

import kotlinx.serialization.json.*

// Core selects profiles by remarks. Display names can repeat or contain link delimiters.
internal fun ProxyConfig.coreInput(): JsonElement {
    rawConfigJson?.let { return JsonObject(Json.parseToJsonElement(it).jsonObject + ("remarks" to JsonPrimitive(id))) }
    return JsonPrimitive(requireNotNull(ShareLink.encode(copy(name = id))) { "Incomplete ${proto.wire} profile" })
}

internal fun JsonObject.primaryOutbound(): JsonObject =
    getValue("outbounds").jsonArray.map { it.jsonObject }.first {
        it["protocol"]?.jsonPrimitive?.content !in setOf("freedom", "blackhole", "dns", "loopback")
    }

// rv-android details returns the original outbound as a JSON string. Keep transport
// and credential handling in core even when local routing needs a named outbound.
internal fun ProxyConfig.coreOutbound(details: (String, String) -> String): JsonObject {
    val input = coreInput()
    if (input is JsonObject) return input.primaryOutbound()
    val result = Json.parseToJsonElement(details(input.jsonPrimitive.content, id)).jsonObject
    return Json.parseToJsonElement(result.getValue("json").jsonPrimitive.content).jsonObject
}
