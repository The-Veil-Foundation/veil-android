package dev.local.veil.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

class LinkParseException(message: String) : Exception(message)

object LinkParser {

    fun parse(raw: String): ProxyConfig {
        val line = raw.trim()
        val scheme = line.substringBefore("://", "").lowercase()
        if (scheme.isEmpty() || !line.contains("://")) {
            throw LinkParseException("Malformed link: $line")
        }
        return when (scheme) {
            "vless" -> parseVless(line)
            "vmess" -> parseVmess(line)
            "trojan" -> parseTrojan(line)
            "ss" -> parseShadowsocks(line)
            "hysteria2", "hy2" -> parseHysteria2(line)
            "tuic" -> parseTuic(line)
            "anytls" -> parseAnyTls(line)
            "wireguard", "wg" -> parseWireGuard(line)
            "socks", "socks5", "socks5h", "socks4", "socks4a" -> parseSocks(line)
            "http", "https", "http-proxy", "https-proxy" -> parseHttpProxy(line)
            "tg" -> parseTelegramSocks(line)
            "happ" -> parseHapp(line)
            "incy" -> parseIncy(line)
            else -> throw LinkParseException("Unsupported link scheme: $scheme")
        }
    }

    fun parseMany(text: String): List<ProxyConfig> =
        text.lineSequence().mapNotNull { runCatching { parse(it) }.getOrNull() }.toList()

    private fun parseVless(line: String): ProxyConfig {
        val uri = parseRawUri(line)
        val uuid = credential(uri.userInfo) ?: throw LinkParseException("Malformed link: $line")
        val q = uri.query

        return ProxyConfig(
            name = uri.fragment.ifBlank { uri.host },
            proto = ProxyProtocol.VLESS,
            address = uri.host,
            port = uri.port,
            uuid = uuid,
            encryption = q["encryption"] ?: "none",
            flow = q["flow"],
        ).let { applySecurity(applyTransport(it, q), q) }
    }

