package dev.local.veil.core

import kotlinx.serialization.json.*

// Routing tests only need the protocol and stream security from the native parser.
internal val testProfile = TunnelProfile { node ->
    buildJsonObject {
        put("protocol", node.proto.wire)
        putJsonObject("streamSettings") { put("security", node.security.wire) }
    }
}

internal fun profileJson(node: ProxyConfig, options: TunnelOptions = TunnelOptions()) =
    testProfile.build(node, options).toString()
