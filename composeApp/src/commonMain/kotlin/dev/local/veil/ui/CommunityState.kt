package dev.local.veil.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.local.veil.core.AppSettings
import dev.local.veil.core.CommunityCatalog
import dev.local.veil.core.CommunityList
import dev.local.veil.core.RoutingRule
import dev.local.veil.core.RuleTarget
import dev.local.veil.platform.AppContainer
import dev.local.veil.platform.deleteFile
import dev.local.veil.platform.readTextFile
import dev.local.veil.platform.writeTextFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class CommunityState(
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val showBulletin: (String, BulletinKind) -> Unit,
    private val currentSettings: () -> AppSettings,
    private val saveSettings: (AppSettings) -> Unit,
    private val applyRouting: () -> Unit,
) {
    private val settings get() = currentSettings()

    data class CommunityCache(
        val domains: List<String> = emptyList(),
        val ips: List<String> = emptyList(),
        val updated: Long = 0L,
    ) {
        val isEmpty: Boolean get() = domains.isEmpty() && ips.isEmpty()
        val entryCount: Int get() = domains.size + ips.size
    }

    var communityCache by mutableStateOf<Map<String, CommunityCache>>(emptyMap())
        private set
    var communityBusy by mutableStateOf<Set<String>>(emptySet())
        private set
    var communityError by mutableStateOf<String?>(null)
        private set

    private val communityDirectory: String get() = "${container.geoDirectory}/community"

    suspend fun load(ids: List<String>) {
        val targets = (ids + CommunityCatalog.all.map { it.id }).distinct()
        val cached = targets.mapNotNull { id ->
            val list = CommunityCatalog.list(id) ?: return@mapNotNull null
            val domains = readTextFile("$communityDirectory/${list.id}.domains")
                ?: return@mapNotNull null
            val ips = readTextFile("$communityDirectory/${list.id}.ips").orEmpty()
            val updated = readTextFile("$communityDirectory/${list.id}.time")
                ?.trim()?.toLongOrNull() ?: 0L
            val entry = CommunityCache(
                domains = domains.lineSequence().filter { it.isNotBlank() }.toList(),
                ips = ips.lineSequence().filter { it.isNotBlank() }.toList(),
                updated = updated,
            )
            if (entry.isEmpty) null else list.id to entry
        }.toMap()
        withContext(Dispatchers.Main) { communityCache = cached }
    }

    private val communityLanguage: dev.local.veil.core.AppLanguage
        get() = when (settings.language) {
            dev.local.veil.core.AppLanguage.SYSTEM -> systemLanguage()
            else -> settings.language
        }

    fun communityList(id: String): CommunityList? = CommunityCatalog.list(id)

    fun isCommunitySelected(id: String): Boolean = id in settings.communityLists

    fun toggleCommunityList(id: String) {
        val next = if (id in settings.communityLists) {
            settings.communityLists - id
        } else {
            settings.communityLists + id
        }
        saveSettings(settings.copy(communityLists = next))
        if (id in next && communityCache[id] == null) refreshCommunity(listOf(id))
    }

    fun addCommunityLists(ids: List<String>) {
        val toAdd = ids.filter { CommunityCatalog.list(it) != null && it !in settings.communityLists }
        if (toAdd.isEmpty()) return
        saveSettings(settings.copy(communityLists = settings.communityLists + toAdd))
        val uncached = toAdd.filter { communityCache[it] == null }
        if (uncached.isNotEmpty()) refreshCommunity(uncached)
    }

    fun removeCommunityList(id: String) {
        if (id !in settings.communityLists) return
        saveSettings(settings.copy(communityLists = settings.communityLists - id))
    }

    fun setCommunityTarget(target: RuleTarget) {
        saveSettings(settings.copy(communityListTarget = target))
    }

    fun communityRules(): List<RoutingRule> = settings.communityLists.flatMap { id ->
        val list = CommunityCatalog.list(id) ?: return@flatMap emptyList()
        val cache = communityCache[id] ?: return@flatMap emptyList()
        dev.local.veil.core.communityRoutingRules(
            id = "community:$id",
            name = list.title(communityLanguage),
            target = settings.communityListTarget,
            domains = cache.domains,
            ips = cache.ips,
        )
    }

    fun refreshCommunity(ids: List<String> = settings.communityLists) {
        val todo = ids.distinct().filter { CommunityCatalog.list(it) != null && it !in communityBusy }
        if (todo.isEmpty()) return
        communityError = null
        communityBusy = communityBusy + todo
        scope.launch {
            try {
                var updatedAny = false
                for (id in todo) {
                    val list = CommunityCatalog.list(id) ?: continue
                    val domainsText = fetchText(CommunityCatalog.rawUrl(list.domainPath))
                    if (domainsText == null) {
                        communityError = tr(
                            "Не удалось скачать список «${list.title(communityLanguage)}»",
                            "Could not download “${list.title(communityLanguage)}”",
                        )
                        communityBusy = communityBusy - id
                        continue
                    }
                    val domains = withContext(Dispatchers.Default) { parseCommunityDomains(domainsText) }
                    // A missing subnet file is not fatal — matching macOS CommunityListManager.
                    val ipv4Text = list.ipv4Path?.let { fetchText(CommunityCatalog.rawUrl(it)) }
                    val ipv6Text = list.ipv6Path?.let { fetchText(CommunityCatalog.rawUrl(it)) }
                    val ips = withContext(Dispatchers.Default) {
                        buildList {
                            ipv4Text?.let { addAll(parseCommunityCidrs(it)) }
                            ipv6Text?.let { addAll(parseCommunityCidrs(it)) }
                        }.distinct()
                    }
                    if (domains.isEmpty() && ips.isEmpty()) {
                        communityError = tr(
                            "Список «${list.title(communityLanguage)}» пришёл пустым",
                            "The “${list.title(communityLanguage)}” list came back empty",
                        )
                        communityBusy = communityBusy - id
                        continue
                    }
                    val entry = CommunityCache(domains, ips, currentTimeMillis())
                    withContext(Dispatchers.IO) {
                        writeTextFile("$communityDirectory/$id.domains", domains.joinToString("\n"))
                        writeTextFile("$communityDirectory/$id.ips", ips.joinToString("\n"))
                        writeTextFile("$communityDirectory/$id.time", entry.updated.toString())
                    }
                    communityCache = communityCache + (id to entry)
                    communityBusy = communityBusy - id
                    updatedAny = true
                }
                if (updatedAny) applyRouting()
            } finally {
                communityBusy = communityBusy - todo.toSet()
            }
        }
    }

    fun refreshCommunityDue() {
        val stale = settings.communityLists.filter { id ->
            val updated = communityCache[id]?.updated ?: 0L
            currentTimeMillis() - updated > 24 * 3_600_000L
        }
        if (stale.isNotEmpty()) refreshCommunity(stale)
    }

    fun clearCommunityCache() {
        val dir = communityDirectory
        scope.launch(Dispatchers.IO) {
            CommunityCatalog.all.forEach { list ->
                deleteFile("$dir/${list.id}.domains")
                deleteFile("$dir/${list.id}.ips")
                deleteFile("$dir/${list.id}.time")
            }
        }
        communityCache = emptyMap()
        applyRouting()
        showBulletin(
            tr("Кэш списков очищен", "List cache cleared"),
            BulletinKind.SUCCESS,
        )
    }

    private suspend fun fetchText(url: String): String? = withContext(Dispatchers.IO) {
        try { container.subscriptions.fetch(url, hwid = null).getOrThrow().body }
        catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (_: Exception) { null }
    }

    private fun parseCommunityDomains(text: String): List<String> = text.lineSequence()
        .mapNotNull { raw ->
            val value = raw.substringBefore('#').trim().trim('.').lowercase()
            if (value.isEmpty() || value.any { it.isWhitespace() }) null else value
        }
        .distinct()
        .toList()

    private fun parseCommunityCidrs(text: String): List<String> = text.lineSequence()
        .mapNotNull { raw ->
            val value = raw.substringBefore('#').trim()
            if (value.isEmpty()) return@mapNotNull null
            if (value.contains('/') || value.contains(':') || value.contains('.')) value else null
        }
        .distinct()
        .toList()
}
