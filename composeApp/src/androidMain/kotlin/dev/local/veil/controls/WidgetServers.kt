package dev.local.veil.controls

import dev.local.veil.core.AppSettings
import dev.local.veil.core.ProxyConfig

/** Use the saved server order, independent of temporary search and ping filters. */
internal class WidgetServers(servers: List<ProxyConfig>, settings: AppSettings, selectedId: String?) {
    private val group = settings.groups.firstOrNull { it.id == selectedId }
    val selected = group?.representative(servers, settings.annotations) ?: servers.firstOrNull { it.id == selectedId } ?: servers.firstOrNull()
    val name = selected?.let { settings.annotations[it.id]?.nameOverride?.ifBlank { it.name } ?: it.name }
    private val favorites = servers.filter { server ->
        val note = settings.annotations[server.id]
        note?.pinned == true && !note.hidden && server.isUsable && !server.isPlaceholder
    }
    val count = favorites.size
    val index = if (group == null) favorites.indexOfFirst { it.id == selected?.id } else -1
    val canSwitch = count > 1 || (count == 1 && index < 0)

    fun neighbor(next: Boolean): ProxyConfig? {
        if (!canSwitch) return null
        if (index < 0) return if (next) favorites.first() else favorites.last()
        return favorites[(index + (if (next) 1 else count - 1)) % count]
    }
}
