package dev.local.veil.core

import kotlinx.serialization.json.*

object ShareLink {

    fun encode(cfg: ProxyConfig): String? {
        if (cfg.rawConfigJson != null) return null
        return when (cfg.proto) {
            ProxyProtocol.VLESS -> vless(cfg)
            ProxyProtocol.VMESS -> vmess(cfg)
            ProxyProtocol.TROJAN -> trojan(cfg)
            ProxyProtocol.SHADOWSOCKS -> shadowsocks(cfg)
            ProxyProtocol.WIREGUARD -> {
                val key = cfg.privateKey ?: return null
                val q = query(
                    "public_key" to (cfg.peerPublicKey ?: return null),
                    "pre_shared_key" to cfg.presharedKey,
                    "address" to cfg.localAddresses?.joinToString(","),
                    "allowed_ips" to cfg.allowedIPs?.joinToString(","),
                    "reserved" to cfg.reserved?.joinToString(","),
                    "mtu" to cfg.mtu?.toString(),
                )
                "wireguard://${pct(key)}@${hostPart(cfg.address)}:${cfg.port}?$q#${pct(cfg.name)}"
            }
            ProxyProtocol.HYSTERIA2, ProxyProtocol.TUIC, ProxyProtocol.ANYTLS -> {
                val password = cfg.password ?: return null
                val user = if (cfg.proto == ProxyProtocol.TUIC) "${cfg.uuid ?: return null}:$password" else password
                val q = query(
                    "sni" to cfg.sni,
                    "alpn" to cfg.alpn?.joinToString(","),
                    "fp" to cfg.fingerprint,
                    "insecure" to if (cfg.allowInsecure) "1" else null,
                    "pcs" to cfg.pinnedCertSha256,
                    "vcn" to cfg.verifyPeerCertByName,
                    "obfs" to cfg.obfs,
                    "obfs-password" to cfg.obfsPassword,
                    "mport" to cfg.portHopping,
                    "mportHopInt" to cfg.hopInterval,
                    "fm" to cfg.finalmask,
                    "upmbps" to cfg.upMbps?.toString(),
                    "downmbps" to cfg.downMbps?.toString(),
                    "congestion_control" to cfg.congestionControl,
                    "udp_relay_mode" to cfg.udpRelayMode,
                )
                "${cfg.proto.wire}://${pct(user)}@${hostPart(cfg.address)}:${cfg.port}?$q#${pct(cfg.name)}"
            }
            ProxyProtocol.SOCKS -> {
                val scheme = when (cfg.socksVersion) {
                    "4" -> "socks4"
                    "4a" -> "socks4a"
                    else -> "socks5"
                }
                val auth = cfg.username?.let { u ->
                    val p = cfg.password.orEmpty()
                    if (p.isEmpty()) "${pct(u)}@" else "${pct(u)}:${pct(p)}@"
                }.orEmpty()
                val q = query(*streamParams(cfg))
                val qs = if (q.isNotEmpty()) "?$q" else ""
                "$scheme://$auth${hostPart(cfg.address)}:${cfg.port}$qs#${pct(cfg.name)}"
            }
            ProxyProtocol.HTTP -> {
                val scheme = if (cfg.security == StreamSecurity.TLS) "https" else "http"
                val auth = cfg.username?.let { u ->
                    val p = cfg.password.orEmpty()
                    if (p.isEmpty()) "${pct(u)}@" else "${pct(u)}:${pct(p)}@"
                }.orEmpty()
                val q = query(*streamParams(cfg))
                val qs = if (q.isNotEmpty()) "?$q" else ""
                "$scheme://$auth${hostPart(cfg.address)}:${cfg.port}$qs#${pct(cfg.name)}"
            }
        }
    }

    private fun vless(cfg: ProxyConfig): String? {
        val id = cfg.uuid ?: return null
        val q = query(
            "encryption" to (cfg.encryption ?: "none"),
            "flow" to cfg.flow,
            *streamParams(cfg),
        )
        return "vless://${pct(id)}@${hostPart(cfg.address)}:${cfg.port}?$q#${pct(cfg.name)}"
    }

    private fun trojan(cfg: ProxyConfig): String? {
        val password = cfg.password ?: return null
        val q = query(*streamParams(cfg))
        return "trojan://${pct(password)}@${hostPart(cfg.address)}:${cfg.port}?$q#${pct(cfg.name)}"
    }

