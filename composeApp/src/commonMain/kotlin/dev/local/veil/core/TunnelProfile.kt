package dev.local.veil.core

import kotlinx.serialization.json.*

internal class TunnelProfile(private val resolve: (ProxyConfig) -> JsonObject) {
    fun build(
        cfg: ProxyConfig,
        options: TunnelOptions = TunnelOptions(),
    ): JsonObject {
        cfg.rawConfigJson?.let { raw ->
            return patchRaw(Json.parseToJsonElement(raw).jsonObject, options, cfg)
        }

        val dnsSettings = options.dnsSettings?.takeIf { it.enabled }?.sanitized()
        val hasDns = dnsSettings != null || options.dnsServers.isNotEmpty()
        fun buildOutbound(node: ProxyConfig, tag: String): JsonObject {
            val outbound = resolve(node)
            val tagged = JsonObject(outbound + ("tag" to JsonPrimitive(tag)))
            return tuneOutbound(tagged, options.fragment)
        }
        val balancer = options.balancerMembers.filter { it.isUsable && !it.isPlaceholder }
        val useBalancer = balancer.size > 1
        val graph = OutboundGraph.build(
            rules = options.rules,
            servers = options.servers,
            groups = options.groups,
            annotations = options.annotations,
        )

        val urltestGroups = graph.groups.filter { (group, members) ->
            group.kind == GroupKind.URLTEST && members.size > 1
        }
        val balancerTags = urltestGroups.map { ProfileTags.group(it.first.id) }.toSet()
        fun routeTarget(target: RuleTarget): String {
            if (!target.needsProfile) return target.tag()
            if (target.kind == TargetKind.GROUP) {
                val built = graph.groups.firstOrNull { it.first.id == target.id } ?: return ProfileTags.DEFAULT_SELECTOR
                val (group, members) = built
                if (ProfileTags.group(group.id) in balancerTags) return ProfileTags.group(group.id)
                val chosen = members.firstOrNull { it.id == group.selectedId } ?: members.first()
                return ProfileTags.server(chosen.id)
            }
            return graph.tagFor(target)
        }
        val routingRules = options.rules
            .mapNotNull { rule ->
                val tag = routeTarget(rule.target)
                rule.veilRule(tag, tag in balancerTags)
            }
            .let { rules -> if (options.geoAvailable) rules else rules.mapNotNull(::withoutGeoRule) }
        val observed = buildList {
            if (useBalancer) balancer.indices.forEach { add("bal-$it") }
            urltestGroups.forEach { (_, members) -> members.forEach { add(ProfileTags.server(it.id)) } }
        }.distinct()

        val proxyFallback = options.groups
            .asSequence()
            .filter { it.kind == GroupKind.URLTEST }
            .mapNotNull { group -> group.selectedId?.let { id -> balancer.indexOfFirst { it.id == id } } }
            .firstOrNull { it >= 0 }
            ?: 0

        return buildJsonObject {
            put("log", logJson(options))
            put("inbounds", inbounds(options))

            putJsonArray("outbounds") {
                if (useBalancer) {
                    balancer.forEachIndexed { index, member ->
                        add(buildOutbound(member, "bal-$index"))
                    }
                } else {
                    add(buildOutbound(cfg, ProfileTags.DEFAULT_SELECTOR))
                }
                graph.servers.forEach { server -> add(buildOutbound(server, ProfileTags.server(server.id))) }
                addJsonObject { put("tag", ProfileTags.DIRECT); put("protocol", "freedom"); put("settings", JsonObject(emptyMap())) }
                addJsonObject { put("tag", ProfileTags.BLOCK); put("protocol", "blackhole"); put("settings", JsonObject(emptyMap())) }
                if (hasDns) {
                    addJsonObject { put("tag", ProfileTags.DNS_OUT); put("protocol", "dns"); put("settings", JsonObject(emptyMap())) }
                }
            }

            putJsonObject("routing") {
                put("domainStrategy", "IPIfNonMatch")
                putJsonArray("rules") {
                    if (hasDns) {
                        addJsonObject {
                            put("type", "field")
                            put("port", 53)
                            put("outboundTag", ProfileTags.DNS_OUT)
                        }
                    }

                    routingRules.forEach { add(it) }
                    addJsonObject {
                        put("type", "field")
                        put("network", "tcp,udp")
                        if (useBalancer) put("balancerTag", ProfileTags.DEFAULT_SELECTOR) else put("outboundTag", ProfileTags.DEFAULT_SELECTOR)
                    }
                }
                if (useBalancer || urltestGroups.isNotEmpty()) {
                    putJsonArray("balancers") {
                        if (useBalancer) {
                            addJsonObject {
                                put("tag", ProfileTags.DEFAULT_SELECTOR)
                                putJsonArray("selector") { balancer.indices.forEach { add("bal-$it") } }
                                putJsonObject("strategy") { put("type", "leastPing") }
                                put("fallbackTag", "bal-$proxyFallback")
                            }
                        }
                        urltestGroups.forEach { (group, members) ->
                            addJsonObject {
                                put("tag", ProfileTags.group(group.id))
                                putJsonArray("selector") { members.forEach { add(ProfileTags.server(it.id)) } }
                                putJsonObject("strategy") { put("type", "leastPing") }
                                val fallback = members.firstOrNull { it.id == group.selectedId } ?: members.first()
                                put("fallbackTag", ProfileTags.server(fallback.id))
                            }
                        }
                    }
                }
            }

            if (observed.isNotEmpty()) {
                putJsonObject("observatory") {
                    putJsonArray("subjectSelector") { observed.forEach { add(it) } }
                    put("probeUrl", "https://www.gstatic.com/generate_204")
                    put("probeInterval", probeIntervalFor(observed.size))
                    put("enableConcurrency", true)
                }
            }

            if (hasDns) {
                val dnsObject = buildJsonObject {
                    if (dnsSettings != null) {
                        put("servers", dnsSettings.resolvers())
                    } else {
                        putJsonArray("servers") { options.dnsServers.forEach { add(it) } }
                    }
                    val ipv4Only = !options.ipv6 || dnsSettings?.strategy == "ipv4_only"
                    put("queryStrategy", if (ipv4Only) "UseIPv4" else "UseIP")
                }
                put("dns", if (options.geoAvailable) dnsObject else withoutGeoDns(dnsObject))
            }

            if (options.stats) {
                put("stats", JsonObject(emptyMap()))
                put("policy", policyJson())
            }
        }
    }

