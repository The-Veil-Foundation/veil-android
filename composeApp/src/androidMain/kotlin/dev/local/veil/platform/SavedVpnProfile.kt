package dev.local.veil.platform

import android.content.Context
import dev.local.veil.R
import dev.local.veil.core.AppLanguage
import dev.local.veil.core.AppSettings
import dev.local.veil.core.CommunityCatalog
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.SplitMode
import dev.local.veil.core.TunnelOptions
import dev.local.veil.core.communityRoutingRules
import dev.local.veil.ui.systemLanguage
import java.io.File

internal data class SavedVpnProfile(
    val server: ProxyConfig,
    val options: TunnelOptions,
    val settings: AppSettings,
    val config: String,
    val geoDirectory: String,
    val bootstrapHostsJson: String = "{}",
)

internal suspend fun loadSavedVpnProfile(context: Context, favoriteId: String? = null): SavedVpnProfile {
    val store = AndroidServerStore(context)
    val settings = AndroidSettingsStore(context).load().migrated()
    val servers = store.load()
    val selectedId = favoriteId ?: store.loadSelectedId()
    val group = settings.groups.firstOrNull { it.id == selectedId }
    val server = group?.representative(servers, settings.annotations)?.takeIf { !it.isPlaceholder }
        ?: servers.firstOrNull { it.id == selectedId && !it.isPlaceholder }
        ?: servers.firstOrNull { !it.isPlaceholder }
        ?: error(context.getString(R.string.vpn_controls_add_server))
    if (favoriteId != null) {
        val annotation = settings.annotations[favoriteId]
        check(server.id == favoriteId && annotation?.pinned == true && !annotation.hidden && !server.isPlaceholder)
    }
    check(!server.isPlaceholder) { context.getString(R.string.vpn_controls_add_server) }
    check(server.isUsable) { context.getString(R.string.vpn_controls_unsupported) }
    check(settings.splitMode != SplitMode.INCLUDE || settings.splitPackages.isNotEmpty()) {
        context.getString(R.string.vpn_controls_select_apps)
    }

    val geoDirectory = AndroidTunnelConfig.geoDirectory(context)
    val communityDirectory = File(geoDirectory, "community")
    val language = if (settings.language == AppLanguage.SYSTEM) systemLanguage() else settings.language
    val rules = settings.communityLists.flatMap { id ->
        val list = CommunityCatalog.list(id) ?: return@flatMap emptyList()
        val domains = readTextFile(File(communityDirectory, "$id.domains").path) ?: return@flatMap emptyList()
        val ips = readTextFile(File(communityDirectory, "$id.ips").path).orEmpty()
        communityRoutingRules(
            id = "community:$id",
            name = list.title(language),
            target = settings.communityListTarget,
            domains = domains.lineSequence().filter { it.isNotBlank() }.toList(),
            ips = ips.lineSequence().filter { it.isNotBlank() }.toList(),
        )
    }
    val options = settings.toTunnelOptions(servers = servers, group = group, communityRules = rules)
    val builder = AndroidTunnelConfig(geoDirectory.path, AndroidTunnelConfig.logFile(context).path)
    val config = builder.build(server, options)
    return SavedVpnProfile(server, options, settings, config, geoDirectory.path, "{}")
}
