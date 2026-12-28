package dev.local.veil.core

import dev.local.veil.ui.tr
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object SubscriptionPayload {

    enum class Format(val label: String) {
        LINKS("Share links"),
        BASE64_LINKS("Share links (base64)"),
        XRAY_CONFIGS("Xray config"),
        WIREGUARD_CONF("WireGuard profile"),
        MIHOMO("Mihomo YAML"),
        UNKNOWN("Unrecognised");

        val isFullConfig: Boolean
            get() = this == XRAY_CONFIGS || this == MIHOMO
    }

    const val HAPP_USER_AGENT = "Happ/3.0.0"

    fun decodeHeader(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return ""
        val prefix = "base64:"
        if (!value.startsWith(prefix, ignoreCase = true)) return value
        val payload = value.substring(prefix.length).trim()
        if (payload.isEmpty()) return ""
        val stripped = payload.filterNot(Char::isWhitespace)
        val compact = stripped.trimEnd('=')
        val padCount = stripped.length - compact.length
        if (compact.isEmpty() || compact.length % 4 == 1 || padCount > 2 || '=' in compact) return ""
        val bytes = runCatching { base64DecodeBytes(compact) }.getOrNull() ?: return ""
        val decoded = runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrNull()
            ?.trim()
            ?: return ""
        if (decoded.isEmpty()) return ""
        val printable = decoded.all { ch ->
            ch == '\n' || ch == '\r' || ch == '\t' ||
                (ch.code in 0x20..0x7E) ||
                (ch.code >= 0xA0 && ch != '\uFFFD')
        }
        return if (printable) decoded else ""
    }

    fun requestHeaders(
        userAgent: String,
        hwid: String?,
        deviceOs: String,
        deviceModel: String,
        osVersion: String,
    ): Map<String, String> = buildMap {
        put("User-Agent", userAgent)
        put("Accept", "*/*")
        if (!hwid.isNullOrBlank()) {
            put("X-Hwid", hwid)
            put("X-Device-OS", deviceOs)
            put("X-Device-Model", deviceModel)
            put("X-Ver-OS", osVersion)
        }
    }

    /**
     * Marks transport-level failures (timeouts, unreachable hosts, dropped packets)
     * where retrying the exact same host with a different User-Agent only doubles wait time.
     */
    class SubscriptionTransportException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

    suspend fun <T> fetchWithHappFallback(
        bodyOf: (T) -> String,
        preferred: suspend () -> Result<T>,
        fallback: suspend () -> Result<T>,
        shouldFallbackOnError: (Throwable) -> Boolean = { it !is SubscriptionTransportException },
    ): Result<T> {
        val happ = preferred()
        val value = happ.getOrNull()
        if (value != null) {
            val parsed = classify(bodyOf(value))
            if (parsed is Body.Ok && parsed.format.isFullConfig && parsed.nodes.isNotEmpty()) {
                return happ
            }
            return fallback()
        }
        val error = happ.exceptionOrNull()
        if (error != null && !shouldFallbackOnError(error)) {
            return happ
        }
        return fallback()
    }

    sealed interface Body {
        val format: Format
        val nodes: List<ProxyConfig>
        val skipped: List<String>

        data class Ok(
            override val format: Format,
            override val nodes: List<ProxyConfig>,
            override val skipped: List<String> = emptyList(),
            val groups: List<ServerGroup> = emptyList(),
        ) : Body

        data class Failure(
            override val format: Format,
            val message: String,
            override val nodes: List<ProxyConfig> = emptyList(),
            override val skipped: List<String> = emptyList(),
        ) : Body
    }

    fun classify(input: String): Body {
        val text = input.trim()
        if (text.isEmpty()) return Body.Failure(Format.UNKNOWN, tr("Пустой ответ подписки", "Empty subscription response"))

        val first = text.first()
        if (first == '[' || first == '{') {
            jsonBody(text)?.let { return it }
        }

        if (text.contains("proxies:") && text.contains("type:")) {
            MihomoParser.parse(text)?.let { return it }
        }

        if (text.contains("[Interface]", true) && text.contains("[Peer]", true)) {
            val cfg = LinkParser.parseWireGuardConf(text)
                ?: return Body.Failure(Format.WIREGUARD_CONF, tr("Не удалось разобрать WireGuard-профиль", "Could not parse WireGuard profile"))
            return Body.Ok(Format.WIREGUARD_CONF, listOf(cfg))
        }

        parseLinks(text)?.let { return it }

        val decoded = runCatching { base64Decode(text) }.getOrNull()
        if (decoded != null && decoded != text) {
            parseLinks(decoded)?.let { return it.copy(format = Format.BASE64_LINKS) }
        }

        return Body.Failure(Format.UNKNOWN, tr("Формат подписки не распознан", "Unrecognized subscription format"))
    }

    private fun jsonBody(text: String): Body? {
        val element = runCatching { Json.parseToJsonElement(text) }.getOrNull() ?: return null

        val configs: List<JsonObject> = when (element) {
            is JsonArray -> element.mapNotNull { it as? JsonObject }
            is JsonObject -> if (element.containsKey("outbounds")) listOf(element) else return null
            else -> return null
        }

        if (configs.isEmpty()) return null

        val nodes = ArrayList<ProxyConfig>()
        val skipped = ArrayList<String>()

        for (config in configs) {
            val node = configToProfile(config)
            if (node == null) {
                skipped.add(config["remarks"]?.jsonPrimitive?.contentOrNull ?: "config")
            } else {
                nodes.add(node)
            }
        }

        if (nodes.isEmpty()) {
            return Body.Failure(Format.XRAY_CONFIGS, tr("В подписке нет ни одной ноды, которую можно запустить", "No usable server found in subscription"))
        }
        return Body.Ok(Format.XRAY_CONFIGS, nodes, skipped)
    }

    private fun configToProfile(config: JsonObject): ProxyConfig? {
        val outbounds = (config["outbounds"] as? JsonArray)
            ?.mapNotNull { it as? JsonObject }
            ?: return null

        val proxy = outbounds.firstOrNull {
            val p = it["protocol"]?.jsonPrimitive?.contentOrNull
            p != null && p !in setOf("freedom", "blackhole", "dns")
        } ?: return null

        val protocol = proxy["protocol"]?.jsonPrimitive?.contentOrNull ?: return null
        val settings = proxy["settings"] as? JsonObject
        val stream = proxy["streamSettings"] as? JsonObject

        val (address, port) = endpoint(settings) ?: return null

        val proto = when (protocol.lowercase()) {
            "vless" -> ProxyProtocol.VLESS
            "vmess" -> ProxyProtocol.VMESS
            "trojan" -> ProxyProtocol.TROJAN
            "shadowsocks" -> ProxyProtocol.SHADOWSOCKS
            "wireguard" -> ProxyProtocol.WIREGUARD
            "hysteria", "hysteria2" -> ProxyProtocol.HYSTERIA2
            "tuic" -> ProxyProtocol.TUIC
            "anytls" -> ProxyProtocol.ANYTLS
            "socks" -> ProxyProtocol.SOCKS
            "http" -> ProxyProtocol.HTTP
            else -> return null
        }

        val user = firstUser(settings)
        val network = stream?.get("network")?.jsonPrimitive?.contentOrNull
        val security = stream?.get("security")?.jsonPrimitive?.contentOrNull
        val reality = stream?.get("realitySettings") as? JsonObject
        val tls = stream?.get("tlsSettings") as? JsonObject

        return ProxyConfig(
            name = config["remarks"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifEmpty { "$address:$port" },
            proto = proto,
            address = address,
            port = port,
            uuid = user?.get("id")?.jsonPrimitive?.contentOrNull,
            password = settings?.get("servers")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("password")?.jsonPrimitive?.contentOrNull,
            method = settings?.get("servers")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("method")?.jsonPrimitive?.contentOrNull,
            flow = user?.get("flow")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            encryption = user?.get("encryption")?.jsonPrimitive?.contentOrNull,
            alterId = user?.get("alterId")?.jsonPrimitive?.contentOrNull?.toIntOrNull(),
            network = TransportNetwork.fromWire(network),
            security = StreamSecurity.fromWire(security),
            sni = (reality ?: tls)?.get("serverName")?.jsonPrimitive?.contentOrNull,
            fingerprint = (reality ?: tls)?.get("fingerprint")?.jsonPrimitive?.contentOrNull,
            publicKey = reality?.get("publicKey")?.jsonPrimitive?.contentOrNull,
            shortId = reality?.get("shortId")?.jsonPrimitive?.contentOrNull,
            rawConfigJson = Json.encodeToString(JsonObject.serializer(), config),
            balanced = balancedCount(config, outbounds),
        )
    }

    private fun balancedCount(config: JsonObject, outbounds: List<JsonObject>): Int {
        val balancers = (config["routing"] as? JsonObject)?.get("balancers") as? JsonArray
        if (balancers.isNullOrEmpty()) return 0
        val proxies = outbounds.count {
            val p = it["protocol"]?.jsonPrimitive?.contentOrNull
            p != null && p !in setOf("freedom", "blackhole", "dns")
        }
        return if (proxies > 1) proxies else 0
    }

    private fun endpoint(settings: JsonObject?): Pair<String, Int>? {
        settings ?: return null

        (settings["vnext"] as? JsonArray)?.firstOrNull()?.let { v ->
            val o = v as? JsonObject ?: return@let
            val address = o["address"]?.jsonPrimitive?.contentOrNull ?: return@let
            val port = o["port"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return@let
            return address to port
        }

        (settings["servers"] as? JsonArray)?.firstOrNull()?.let { s ->
            val o = s as? JsonObject ?: return@let
            val address = o["address"]?.jsonPrimitive?.contentOrNull ?: return@let
            val port = o["port"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return@let
            return address to port
        }

        settings["address"]?.jsonPrimitive?.contentOrNull?.let { address ->
            settings["port"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()?.let { port ->
                return address to port
            }
        }

        (settings["peers"] as? JsonArray)?.firstOrNull()?.let { p ->
            val o = p as? JsonObject ?: return@let
            val ep = o["endpoint"]?.jsonPrimitive?.contentOrNull ?: return@let
            val idx = ep.lastIndexOf(':')
            if (idx <= 0) return@let
            val host = ep.substring(0, idx).removePrefix("[").removeSuffix("]")
            val port = ep.substring(idx + 1).toIntOrNull() ?: return@let
            return host to port
        }

        return null
    }

    private fun firstUser(settings: JsonObject?): JsonObject? {
        settings ?: return null
        (settings["vnext"] as? JsonArray)?.firstOrNull()?.let { v ->
            return (v as? JsonObject)?.get("users")?.jsonArray?.firstOrNull() as? JsonObject
        }
        return null
    }

    private fun parseLinks(text: String): Body.Ok? {
        var skipped = 0
        val nodes = ArrayList<ProxyConfig>()

        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            if (!trimmed.contains("://")) continue
            runCatching { LinkParser.parse(trimmed) }
                .onSuccess { nodes.add(it) }
                .onFailure { skipped++ }
        }

        if (nodes.isEmpty()) return null
        return Body.Ok(Format.LINKS, nodes, if (skipped > 0) listOf(tr("не разобрано ссылок: $skipped", "unparsed links: $skipped")) else emptyList())
    }
}

fun ProxyConfig.dedupKey(): String = "$address:$port:$name"