    private fun DnsSettings.resolvers() = buildJsonArray {
        // Only plain domain rules can be represented by the core's DNS matcher.
        // Dropping another condition could send unrelated names to a direct resolver.
        val domains = rules.filter {
            it.enabled && !it.reject && !it.invert && it.processNames.isEmpty() && it.ruleSets.isEmpty()
        }.groupBy { it.serverTag }
        val primary = servers.first { it.tag == finalTag }
        for (entry in servers.sortedBy { it !== primary }) {
            val matched = domains[entry.tag].orEmpty().flatMap { it.domains }.filter { it.isNotBlank() }.distinct()
            val ruleOnly = entry !== primary && (entry.kind == DnsServerKind.LOCAL || entry.detour == "direct")
            if (ruleOnly && matched.isEmpty()) continue
            addJsonObject {
                val path = if (entry.kind.needsPath && entry.path.isNotBlank()) "/" + entry.path.trimStart('/') else ""
                put("address", entry.kind.address(entry.server) + path)
                entry.port?.let { put("port", it) }
                if (matched.isNotEmpty()) putJsonArray("domains") { matched.forEach { add(it) } }
                if (ruleOnly) put("skipFallback", true)
            }
        }
    }

    private fun patchRaw(
        doc: JsonObject,
        options: TunnelOptions,
        cfg: ProxyConfig,
    ): JsonObject {
        val mutable = doc.toMutableMap()
        mutable["log"] = logJson(options)
        mutable["inbounds"] = inbounds(options)

        (mutable["outbounds"] as? JsonArray)?.let { outbounds ->
            mutable["outbounds"] = withBatteryFriendlyKeepAlive(outbounds)
        }
        if (!options.geoAvailable) {
            (mutable["routing"] as? JsonObject)?.let { mutable["routing"] = withoutGeoRouting(it) }
            (mutable["dns"] as? JsonObject)?.let { mutable["dns"] = withoutGeoDns(it) }
        }

        if (options.stats) {
            if (mutable["stats"] !is JsonObject) mutable["stats"] = JsonObject(emptyMap())
            mutable["policy"] = withStatsPolicy(mutable["policy"] as? JsonObject)
        }

        (mutable["observatory"] as? JsonObject)?.let {
            mutable["observatory"] = withBatteryFriendlyProbes(it, mutable["outbounds"] as? JsonArray)
        }
        (mutable["burstObservatory"] as? JsonObject)?.let {
            mutable["burstObservatory"] = withBatteryFriendlyBurst(it)
        }

        (mutable["routing"] as? JsonObject)?.let { routing ->
            mutable["routing"] = withBalancerFallback(routing, mutable["outbounds"] as? JsonArray)
        }
        if (options.rules.any { it.enabled && it.hasMatcher } || options.dnsSettings?.enabled == true) {
            val generated = TunnelProfile { node ->
                if (node.id == cfg.id) doc.primaryOutbound() else resolve(node)
            }.build(cfg.copy(rawConfigJson = null), options)
            val originalOutbounds = (mutable["outbounds"] as? JsonArray).orEmpty()
            val originalRouting = mutable["routing"] as? JsonObject ?: JsonObject(emptyMap())
            val originalRules = (originalRouting["rules"] as? JsonArray).orEmpty()
            var prefix = "veil:"
            val occupied = originalOutbounds.mapNotNull { (it as? JsonObject)?.get("tag")?.jsonPrimitive?.content }
            while (occupied.any { it.startsWith(prefix) }) prefix += "veil:"
            fun namespaced(element: JsonElement, key: String = ""): JsonElement = when (element) {
                is JsonObject -> JsonObject(element.mapValues { (k, v) -> namespaced(v, k) })
                is JsonArray -> JsonArray(element.map { namespaced(it, key) })
                is JsonPrimitive -> if (element.isString && key in setOf("tag", "outboundTag", "balancerTag", "fallbackTag", "selector", "subjectSelector"))
                    JsonPrimitive(prefix + element.content) else element
            }
            val added = namespaced(generated) as JsonObject
            val addedRouting = added["routing"] as JsonObject

            val defaultRoute = originalRules.filterIsInstance<JsonObject>().lastOrNull {
                ("outboundTag" in it || "balancerTag" in it) &&
                    it.keys.all { key -> key in setOf("type", "network", "outboundTag", "balancerTag") }
            }
            val addedRules = (addedRouting["rules"] as JsonArray).dropLast(1).filterNot {
                (it as? JsonObject)?.get("outboundTag")?.jsonPrimitive?.content == prefix + ProfileTags.DNS_OUT &&
                    options.dnsSettings?.enabled != true
            }.map { element ->
                val rule = element as JsonObject
                if (rule["outboundTag"]?.jsonPrimitive?.content == prefix + ProfileTags.DEFAULT_SELECTOR && defaultRoute != null) {
                    JsonObject(rule.toMutableMap().apply {
                        remove("outboundTag")
                        defaultRoute["outboundTag"]?.let { put("outboundTag", it) }
                        defaultRoute["balancerTag"]?.let { put("balancerTag", it) }
                    })
                } else rule
            }
            mutable["outbounds"] = JsonArray(originalOutbounds + (added["outbounds"] as JsonArray))
            mutable["routing"] = JsonObject(originalRouting.toMutableMap().apply {
                put("rules", JsonArray(addedRules + originalRules))
                val balancers = (originalRouting["balancers"] as? JsonArray).orEmpty() +
                    (addedRouting["balancers"] as? JsonArray).orEmpty()
                if (balancers.isNotEmpty()) put("balancers", JsonArray(balancers))
            })
            (added["observatory"] as? JsonObject)?.let { extra ->
                val existing = mutable["observatory"] as? JsonObject ?: extra
                mutable["observatory"] = JsonObject(existing.toMutableMap().apply {
                    put("subjectSelector", JsonArray(((existing["subjectSelector"] as? JsonArray).orEmpty() +
                        (extra["subjectSelector"] as? JsonArray).orEmpty()).distinct()))
                })
            }
            if (options.dnsSettings?.enabled == true) generated["dns"]?.let { mutable["dns"] = it }
        }
        return JsonObject(mutable)
    }

    private fun logJson(options: TunnelOptions): JsonObject = buildJsonObject {
        put("loglevel", options.logLevel)
        put("access", if (options.logLevel == "debug") "" else "none")
        options.logFile?.takeIf { it.isNotEmpty() }?.let {
            put("error", it)

            if (options.logLevel == "debug") put("access", "$it.access")
        }
    }

    private fun policyJson(): JsonObject = buildJsonObject {
        putJsonObject("system") {
            put("statsOutboundUplink", true)
            put("statsOutboundDownlink", true)
        }
    }

    private fun inbounds(options: TunnelOptions) = buildJsonArray {
        addJsonObject {
            put("tag", "tun-in")
            put("port", 0)
            put("protocol", "tun")
            putJsonObject("settings") {
                put("name", options.inboundName)
                put("MTU", options.mtu)
            }
            putJsonObject("sniffing") {
                put("enabled", true)
                putJsonArray("destOverride") { add("http"); add("tls"); add("quic") }
                put("routeOnly", false)
            }
        }
    }
}