    private fun parseVmess(line: String): ProxyConfig {
        val b64 = line.removePrefix("vmess://")
        val json: JsonObject = runCatching {
            Json.parseToJsonElement(base64Decode(b64)) as JsonObject
        }.getOrNull() ?: throw LinkParseException("Malformed link: $line")

        fun str(key: String): String? = json[key]?.jsonPrimitive?.contentOrNull

        val host = str("add") ?: throw LinkParseException("Malformed link: $line")
        val port = str("port")?.toIntOrNull() ?: throw LinkParseException("Malformed link: $line")
        val id = str("id") ?: throw LinkParseException("Malformed link: $line")

        val tls = (str("tls") ?: "").lowercase()
        val security = when {
            tls.contains("reality") -> StreamSecurity.REALITY
            tls == "tls" -> StreamSecurity.TLS
            else -> StreamSecurity.NONE
        }

        val typeField = str("type")?.takeIf { it.isNotBlank() && it != "none" }
        val network = TransportNetwork.fromWire(str("net"))
        return ProxyConfig(
            name = str("ps") ?: host,
            proto = ProxyProtocol.VMESS,
            address = host,
            port = port,
            uuid = id,
            alterId = str("aid")?.toIntOrNull() ?: 0,
            network = network,
            path = str("path"),
            host = str("host"),
            headerType = if (network == TransportNetwork.TCP) typeField else null,
            xhttpMode = if (network == TransportNetwork.XHTTP) typeField else null,
            xhttpExtra = str("extra")?.takeIf { it.isNotBlank() },
            serviceName = str("path"),
            security = security,
            sni = str("sni") ?: str("host"),
            fingerprint = str("fp")?.takeIf { it.isNotBlank() },
            publicKey = str("pbk")?.takeIf { it.isNotBlank() },
            shortId = str("sid")?.takeIf { it.isNotBlank() },
            spiderX = str("spx")?.takeIf { it.isNotBlank() },
            mldsa65Verify = str("pqv")?.takeIf { it.isNotBlank() },
            pinnedCertSha256 = (str("pcs") ?: str("pinSHA256"))?.takeIf { it.isNotBlank() },
            verifyPeerCertByName = str("vcn")?.takeIf { it.isNotBlank() },
            allowInsecure = str("allowInsecure") in setOf("1", "true") || str("insecure") in setOf("1", "true"),
            finalmask = str("fm")?.takeIf { it.isNotBlank() },
            alpn = str("alpn")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() },
        )
    }

    private fun parseTrojan(line: String): ProxyConfig {
        val uri = parseRawUri(line)
        val pwd = credential(uri.userInfo) ?: throw LinkParseException("Malformed link: $line")
        val q = uri.query

        var cfg = ProxyConfig(
            name = uri.fragment.ifBlank { uri.host },
            proto = ProxyProtocol.TROJAN,
            address = uri.host,
            port = uri.port,
            password = pwd,
        )
        cfg = applyTransport(cfg, q)

        if (q["security"] == null && q["tls"] == null) cfg = cfg.copy(security = StreamSecurity.TLS)
        return applySecurity(cfg, q)
    }

    private fun parseShadowsocks(line: String): ProxyConfig {
        val uri = runCatching { parseRawUri(line) }.getOrNull()
        val name = uri?.fragment?.ifBlank { null }

        var body = line.removePrefix("ss://")
        body = body.substringBefore('#')
        body = body.substringBefore('?')

        var method: String? = null
        var password: String? = null
        val host: String
        val port: Int

        val at = body.indexOf('@')
        if (at >= 0) {

            val userInfo = body.substring(0, at)
            val hostPart = body.substring(at + 1)
            val decoded = runCatching { base64Decode(userInfo) }.getOrNull() ?: percentDecode(userInfo)
            val sep = decoded.indexOf(':')
            if (sep >= 0) {
                method = decoded.substring(0, sep)
                password = decoded.substring(sep + 1)
            }
            val hp = splitHostPort(hostPart)
            host = hp.first
            port = hp.second
        } else {

            val decoded = runCatching { base64Decode(body) }.getOrNull()
                ?: throw LinkParseException("Malformed link: $line")
            val atIdx = decoded.lastIndexOf('@')
            if (atIdx < 0) throw LinkParseException("Malformed link: $line")
            val cred = decoded.substring(0, atIdx)
            val sep = cred.indexOf(':')
            if (sep >= 0) {
                method = cred.substring(0, sep)
                password = cred.substring(sep + 1)
            }
            val hp = splitHostPort(decoded.substring(atIdx + 1))
            host = hp.first
            port = hp.second
        }

        val m = method ?: throw LinkParseException("Malformed link: $line")
        val pw = password ?: throw LinkParseException("Malformed link: $line")

        val plugin = uri?.query?.get("plugin")?.takeIf { it.isNotBlank() } ?: run {
            val noHash = line.removePrefix("ss://").substringBefore('#')
            val qStr = noHash.substringAfter('?', "")
            qStr.split('&').firstOrNull { it.startsWith("plugin=") }
                ?.substringAfter("plugin=")
                ?.let(::percentDecode)
                ?.takeIf { it.isNotBlank() }
        }

        return ProxyConfig(
            name = name ?: host,
            proto = ProxyProtocol.SHADOWSOCKS,
            address = host,
            port = port,
            method = m,
            password = pw,
            plugin = plugin,
        )
    }

    private fun parseHysteria2(line: String): ProxyConfig {
        val uri = parseRawUri(line, defaultPort = 443, allowPortRange = true)
        val q = uri.query

        val password = credential(uri.userInfo)
            ?: q["auth"] ?: q["auth_str"] ?: q["auth-str"] ?: q["password"]
        val portHopping = q["mport"]?.takeIf { it.isNotBlank() }
            ?: uri.portSpec.takeIf { ',' in it || '-' in it }

        return ProxyConfig(
            name = uri.fragment.ifBlank { uri.host },
            proto = ProxyProtocol.HYSTERIA2,
            address = uri.host,
            port = uri.port,
            password = password,
            security = StreamSecurity.TLS,
            sni = q["sni"] ?: q["peer"],
            allowInsecure = q["insecure"] in setOf("1", "true") || q["allowInsecure"] in setOf("1", "true"),
            pinnedCertSha256 = (q["pinSHA256"] ?: q["pcs"])?.takeIf { it.isNotBlank() },
            verifyPeerCertByName = q["vcn"]?.takeIf { it.isNotBlank() },
            alpn = q["alpn"]?.let { percentDecode(it) }?.split(',')?.map { it.trim() },
            obfs = q["obfs"],
            obfsPassword = (q["obfs-password"] ?: q["obfs_password"])?.let { percentDecode(it) },
            portHopping = portHopping,
            hopInterval = (q["mportHopInt"] ?: q["hopInterval"] ?: q["hop_interval"])?.takeIf { it.isNotBlank() },
            finalmask = q["fm"]?.takeIf { it.isNotBlank() },
            upMbps = (q["upmbps"] ?: q["up"])?.toIntOrNull(),
            downMbps = (q["downmbps"] ?: q["down"])?.toIntOrNull(),
            fingerprint = q["fp"],
        )
    }

    private fun parseTuic(line: String): ProxyConfig {
        val uri = parseRawUri(line)
        val q = uri.query
        val userInfo = percentDecode(uri.userInfo)
        val sep = userInfo.indexOf(':')

        return ProxyConfig(
            name = uri.fragment.ifBlank { uri.host },
            proto = ProxyProtocol.TUIC,
            address = uri.host,
            port = uri.port,
            uuid = if (sep >= 0) userInfo.substring(0, sep) else userInfo.ifEmpty { null },
            password = if (sep >= 0) userInfo.substring(sep + 1) else null,
            security = StreamSecurity.TLS,
            sni = q["sni"] ?: q["peer"],
            allowInsecure = q["allow_insecure"] in setOf("1", "true") || q["insecure"] in setOf("1", "true") ||
                q["allowInsecure"] in setOf("1", "true"),
            pinnedCertSha256 = (q["pcs"] ?: q["pinSHA256"])?.takeIf { it.isNotBlank() },
            verifyPeerCertByName = q["vcn"]?.takeIf { it.isNotBlank() },
            finalmask = q["fm"]?.takeIf { it.isNotBlank() },
            alpn = q["alpn"]?.let { percentDecode(it) }?.split(',')?.map { it.trim() },
            congestionControl = q["congestion_control"] ?: q["congestion"],
            udpRelayMode = q["udp_relay_mode"],
            fingerprint = q["fp"],
        )
    }

    private fun parseAnyTls(line: String): ProxyConfig {
        val uri = parseRawUri(line)
        val q = uri.query

        return ProxyConfig(
            name = uri.fragment.ifBlank { uri.host },
            proto = ProxyProtocol.ANYTLS,
            address = uri.host,
            port = uri.port,
            password = credential(uri.userInfo),
            security = StreamSecurity.TLS,
            sni = q["sni"] ?: q["peer"] ?: q["host"],
            allowInsecure = q["insecure"] in setOf("1", "true") ||
                q["allowInsecure"] in setOf("1", "true") ||
                q["allow_insecure"] in setOf("1", "true"),
            pinnedCertSha256 = (q["pcs"] ?: q["pinSHA256"])?.takeIf { it.isNotBlank() },
            verifyPeerCertByName = q["vcn"]?.takeIf { it.isNotBlank() },
            finalmask = q["fm"]?.takeIf { it.isNotBlank() },
            alpn = q["alpn"]?.let { percentDecode(it) }?.split(',')?.map { it.trim() },
            fingerprint = q["fp"],
        )
    }

    private fun parseSocks(line: String): ProxyConfig {
        val uri = parseRawUri(line, defaultPort = 1080)
        val q = uri.query
        val (user, pass) = parseUserPass(uri.userInfo, allowBase64 = true)
        val version = when (uri.scheme) {
            "socks4" -> "4"
            "socks4a" -> "4a"
            else -> "5"
        }
        return ProxyConfig(
            name = uri.fragment.ifBlank { uri.host },
            proto = ProxyProtocol.SOCKS,
            address = uri.host,
            port = uri.port,
            username = user,
            password = pass,
            socksVersion = version,
        ).let { applySecurity(applyTransport(it, q), q) }
    }

    private fun parseHttpProxy(line: String): ProxyConfig {
        val scheme = line.substringBefore("://").lowercase()
        val isTls = scheme == "https" || scheme == "https-proxy"
        val uri = parseRawUri(line, defaultPort = if (isTls) 443 else 80)
        val q = uri.query
        val (user, pass) = parseUserPass(uri.userInfo, allowBase64 = false)
        var cfg = ProxyConfig(
            name = uri.fragment.ifBlank { uri.host },
            proto = ProxyProtocol.HTTP,
            address = uri.host,
            port = uri.port,
            username = user,
            password = pass,
        )
        cfg = applyTransport(cfg, q)
        if (isTls && q["security"] == null) cfg = cfg.copy(security = StreamSecurity.TLS)
        return applySecurity(cfg, q)
    }

    private fun parseTelegramSocks(line: String): ProxyConfig {
        val rest = line.substringAfter("://")
        val hashIdx = rest.indexOf('#')
        val fragment = if (hashIdx >= 0) percentDecode(rest.substring(hashIdx + 1)) else ""
        val noHash = if (hashIdx >= 0) rest.substring(0, hashIdx) else rest
        val hostPart = noHash.substringBefore('?').trimEnd('/').lowercase()
        if (hostPart != "socks") throw LinkParseException("Unsupported Telegram proxy link: $line")
        val qStr = noHash.substringAfter('?', "")
        val q = LinkedHashMap<String, String>()
        for (pair in qStr.split('&')) {
            if (pair.isBlank()) continue
            val eq = pair.indexOf('=')
            if (eq < 0) q[percentDecode(pair)] = ""
            else q[percentDecode(pair.substring(0, eq))] = percentDecode(pair.substring(eq + 1))
        }
        val host = q["server"]?.takeIf { it.isNotBlank() } ?: throw LinkParseException("Missing server in tg://socks link")
        val port = q["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: throw LinkParseException("Missing port in tg://socks link")
        val name = fragment.ifBlank { q["remarks"] ?: q["remark"] ?: host }
        return ProxyConfig(
            name = name,
            proto = ProxyProtocol.SOCKS,
            address = host,
            port = port,
            username = q["user"]?.takeIf { it.isNotEmpty() },
            password = q["pass"]?.takeIf { it.isNotEmpty() },
            socksVersion = "5",
        )
    }

    private fun parseUserPass(rawUserInfo: String, allowBase64: Boolean): Pair<String?, String?> {
        if (rawUserInfo.isEmpty()) return null to null
        val normalized = if (allowBase64 && ':' !in rawUserInfo) {
            runCatching { base64Decode(rawUserInfo) }.getOrNull()?.takeIf { ':' in it } ?: rawUserInfo
        } else {
            rawUserInfo
        }
        val sep = normalized.indexOf(':')
        return if (sep >= 0) {
            percentDecode(normalized.substring(0, sep)).ifEmpty { null } to
                percentDecode(normalized.substring(sep + 1))
        } else {
            percentDecode(normalized).ifEmpty { null } to null
        }
    }

    private fun parseWireGuard(line: String): ProxyConfig {
        val uri = parseRawUri(line)
        val q = uri.query

        val addresses = (q["address"] ?: q["ip"])?.let { percentDecode(it) }
            ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
        val allowed = (q["allowedips"] ?: q["allowed_ips"])?.let { percentDecode(it) }
            ?.let { splitList(it) }
        val reserved = q["reserved"]?.let { percentDecode(it) }
            ?.split(',')?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.size == 3 }

        return ProxyConfig(
            name = uri.fragment.ifBlank { uri.host },
            proto = ProxyProtocol.WIREGUARD,
            address = uri.host,
            port = uri.port,
            privateKey = credential(uri.userInfo) ?: q["privatekey"] ?: q["secretkey"],
            peerPublicKey = q["publickey"] ?: q["public_key"] ?: q["peer_public_key"],
            presharedKey = q["presharedkey"] ?: q["pre_shared_key"],
            localAddresses = addresses,
            allowedIPs = allowed,
            mtu = q["mtu"]?.toIntOrNull(),
            reserved = reserved,
        )
    }

    fun parseWireGuardConf(text: String, name: String? = null): ProxyConfig? {
        var privateKey: String? = null
        var addresses: List<String> = emptyList()
        var mtu: Int? = null
        var peerPublicKey: String? = null
        var presharedKey: String? = null
        var allowedIPs: List<String> = emptyList()
        var endpointHost: String? = null
        var endpointPort: Int? = null

        for (rawLine in text.lineSequence()) {
            val l = rawLine.trim()
            if (l.startsWith("#") || l.startsWith("[")) continue
            val eq = l.indexOf('=')
            if (eq < 0) continue
            val key = l.substring(0, eq).trim().lowercase()
            val value = l.substring(eq + 1).trim()

            when (key) {
                "privatekey" -> privateKey = value
                "address" -> addresses = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                "mtu" -> mtu = value.toIntOrNull()
                "publickey" -> peerPublicKey = value
                "presharedkey" -> presharedKey = value
                "allowedips" -> allowedIPs = splitList(value)
                "endpoint" -> runCatching { splitHostPort(value) }.getOrNull()?.let {
                    endpointHost = it.first
                    endpointPort = it.second
                }
            }
        }

        val host = endpointHost ?: return null
        val port = endpointPort ?: return null
        if (privateKey == null || peerPublicKey == null) return null

        return ProxyConfig(
            name = name ?: host,
            proto = ProxyProtocol.WIREGUARD,
            address = host,
            port = port,
            privateKey = privateKey,
            peerPublicKey = peerPublicKey,
            presharedKey = presharedKey,
            localAddresses = addresses.ifEmpty { null },
            allowedIPs = allowedIPs.ifEmpty { null },
            mtu = mtu,
        )
    }

    private fun splitList(value: String): List<String> =
        value.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private fun applyTransport(cfg: ProxyConfig, q: Map<String, String>): ProxyConfig {
        var out = cfg.copy(
            network = if (q["type"] != null || q["net"] != null) {
                TransportNetwork.fromWire(q["type"] ?: q["net"])
            } else {
                cfg.network
            },
            path = q["path"]?.let { percentDecode(it) } ?: q["path"] ?: cfg.path,
            host = q["host"]?.let { percentDecode(it) } ?: q["host"] ?: cfg.host,
            headerType = q["headerType"]?.takeIf { it.isNotBlank() } ?: cfg.headerType,
            wsEarlyData = q["ed"]?.toIntOrNull() ?: cfg.wsEarlyData,
            serviceName = q["serviceName"]?.let { percentDecode(it) } ?: q["serviceName"] ?: cfg.serviceName,
            xhttpMode = q["mode"] ?: cfg.xhttpMode,
            finalmask = q["fm"]?.takeIf { it.isNotBlank() } ?: cfg.finalmask,
        )

        q["extra"]?.let { percentDecode(it) }?.takeIf { it.isNotEmpty() }?.let {
            out = out.copy(xhttpExtra = it)
        }

        val pad = q["x_padding_bytes"] ?: q["xPaddingBytes"]
        if (pad != null) {
            out = out.copy(xPaddingBytes = percentDecode(pad))
        } else {
            val extra = out.xhttpExtra
            if (extra != null) {
                val parsed = runCatching {
                    Json.parseToJsonElement(extra) as JsonObject
                }.getOrNull()
                parsed?.get("xPaddingBytes")?.jsonPrimitive?.contentOrNull?.let {
                    out = out.copy(xPaddingBytes = it)
                }
            }
        }
        return out
    }

    private fun applySecurity(cfg: ProxyConfig, q: Map<String, String>): ProxyConfig {
        var out = cfg
        if (q["security"] != null) {
            out = out.copy(security = StreamSecurity.fromWire(q["security"]))
        }
        out = out.copy(
            sni = q["sni"] ?: q["peer"] ?: out.host ?: cfg.sni,
            fingerprint = q["fp"] ?: out.fingerprint,
            alpn = q["alpn"]?.let { percentDecode(it) }?.split(',')?.map { it.trim() } ?: out.alpn,
            allowInsecure = q["allowInsecure"] in setOf("1", "true") ||
                q["insecure"] in setOf("1", "true") ||
                q["allow_insecure"] in setOf("1", "true"),
            pinnedCertSha256 = (q["pcs"] ?: q["pinSHA256"])?.takeIf { it.isNotBlank() } ?: out.pinnedCertSha256,
            verifyPeerCertByName = q["vcn"]?.takeIf { it.isNotBlank() } ?: out.verifyPeerCertByName,
            publicKey = q["pbk"] ?: out.publicKey,
            mldsa65Verify = q["pqv"]?.takeIf { it.isNotBlank() } ?: out.mldsa65Verify,
            shortId = q["sid"] ?: out.shortId,
            spiderX = q["spx"]?.let { percentDecode(it) } ?: out.spiderX,
        )
        return out
    }

    private fun credential(percentEncoded: String?): String? {
        if (percentEncoded.isNullOrEmpty()) return null
        val decoded = percentDecode(percentEncoded)
        return decoded.ifEmpty { null }
    }

    private fun parseHapp(line: String): ProxyConfig {
        val b64 = line.removePrefix("happ://")
        val json: JsonObject = runCatching {
            Json.parseToJsonElement(base64Decode(b64)) as JsonObject
        }.getOrNull() ?: throw LinkParseException("Malformed happ link")

        fun str(key: String): String? = json[key]?.jsonPrimitive?.contentOrNull

        val type = (str("type") ?: str("protocol") ?: "vless").lowercase()
        val host = str("add") ?: str("address") ?: str("server") ?: throw LinkParseException("Missing server in happ link")
        val port = str("port")?.toIntOrNull() ?: 443
        val id = str("id") ?: str("uuid") ?: throw LinkParseException("Missing ID in happ link")

        val tls = (str("tls") ?: str("security") ?: "").lowercase()
        val security = when {
            tls.contains("reality") -> StreamSecurity.REALITY
            tls == "tls" -> StreamSecurity.TLS
            else -> StreamSecurity.NONE
        }

        return ProxyConfig(
            name = str("ps") ?: str("name") ?: host,
            proto = when (type) {
                "vmess" -> ProxyProtocol.VMESS
                "trojan" -> ProxyProtocol.TROJAN
                "shadowsocks", "ss" -> ProxyProtocol.SHADOWSOCKS
                else -> ProxyProtocol.VLESS
            },
            address = host,
            port = port,
            uuid = id,
            password = str("password"),
            alterId = str("aid")?.toIntOrNull() ?: 0,
            network = TransportNetwork.fromWire(str("net") ?: str("network")),
            path = str("path"),
            host = str("host"),
            serviceName = str("serviceName") ?: str("path"),
            security = security,
            sni = str("sni") ?: str("serverName"),
            alpn = str("alpn")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() },
            allowInsecure = str("allowInsecure") in setOf("1", "true"),
        )
    }

    private fun parseIncy(line: String): ProxyConfig {
        val b64 = line.removePrefix("incy://")
        val json: JsonObject = runCatching {
            Json.parseToJsonElement(base64Decode(b64)) as JsonObject
        }.getOrNull() ?: throw LinkParseException("Malformed incy link")

        fun str(key: String): String? = json[key]?.jsonPrimitive?.contentOrNull

        val protocol = (str("protocol") ?: str("type") ?: "vless").lowercase()
        val host = str("server") ?: str("address") ?: str("add") ?: throw LinkParseException("Missing server in incy link")
        val port = str("port")?.toIntOrNull() ?: 443
        val id = str("uuid") ?: str("id") ?: str("password") ?: throw LinkParseException("Missing credentials in incy link")

        val security = when ((str("security") ?: str("tls") ?: "").lowercase()) {
            "reality" -> StreamSecurity.REALITY
            "tls" -> StreamSecurity.TLS
            else -> StreamSecurity.NONE
        }

        val network = TransportNetwork.fromWire(str("network") ?: str("net") ?: str("transport"))

        return ProxyConfig(
            name = str("name") ?: str("ps") ?: str("remarks") ?: host,
            proto = when (protocol) {
                "vmess" -> ProxyProtocol.VMESS
                "trojan" -> ProxyProtocol.TROJAN
                "shadowsocks", "ss" -> ProxyProtocol.SHADOWSOCKS
                else -> ProxyProtocol.VLESS
            },
            address = host,
            port = port,
            uuid = if (protocol in setOf("vless", "vmess")) id else null,
            password = if (protocol in setOf("trojan", "shadowsocks", "ss")) id else null,
            alterId = str("alterId")?.toIntOrNull() ?: str("aid")?.toIntOrNull() ?: 0,
            method = str("cipher") ?: str("method"),
            network = network,
            path = str("path"),
            host = str("host") ?: str("headerHost"),
            serviceName = str("serviceName") ?: str("grpcServiceName"),
            security = security,
            sni = str("sni") ?: str("serverName") ?: str("peer"),
            alpn = str("alpn")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() },
            fingerprint = str("fingerprint") ?: str("fp"),
            allowInsecure = str("allowInsecure") in setOf("1", "true"),
            publicKey = str("publicKey") ?: str("pbk"),
            shortId = str("shortId") ?: str("sid"),
            spiderX = str("spiderX") ?: str("spx"),
            flow = str("flow"),
        )
    }
}
