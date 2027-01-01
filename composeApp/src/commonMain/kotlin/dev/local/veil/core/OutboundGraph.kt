package dev.local.veil.core

internal object ProfileTags {
    const val DEFAULT_SELECTOR = "proxy"
    const val DIRECT = "direct"
    const val BLOCK = "block"
    const val DNS_OUT = "dns-out"

    fun server(id: String): String = "srv-" + id.lowercase()
    fun group(id: String): String = "grp-" + id.lowercase()
}

internal class OutboundGraph private constructor(

    val servers: List<ProxyConfig>,

    val groups: List<Pair<ServerGroup, List<ProxyConfig>>>,
) {

    private val tags: Set<String> =
        servers.map { ProfileTags.server(it.id) }.toSet() + groups.map { ProfileTags.group(it.first.id) }

    fun tagFor(target: RuleTarget): String {
        val tag = target.tag()
        return if (target.needsProfile && tag !in tags) ProfileTags.DEFAULT_SELECTOR else tag
    }

    companion object {

        fun build(
            rules: List<RoutingRule>,
            servers: List<ProxyConfig>,
            groups: List<ServerGroup>,
            annotations: Map<String, NodeAnnotation> = emptyMap(),
        ): OutboundGraph {
            val targets = rules.filter { it.enabled }.map { it.target }
                .filter { it.needsProfile }
                .distinct()
            val byId = servers.associateBy { it.id }
            val wantedServers = LinkedHashMap<String, ProxyConfig>()
            val builtGroups = mutableListOf<Pair<ServerGroup, List<ProxyConfig>>>()

            for (target in targets) {
                val id = target.id ?: continue
                when (target.kind) {
                    TargetKind.SERVER -> byId[id]?.takeIf { it.isUsable && !it.isPlaceholder }?.let { wantedServers[it.id] = it }
                    TargetKind.GROUP -> {
                        val group = groups.firstOrNull { it.id == id } ?: continue
                        val members = group.members(servers, annotations).filter { it.isUsable && !it.isPlaceholder }
                        if (members.isEmpty()) continue
                        members.forEach { wantedServers[it.id] = it }
                        builtGroups += group to members
                    }
                    else -> Unit
                }
            }
            return OutboundGraph(wantedServers.values.toList(), builtGroups)
        }
    }
}
