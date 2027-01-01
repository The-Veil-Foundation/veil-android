package org.veil.core

fun sortServersByPing(
    servers: List<ProxyConfig>,
    pings: Map<String, Int?>,
): List<ProxyConfig> {
    if (servers.size <= 1) return servers
    return servers.sortedWith(
        compareBy<ProxyConfig>(
            { server ->
                when {
                    server.isPlaceholder -> 3
                    server.id !in pings -> 1
                    pings[server.id] != null -> 0
                    else -> 2
                }
            },
            { server ->
                if (server.isPlaceholder) Int.MAX_VALUE else pings[server.id] ?: Int.MAX_VALUE
            },
        ),
    )
}

fun resolveHomeSourceKey(
    storedKey: String?,
    subscriptionUrls: List<String>,
    hasManualServers: Boolean,
    selectedServerSource: String?,
    hasSelectedServer: Boolean,
): String {
    val totalSources = subscriptionUrls.size + if (hasManualServers) 1 else 0
    if (totalSources <= 1) return SOURCE_FILTER_ALL
    if (storedKey == SOURCE_FILTER_ALL) return SOURCE_FILTER_ALL
    if (storedKey == SOURCE_FILTER_MANUAL && hasManualServers) return SOURCE_FILTER_MANUAL
    if (storedKey != null && storedKey in subscriptionUrls) return storedKey

    if (hasSelectedServer) {
        if (selectedServerSource != null && selectedServerSource in subscriptionUrls) {
            return selectedServerSource
        }
        if (selectedServerSource == null && hasManualServers) {
            return SOURCE_FILTER_MANUAL
        }
    }
    return subscriptionUrls.firstOrNull()
        ?: if (hasManualServers) SOURCE_FILTER_MANUAL else SOURCE_FILTER_ALL
}

fun resolveHomeRefreshTargets(
    activeSourceKey: String,
    subscriptions: List<Subscription>,
): List<Subscription> = when (activeSourceKey) {
    SOURCE_FILTER_ALL -> subscriptions
    SOURCE_FILTER_MANUAL -> emptyList()
    else -> subscriptions.filter { it.url == activeSourceKey }
}

fun reorderSubscriptions(
    current: List<Subscription>,
    orderedUrls: List<String>,
): List<Subscription> {
    if (current.size <= 1) return current
    val byUrl = current.associateBy { it.url }
    val seen = HashSet<String>(orderedUrls.size)
    val reordered = buildList(current.size) {
        orderedUrls.forEach { url ->
            if (seen.add(url)) byUrl[url]?.let(::add)
        }
        current.forEach { sub ->
            if (seen.add(sub.url)) add(sub)
        }
    }
    return reordered.filter { it.pinned } + reordered.filterNot { it.pinned }
}

fun moveSubscriptionInOrder(
    current: List<Subscription>,
    url: String,
    delta: Int,
): List<Subscription> {
    if (delta == 0 || current.size <= 1) return current
    val pinned = current.filter { it.pinned }.toMutableList()
    val unpinned = current.filterNot { it.pinned }.toMutableList()
    val bucket = if (pinned.any { it.url == url }) pinned else unpinned
    val index = bucket.indexOfFirst { it.url == url }
    val target = index + delta
    if (index < 0 || target !in bucket.indices) return current
    val item = bucket.removeAt(index)
    bucket.add(target, item)
    return pinned + unpinned
}