    private fun vmess(cfg: ProxyConfig): String? {
        val id = cfg.uuid ?: return null
        val json = buildJsonObject {
            put("v", "2")
            put("ps", cfg.name)
            put("add", cfg.address)
            put("port", cfg.port.toString())
            put("id", id)
            put("aid", (cfg.alterId ?: 0).toString())
            put("net", cfg.network.wire)
            put("type", cfg.headerType ?: cfg.xhttpMode ?: "none")
            cfg.fingerprint?.let { put("fp", it) }
            cfg.publicKey?.let { put("pbk", it) }
            cfg.shortId?.let { put("sid", it) }
            cfg.spiderX?.let { put("spx", it) }
            cfg.mldsa65Verify?.let { put("pqv", it) }
            cfg.pinnedCertSha256?.let { put("pcs", it) }
            cfg.verifyPeerCertByName?.let { put("vcn", it) }
            cfg.finalmask?.let { put("fm", it) }
            if (cfg.allowInsecure) put("allowInsecure", "1")
            extra(cfg)?.let { put("extra", it) }
            put("host", cfg.host.orEmpty())
            put("path", cfg.path ?: cfg.serviceName ?: "")
            put(
                "tls",
                when (cfg.security) {
                    StreamSecurity.TLS -> "tls"
                    StreamSecurity.REALITY -> "reality"
                    else -> ""
                },
            )
            put("sni", cfg.sni.orEmpty())
            put("alpn", cfg.alpn?.joinToString(",").orEmpty())
        }
        return "vmess://" + base64Encode(json.toString().encodeToByteArray(), urlSafe = false, pad = true)
    }

    private fun shadowsocks(cfg: ProxyConfig): String? {
        val method = cfg.method ?: return null
        val password = cfg.password ?: return null
        val userInfo = base64Encode("$method:$password".encodeToByteArray(), urlSafe = true, pad = false)
        val q = query("plugin" to cfg.plugin)
        val qs = if (q.isNotEmpty()) "?$q" else ""
        return "ss://$userInfo@${hostPart(cfg.address)}:${cfg.port}$qs#${pct(cfg.name)}"
    }

    private fun extra(cfg: ProxyConfig): String? {
        val padding = cfg.xPaddingBytes ?: return cfg.xhttpExtra
        val extra = cfg.xhttpExtra?.let { Json.parseToJsonElement(it).jsonObject }.orEmpty()
        return JsonObject(mapOf("xPaddingBytes" to JsonPrimitive(padding)) + extra).toString()
    }

    private fun streamParams(cfg: ProxyConfig): Array<Pair<String, String?>> = arrayOf(
        "type" to cfg.network.wire,
        "security" to cfg.security.wire,
        "sni" to cfg.sni,
        "fp" to cfg.fingerprint,
        "alpn" to cfg.alpn?.joinToString(","),
        "pbk" to cfg.publicKey,
        "pqv" to cfg.mldsa65Verify,
        "sid" to cfg.shortId,
        "spx" to cfg.spiderX,
        "pcs" to cfg.pinnedCertSha256,
        "vcn" to cfg.verifyPeerCertByName,
        "allowInsecure" to if (cfg.allowInsecure) "1" else null,
        "path" to cfg.path,
        "host" to cfg.host,
        "headerType" to cfg.headerType,
        "ed" to cfg.wsEarlyData?.toString(),
        "serviceName" to cfg.serviceName,
        "mode" to cfg.xhttpMode,
        "extra" to extra(cfg),
        "fm" to cfg.finalmask,
    )

    private fun query(vararg pairs: Pair<String, String?>): String =
        pairs.filter { !it.second.isNullOrEmpty() }.joinToString("&") { "${it.first}=${pct(it.second!!)}" }

    private fun hostPart(address: String): String =
        if (':' in address && !address.startsWith("[")) "[$address]" else address

    private const val UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.~"
    private const val HEX = "0123456789ABCDEF"

    private fun pct(value: String): String = buildString {
        for (byte in value.encodeToByteArray()) {
            val c = byte.toInt() and 0xFF
            if (c < 128 && UNRESERVED.indexOf(c.toChar()) >= 0) {
                append(c.toChar())
            } else {
                append('%')
                append(HEX[c shr 4])
                append(HEX[c and 15])
            }
        }
    }

    private fun base64Encode(bytes: ByteArray, urlSafe: Boolean, pad: Boolean): String {
        val alphabet = if (urlSafe) {
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        } else {
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        }
        val out = StringBuilder()
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else -1
            val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else -1
            out.append(alphabet[b0 shr 2])
            out.append(alphabet[((b0 and 3) shl 4) or (if (b1 >= 0) b1 shr 4 else 0)])
            if (b1 >= 0) {
                out.append(alphabet[((b1 and 15) shl 2) or (if (b2 >= 0) b2 shr 6 else 0)])
            } else if (pad) {
                out.append('=')
            }
            if (b2 >= 0) {
                out.append(alphabet[b2 and 63])
            } else if (pad) {
                out.append('=')
            }
            i += 3
        }
        return out.toString()
    }
}
