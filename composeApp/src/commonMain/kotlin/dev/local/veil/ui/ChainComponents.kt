package dev.local.veil.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.NodeFacets
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.SplitMode

/**
 * Compact multi-hop route card shown on the Servers screen below StatusCard
 * whenever a chain entry server is configured.
 */
@Composable
internal fun RouteChainCard(
    state: VeilState,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chainId = state.settings.chainServerId ?: return
    val entry = state.servers.firstOrNull { it.id == chainId }
    val exit = state.selected
    val scheme = MaterialTheme.colorScheme

    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppIcon(AppIcons.Routing, tint = scheme.primary, modifier = Modifier.size(16.dp))
                Text(
                    tr("Цепочка серверов", "Server chain"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { state.saveSettings(state.settings.copy(chainServerId = null)) },
                    modifier = Modifier.size(38.dp),
                ) {
                    AppIcon(
                        AppIcons.Close,
                        contentDescription = tr("Отключить цепочку", "Disable chain"),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                AppIcon(AppIcons.ChevronRight, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }

            RouteChainVisual(
                state = state,
                entry = entry,
                entryConfigured = true,
                exit = exit,
            )
        }
    }
}

/**
 * Server chain card on the Routing screen.
 */
@Composable
internal fun ChainRoutingCard(
    state: VeilState,
    onChooseEntry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chainId = state.settings.chainServerId
    val entry = chainId?.let { id -> state.servers.firstOrNull { it.id == id } }
    val exit = state.selected
    val scheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AccentIcon(
                    AppIcons.Routing,
                    if (chainId != null) Accent.PRIMARY else Accent.SECONDARY,
                    42.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        tr("Цепочка серверов", "Server chain"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        tr(
                            "Трафик идёт через входной сервер к выбранному выходному.",
                            "Traffic routes through an entry server to your selected exit.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            if (chainId != null) {
                RouteChainVisual(
                    state = state,
                    entry = entry,
                    entryConfigured = true,
                    exit = exit,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onChooseEntry,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        if (chainId != null) tr("Изменить входной сервер", "Change entry server")
                        else tr("Выбрать входной сервер", "Choose entry server"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (chainId != null) {
                    TextButton(
                        onClick = { state.saveSettings(state.settings.copy(chainServerId = null)) },
                    ) {
                        Text(tr("Отключить", "Turn off"))
                    }
                }
            }
        }
    }
}

/**
 * Compact card on the Routing screen leading directly to Split Tunneling.
 */
@Composable
internal fun SplitTunnelRoutingCard(
    state: VeilState,
    onOpenSplit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = state.settings
    val scheme = MaterialTheme.colorScheme
    val active = settings.splitMode != SplitMode.OFF
    val subtitle = when (settings.splitMode) {
        SplitMode.OFF -> tr("Выключен", "Off")
        SplitMode.EXCLUDE -> tr("Все приложения, кроме ${settings.splitPackages.size}", "All apps except ${settings.splitPackages.size}")
        SplitMode.INCLUDE -> tr("Только выбранные приложения (${settings.splitPackages.size})", "Only selected apps (${settings.splitPackages.size})")
    }

    Surface(
        onClick = onOpenSplit,
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AccentIcon(
                AppIcons.Devices,
                if (active) Accent.PRIMARY else Accent.SECONDARY,
                42.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    tr("Раздельный туннель", "Split tunneling"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            AppIcon(AppIcons.ChevronRight, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun RouteChainVisual(
    state: VeilState,
    entry: ProxyConfig?,
    entryConfigured: Boolean,
    exit: ProxyConfig?,
    modifier: Modifier = Modifier,
) {
    if (!entryConfigured) return
    val scheme = MaterialTheme.colorScheme
    val sameAsExit = entry != null && exit != null && entry.id == exit.id
    val exitLabel = state.activeGroup?.name?.takeIf { it.isNotBlank() }
        ?: exit?.let { state.displayName(it) }
        ?: tr("Не выбран", "Not selected")

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (entry != null && !sameAsExit) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HopPill(
                    role = tr("Вход", "Entry"),
                    protocol = entry.proto.displayName,
                    title = state.displayName(entry),
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                )
                HopArrow()
                HopPill(
                    role = tr("Выход", "Exit"),
                    protocol = exit?.proto?.displayName,
                    title = exitLabel,
                    containerColor = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                )
            }
        }

        if (sameAsExit) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppIcon(AppIcons.Danger, tint = scheme.error, modifier = Modifier.size(14.dp))
                Text(
                    tr(
                        "Вход и выход совпадают — выберите другой входной сервер.",
                        "Entry and exit are the same server — choose a different entry.",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.error,
                )
            }
        } else if (entry == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppIcon(AppIcons.Danger, tint = scheme.error, modifier = Modifier.size(14.dp))
                Text(
                    tr(
                        "Входной сервер удалён — выберите новый или отключите цепочку.",
                        "Entry server was removed — pick another or turn off.",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.error,
                )
            }
        }
    }
}

@Composable
private fun HopPill(
    role: String,
    protocol: String?,
    title: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp).widthIn(max = 180.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    role,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.75f),
                    maxLines = 1,
                )
                if (!protocol.isNullOrBlank()) {
                    Text(
                        protocol,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.65f),
                        maxLines = 1,
                    )
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HopArrow() {
    AppIcon(
        AppIcons.ChevronRight,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.size(16.dp),
    )
}

/**
 * Bottom sheet for choosing or clearing the entry server in a server chain.
 */
@Composable
internal fun ChainEntrySheet(
    state: VeilState,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val russian = LocalLanguage.current == dev.local.veil.core.AppLanguage.RU

    var query by remember { mutableStateOf("") }

    val currentChainId = state.settings.chainServerId
    val currentEntry = currentChainId?.let { id -> state.servers.firstOrNull { it.id == id } }
    val exitServer = state.selected

    val allCandidates = remember(state.servers, state.settings.annotations) {
        state.visibleServers.filter { it.isUsable && !it.isPlaceholder }
    }
    val needle = query.trim().lowercase()
    val filtered = remember(allCandidates, needle, russian) {
        if (needle.isEmpty()) {
            allCandidates
        } else {
            allCandidates.filter { srv ->
                val name = state.displayName(srv).lowercase()
                val country = NodeFacets.country(name, srv.proto)?.let { NodeFacets.countryName(it, russian).lowercase() }.orEmpty()
                name.contains(needle) ||
                    srv.endpoint.lowercase().contains(needle) ||
                    srv.proto.displayName.lowercase().contains(needle) ||
                    country.contains(needle)
            }
        }
    }

    data class ChainGroup(val title: String, val servers: List<ProxyConfig>)
    val groups = remember(filtered, state.orderedSubscriptions) {
        val bySource = filtered.groupBy { it.source }
        buildList {
            state.orderedSubscriptions.forEach { sub ->
                val list = bySource[sub.url].orEmpty()
                if (list.isNotEmpty()) add(ChainGroup(sub.displayName, list))
            }
            val manual = bySource[null].orEmpty()
            if (manual.isNotEmpty()) add(ChainGroup(tr("Вручную", "Manual"), manual))
            val knownUrls = state.orderedSubscriptions.mapTo(HashSet()) { it.url }
            bySource.forEach { (src, list) ->
                if (src != null && src !in knownUrls && list.isNotEmpty()) {
                    add(ChainGroup(src.substringAfter("://").substringBefore('/'), list))
                }
            }
        }
    }

    VeilBottomSheet(onDismiss = onDismiss) { dismissSmooth ->
        SheetHeader(
            title = tr("Цепочка серверов", "Server chain"),
            icon = AppIcons.Routing,
            onClose = { dismissSmooth {} },
        )

        if (currentChainId != null) {
            RouteChainVisual(
                state = state,
                entry = currentEntry,
                entryConfigured = true,
                exit = exitServer,
            )
        }

        if (allCandidates.size >= 6) {
            SearchPill(
                query = query,
                onQueryChange = { query = it },
                placeholder = tr("Поиск серверов…", "Search servers…"),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            item(key = "direct") {
                val selected = currentChainId == null
                Surface(
                    onClick = {
                        dismissSmooth {
                            state.saveSettings(state.settings.copy(chainServerId = null))
                        }
                    },
                    shape = RoundedCornerShape(22.dp),
                    color = if (selected) scheme.primaryContainer else scheme.surfaceContainerLow,
                    contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (selected) scheme.primary else scheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            AppIcon(
                                if (selected) AppIcons.Check else AppIcons.ChevronRight,
                                tint = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            tr("Напрямую (без цепочки)", "Direct (no chain)"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (groups.isEmpty()) {
                item(key = "empty") {
                    Text(
                        if (needle.isNotEmpty()) tr("Ничего не найдено", "No matching servers")
                        else tr("Нет доступных серверов", "No available servers"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
                    )
                }
            }

            groups.forEach { group ->
                item(key = "header:${group.title}") {
                    SheetSectionLabel(group.title)
                }
                itemsIndexed(group.servers, key = { _, srv -> srv.id }) { index, srv ->
                    val selected = currentChainId == srv.id
                    val isExit = exitServer?.id == srv.id
                    val displayName = state.displayName(srv)
                    val flag = NodeFacets.country(displayName, srv.proto)?.let(NodeFacets::flag)
                    val pingMs = state.ping.pings[srv.id]
                    val top = if (index == 0) 20.dp else 6.dp
                    val bottom = if (index == group.servers.lastIndex) 20.dp else 6.dp

                    Surface(
                        onClick = {
                            dismissSmooth {
                                state.saveSettings(state.settings.copy(chainServerId = srv.id))
                            }
                        },
                        enabled = !isExit || selected,
                        shape = RoundedCornerShape(
                            topStart = top,
                            topEnd = top,
                            bottomStart = bottom,
                            bottomEnd = bottom,
                        ),
                        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerLow,
                        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                        modifier = Modifier.fillMaxWidth().alpha(if (isExit && !selected) 0.55f else 1f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    if (flag != null && !displayName.contains(flag)) "$flag $displayName" else displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isExit) {
                                    Text(
                                        tr("Выходной сервер", "Exit server"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            srv.proto.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                        Text(
                                            srv.endpoint,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                    }
                                }
                            }
                            if (pingMs != null && pingMs > 0) {
                                Text(
                                    tr("$pingMs мс", "$pingMs ms"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                                if (selected) {
                                    AppIcon(AppIcons.Check, tint = scheme.primary, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
