package dev.local.veil.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ProxyConfig
import dev.local.veil.platform.VpnStatus

internal val ServerSplitWidth = 720.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServersScreen(
    state: VeilState,
    status: VpnStatus,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier,
    now: Long = 0L,
    active: Boolean = true,
    onOpenReceive: () -> Unit = {},
    onAdd: () -> Unit = {},
    query: String = "",
    searchOpen: Boolean = false,
) {

    if (state.servers.isEmpty()) {
        Column(modifier.fillMaxSize()) {
            if (status.isConnected) {
                StatusCard(
                    status = status,
                    server = null,
                    onToggle = { state.toggleTunnel(status) },
                    now = now,
                    active = active,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            EmptyServers(onAdd = onAdd, onOpenReceive = onOpenReceive, modifier = Modifier.weight(1f), tv = state.isTv)
        }
        return
    }

    var byPing by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var aliveOnly by remember { mutableStateOf(false) }
    var selectedTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    val sortPings = if (byPing && !state.ping.pinging) state.ping.pings else null
    val reduceMotion = LocalReduceMotion.current
    var collapsed by remember { mutableStateOf<Set<String>>(emptySet()) }
    val seen = remember { mutableSetOf<Any>() }

    var sheetServer by remember { mutableStateOf<ProxyConfig?>(null) }
    var sheetGroup by remember { mutableStateOf<ServerListGroup?>(null) }
    var selectingManual by remember { mutableStateOf(false) }
    var selectedForDelete by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }

    val visibleServers = remember(state.servers, state.settings.annotations) { state.visibleServers }
    val availableTags = remember(visibleServers, state.settings.annotations) {
        visibleServers.flatMap { state.annotationFor(it.id).tags }.distinct().sorted()
    }
    val tags = selectedTags.intersect(availableTags.toSet())
    val needle = query.trim()
    var searchCollapsed by remember(searchOpen, needle) { mutableStateOf<Set<String>>(emptySet()) }
    val matchingServers = remember(visibleServers, state.settings.annotations, needle, tags, favoritesOnly) {
        visibleServers.filter { server ->
            (!favoritesOnly || state.annotationFor(server.id).pinned) &&
                (needle.isEmpty() || state.displayName(server).contains(needle, ignoreCase = true) ||
                server.endpoint.contains(needle, ignoreCase = true)) &&
                (tags.isEmpty() || state.annotationFor(server.id).tags.any { it in tags })
        }
    }
    val alivePings = if (aliveOnly) state.ping.pings else null
    val groups = remember(matchingServers, state.subscriptions, sortPings, alivePings, LocalLanguage.current) {
        val visible = if (alivePings == null) matchingServers else matchingServers.filter { alivePings[it.id] != null }
        val ordered = if (sortPings == null) visible else visible.sortedBy { sortPings[it.id] ?: Int.MAX_VALUE }

        val order = state.orderedSubscriptions.mapIndexed { index, sub -> sub.url to index }.toMap()
        val subByUrl = state.subscriptions.associateBy { it.url }
        ordered.groupBy { it.source }.entries
            .sortedBy { (source, _) -> source?.let { order[it] } ?: Int.MAX_VALUE }
            .map { (source, list) ->
            val subscription = source?.let { subByUrl[it] }
            ServerListGroup(
                key = source ?: "manual",
                title = when {
                    source == null -> tr("Вручную", "Manual")
                    subscription != null -> subscription.displayName
                    else -> source.substringAfter("://").substringBefore('/')
                },
                source = source,
                servers = list,
                subscription = subscription,
            )
        }
    }

    var positionBeforeSearch by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            positionBeforeSearch = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        } else {
            positionBeforeSearch?.let { (index, offset) ->
                listState.requestScrollToItem(index, offset)
                positionBeforeSearch = null
            }
        }
    }
    LaunchedEffect(searchOpen, needle) {
        if (searchOpen) listState.requestScrollToItem(0)
    }

    val manualGroupServers = groups.firstOrNull { it.source == null }?.servers.orEmpty()
    val manualGroupIds = remember(manualGroupServers) { manualGroupServers.map { it.id }.toSet() }
    val allManualIds = remember(state.servers) { state.servers.filter { it.source == null }.map { it.id }.toSet() }
    LaunchedEffect(allManualIds) {
        if (allManualIds.isEmpty()) {
            selectingManual = false
            selectedForDelete = emptySet()
        } else if (selectedForDelete.isNotEmpty()) {
            selectedForDelete = selectedForDelete.intersect(allManualIds)
        }
    }

    val selectedServer = state.selected?.let { server ->
        val alias = state.displayName(server)
        if (alias == server.name) server else server.copy(name = alias)
    }
    val selectedServerId = selectedServer?.id
    val background = serverBackground(state.settings, selectedServer?.name.orEmpty() + " " + state.selected?.name.orEmpty())
    // One small thumbnail per landscape, shared by all nodes in the list.
    val thumbnails = remember { mutableMapOf<Scenery, ImageBitmap>() }
    val showScenery = state.settings.backgroundMode == dev.local.veil.core.BackgroundMode.COUNTRY
    val serverList: @Composable (Modifier, Boolean, Boolean) -> Unit = { listModifier, withStatus, narrow ->
        Box(listModifier) {
        RefreshableBox(
            enabled = !state.isTv && !selectingManual,
            isRefreshing = state.busy,
            onRefresh = { state.refreshAll() },
            modifier = Modifier.fillMaxSize(),
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = if (selectingManual) 132.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
        if (withStatus && !searchOpen) {
            item(key = "status") {
                StatusCard(
                    status = status,
                    server = selectedServer,
                    background = background,
                    onToggle = { state.toggleTunnel(status) },
                    checkingServer = state.checkingServer,
                    now = now,
                    active = active,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        item(key = "server-controls") {
            ServerListControls(
                state = state,
                targets = matchingServers,
                byPing = byPing,
                aliveOnly = aliveOnly,
                favoritesOnly = favoritesOnly,
                onFavoritesOnly = { favoritesOnly = it },
                tags = tags,
                availableTags = availableTags,
                onSort = {
                    byPing = it
                    if (it && matchingServers.none { server -> server.id in state.ping.pings }) {
                        state.ping.pingTargets(matchingServers)
                    }
                },
                onAliveOnly = {
                    aliveOnly = it
                    if (it && matchingServers.none { server -> server.id in state.ping.pings }) {
                        state.ping.pingTargets(matchingServers)
                    }
                },
                onTag = { tag ->
                    selectedTags = if (tag in tags) tags - tag else tags + tag
                },
                onClearFilters = {
                    favoritesOnly = false
                    aliveOnly = false
                    selectedTags = emptySet()
                },
            )
        }

        if (groups.isEmpty()) {
            item {
                Text(
                    text = when {
                        aliveOnly && matchingServers.any { it.id in state.ping.pingingIds } ->
                            tr("Измеряем задержку…", "Measuring latency…")
                        aliveOnly && matchingServers.any { it.id in state.ping.pings } ->
                            tr("Нет ответивших серверов", "No servers responded")
                        aliveOnly && matchingServers.isNotEmpty() ->
                            tr("Запустите пинг, чтобы найти ответившие серверы", "Run ping to find responding servers")
                        favoritesOnly && tags.isEmpty() && query.isBlank() ->
                            tr("Нажмите звезду рядом с сервером, чтобы добавить его в избранное", "Tap the star next to a server to add it to favorites")
                        tags.isNotEmpty() || query.isNotBlank() ->
                            tr("Нет серверов по этим условиям", "No servers match")
                        else -> tr("Нет видимых серверов", "No visible servers")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.staggerIn(seen, "empty", 0).padding(top = 40.dp, start = 24.dp, end = 24.dp),
                )
            }
        } else {
            groups.forEachIndexed { groupIndex, group ->
                val collapsedGroups = if (needle.isEmpty()) collapsed else searchCollapsed
                val expanded = group.key !in collapsedGroups
                if (groupIndex > 0) {
                    item(key = "gap-${group.key}") { Spacer(Modifier.height(12.dp)) }
                }
                item(key = "header-${group.key}") {
                    GroupHeader(
                        modifier = if (state.isTv || reduceMotion) Modifier else Modifier.animateItem(),
                        group = group,
                        narrow = narrow,
                        expanded = expanded,
                        pinging = group.servers.any { it.id in state.ping.pingingIds },
                        pingEnabled = !state.ping.pinging,
                        onToggle = {
                            val next = if (expanded) collapsedGroups + group.key else collapsedGroups - group.key
                            if (needle.isEmpty()) collapsed = next else searchCollapsed = next
                        },
                        onPing = { state.ping.pingSource(group.source) },
                        onMore = { sheetGroup = group },
                    )
                }

                if (expanded) {
                    val isManualSelection = selectingManual && group.source == null
                    itemsIndexed(group.servers, key = { _, it -> it.id }) { i, server ->
                        val title = state.displayName(server)
                        val scene = if (showScenery) remember(server.name, title) {
                            Scenery.detect("$title ${server.name}")
                        } else null
                        ServerRow(
                            narrow = narrow,
                            thumbnail = scene?.let { thumbnails.getOrPut(it) { renderScenery(it, false, 240, 120) } },
                            modifier = if (state.isTv || reduceMotion) Modifier else Modifier.animateItem(),
                            first = false,
                            last = i == group.servers.lastIndex,
                            server = server,
                            selected = server.id == selectedServerId,
                            favorite = state.annotationFor(server.id).pinned,
                            onFavorite = { state.toggleFavorite(server.id) },
                            ping = state.ping.pings[server.id],
                            measured = server.id in state.ping.pings,
                            pinging = server.id in state.ping.pingingIds,
                            title = title,
                            selectionMode = isManualSelection,
                            checked = server.id in selectedForDelete,
                            onClick = {
                                if (isManualSelection) {
                                    selectedForDelete = if (server.id in selectedForDelete) {
                                        selectedForDelete - server.id
                                    } else {
                                        selectedForDelete + server.id
                                    }
                                } else {
                                    state.select(server.id, status)
                                }
                            },
                            onLongClick = { sheetServer = server },
                        )
                    }
                }
            }
        }
        }
        }
        AnimatedVisibility(
            visible = selectingManual,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            val allSelected = manualGroupIds.isNotEmpty() && manualGroupIds.all { it in selectedForDelete }
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            tr("Выбрано: ${selectedForDelete.size}", "Selected: ${selectedForDelete.size}"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    selectedForDelete = if (allSelected) {
                                        selectedForDelete - manualGroupIds
                                    } else {
                                        selectedForDelete + manualGroupIds
                                    }
                                },
                                enabled = manualGroupIds.isNotEmpty(),
                            ) {
                                Text(if (allSelected) tr("Снять все", "Clear") else tr("Выбрать все", "Select all"))
                            }
                            TextButton(onClick = {
                                selectingManual = false
                                selectedForDelete = emptySet()
                            }) {
                                Text(tr("Отмена", "Cancel"))
                            }
                        }
                    }
                    Button(
                        onClick = { confirmDeleteSelected = true },
                        enabled = selectedForDelete.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AppIcon(AppIcons.Trash, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(tr("Удалить (${selectedForDelete.size})", "Delete (${selectedForDelete.size})"))
                    }
                }
            }
        }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= ServerSplitWidth
        val availableWidth = maxWidth
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .width(minOf(400.dp, availableWidth * 0.40f))
                        .fillMaxHeight()

                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    StatusCard(
                        status = status,
                        server = selectedServer,
                        background = background,
                        onToggle = { state.toggleTunnel(status) },
                        checkingServer = state.checkingServer,
                        now = now,
                        active = active,
                    )
                }
                serverList(Modifier.weight(1f).fillMaxHeight(), false, false)
            }
        } else {
            serverList(Modifier.fillMaxSize(), true, maxWidth < 390.dp * LocalDensity.current.fontScale)
        }
    }

    sheetServer?.let { server ->
        ServerActionsSheet(
            state = state,
            status = status,
            server = server,
            onDismiss = { sheetServer = null },
        )
    }
    sheetGroup?.let { group ->
        SubscriptionActionsSheet(
            state = state,
            title = group.title,
            source = group.source,
            servers = state.servers.filter { it.source == group.source },
            collapsed = group.key in collapsed,
            onToggleCollapse = {
                collapsed = if (group.key in collapsed) collapsed - group.key else collapsed + group.key
            },
            onDismiss = { sheetGroup = null },
            onStartSelect = if (group.source == null) {
                {
                    collapsed = collapsed - group.key
                    searchCollapsed = searchCollapsed - group.key
                    selectedForDelete = emptySet()
                    selectingManual = true
                }
            } else null,
        )
    }
    if (confirmDeleteSelected && selectedForDelete.isNotEmpty()) {
        val count = selectedForDelete.size
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text(tr("Удалить выбранные?", "Delete selected?"), fontWeight = FontWeight.SemiBold) },
            text = { Text(tr("Серверов к удалению: $count. Это нельзя отменить.", "Servers to delete: $count. This cannot be undone.")) },
            confirmButton = {
                TextButton(onClick = {
                    val toDelete = selectedForDelete
                    confirmDeleteSelected = false
                    selectingManual = false
                    selectedForDelete = emptySet()
                    state.removeServers(toDelete)
                }) {
                    Text(tr("Удалить", "Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelected = false }) {
                    Text(tr("Отмена", "Cancel"))
                }
            },
        )
    }
}
