package dev.local.veil.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.Subscription
import dev.local.veil.platform.VpnStatus
import kotlinx.coroutines.launch

internal val ServerSplitWidth = 720.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ServersScreen(
    state: VeilState,
    status: VpnStatus,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier,
    now: Long = 0L,
    active: Boolean = true,
    onOpenReceive: () -> Unit = {},
    onOpenSpoofer: () -> Unit = {},
    onAdd: () -> Unit = {},
    onScanQr: (() -> Unit)? = null,
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    openFiltersSignal: Int = 0,
    startManualSelectSignal: Int = 0,
    onFilterActiveChange: (Boolean) -> Unit = {},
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
            EmptyServers(
                state = state,
                onAdd = onAdd,
                onOpenReceive = onOpenReceive,
                onOpenSpoofer = onOpenSpoofer,
                onScanQr = onScanQr,
                modifier = Modifier.weight(1f),
                tv = state.isTv,
            )
        }
        return
    }

    var byPing by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var aliveOnly by remember { mutableStateOf(false) }
    var selectedTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedCountries by remember { mutableStateOf<Set<String>>(emptySet()) }
    val sortPings = if (byPing && !state.ping.pinging) state.ping.pings else null
    val reduceMotion = LocalReduceMotion.current
    var collapsed by remember { mutableStateOf<Set<String>>(emptySet()) }
    val seen = remember { mutableSetOf<Any>() }
    val grouping = state.settings.listGrouping
    val language = LocalLanguage.current
    val russian = language == dev.local.veil.core.AppLanguage.RU

    var sheetServer by remember { mutableStateOf<ProxyConfig?>(null) }
    var sheetGroup by remember { mutableStateOf<ServerListGroup?>(null) }
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showChainSheet by remember { mutableStateOf(false) }
    var activeSourceKey by remember { mutableStateOf<String?>(null) } // null = All, "__manual__" = Manual, else subscription URL
    var selectingManual by remember { mutableStateOf(false) }
    var selectedForDelete by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }

    val orderedSubs = state.orderedSubscriptions
    val hasManualServers = remember(state.servers) { state.servers.any { it.source == null } }
    LaunchedEffect(orderedSubs, hasManualServers) {
        val current = activeSourceKey ?: return@LaunchedEffect
        val valid = (current == MANUAL_SOURCE_KEY && hasManualServers) || orderedSubs.any { it.url == current }
        if (!valid) activeSourceKey = null
    }
    val activeSub = remember(activeSourceKey, orderedSubs) {
        activeSourceKey?.takeIf { it != MANUAL_SOURCE_KEY }?.let { url -> orderedSubs.firstOrNull { it.url == url } }
    }

    val allVisibleServers = remember(state.servers, state.settings.annotations) { state.visibleServers }
    val visibleServers = remember(allVisibleServers, activeSourceKey) {
        when (activeSourceKey) {
            null -> allVisibleServers
            MANUAL_SOURCE_KEY -> allVisibleServers.filter { it.source == null }
            else -> allVisibleServers.filter { it.source == activeSourceKey }
        }
    }
    val countryByServer = remember(visibleServers, state.settings.annotations) {
        buildMap(visibleServers.size) {
            visibleServers.forEach { server ->
                if (!server.isPlaceholder) {
                    val code = dev.local.veil.core.NodeFacets.country(state.displayName(server), server.proto)
                        ?: dev.local.veil.core.NodeFacets.country(server.name, server.proto)
                    if (code != null) put(server.id, code)
                }
            }
        }
    }
    val availableCountries = remember(countryByServer) {
        countryByServer.values.distinct().sortedBy { dev.local.veil.core.NodeFacets.countryName(it, russian) }
    }
    val countries = selectedCountries.intersect(availableCountries.toSet())
    val availableTags = remember(visibleServers, state.settings.annotations) {
        visibleServers.flatMap { state.annotationFor(it.id).tags }.distinct().sorted()
    }
    val hasFavorites = remember(visibleServers, state.settings.annotations) {
        visibleServers.any { state.annotationFor(it.id).pinned }
    }
    val tags = selectedTags.intersect(availableTags.toSet())
    val needle = query.trim()
    val searchOpen = needle.isNotEmpty()
    var searchCollapsed by remember(searchOpen, needle) { mutableStateOf<Set<String>>(emptySet()) }
    val matchingServers = remember(visibleServers, state.settings.annotations, needle, tags, countries, countryByServer, favoritesOnly) {
        visibleServers.filter { server ->
            (!favoritesOnly || state.annotationFor(server.id).pinned) &&
                (needle.isEmpty() || state.displayName(server).contains(needle, ignoreCase = true) ||
                server.endpoint.contains(needle, ignoreCase = true)) &&
                (tags.isEmpty() || state.annotationFor(server.id).tags.any { it in tags }) &&
                (countries.isEmpty() || countryByServer[server.id] in countries)
        }
    }
    val alivePings = if (aliveOnly) state.ping.pings else null
    val groups = remember(matchingServers, state.subscriptions, sortPings, alivePings, grouping, countryByServer, state.settings.annotations, language) {
        val visible = if (alivePings == null) matchingServers else matchingServers.filter { alivePings[it.id] != null }
        val ordered = if (sortPings == null) visible else visible.sortedBy {
            if (it.isPlaceholder) Int.MAX_VALUE else sortPings[it.id] ?: Int.MAX_VALUE
        }

        when (grouping) {
            dev.local.veil.core.ListGrouping.SUBSCRIPTION -> {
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
                            isManual = source == null,
                        )
                    }
            }
            dev.local.veil.core.ListGrouping.COUNTRY -> {
                ordered.groupBy { server ->
                    if (server.isPlaceholder) "__info__" else countryByServer[server.id] ?: "__other__"
                }.entries
                    .sortedWith(compareBy({ it.key == "__other__" || it.key == "__info__" }, { it.key == "__info__" }, {
                        when (it.key) {
                            "__info__" -> tr("Инфо", "Info")
                            "__other__" -> tr("Другое", "Other")
                            else -> dev.local.veil.core.NodeFacets.countryName(it.key, russian)
                        }
                    }))
                    .map { (code, list) ->
                        val title = when (code) {
                            "__info__" -> tr("Инфо", "Info")
                            "__other__" -> tr("Другое", "Other")
                            else -> {
                                val flag = dev.local.veil.core.NodeFacets.flag(code)
                                val name = dev.local.veil.core.NodeFacets.countryName(code, russian)
                                if (flag.isNotEmpty()) "$flag $name" else name
                            }
                        }
                        ServerListGroup(key = "country:$code", title = title, source = null, servers = list)
                    }
            }
            dev.local.veil.core.ListGrouping.TAG -> {
                val buckets = LinkedHashMap<String, MutableList<ProxyConfig>>()
                ordered.forEach { server ->
                    val nodeTags = state.annotationFor(server.id).tags
                    if (nodeTags.isEmpty()) {
                        buckets.getOrPut("__untagged__") { ArrayList() }.add(server)
                    } else {
                        nodeTags.forEach { tag -> buckets.getOrPut(tag) { ArrayList() }.add(server) }
                    }
                }
                buckets.entries
                    .sortedWith(compareBy({ it.key == "__untagged__" }, { it.key.lowercase() }))
                    .map { (tag, list) ->
                        ServerListGroup(
                            key = "tag:$tag",
                            title = if (tag == "__untagged__") tr("Без тега", "Untagged") else tag,
                            source = null,
                            servers = list,
                        )
                    }
            }
            dev.local.veil.core.ListGrouping.PROTOCOL -> {
                ordered.groupBy { server ->
                    if (server.isPlaceholder) "__info__" else server.proto.wire.uppercase()
                }.entries
                    .sortedWith(compareBy({ it.key == "__info__" }, { it.key }))
                    .map { (proto, list) ->
                        ServerListGroup(
                            key = "proto:$proto",
                            title = if (proto == "__info__") tr("Инфо", "Info") else proto,
                            source = null,
                            servers = list,
                        )
                    }
            }
            dev.local.veil.core.ListGrouping.NONE -> {
                if (ordered.isEmpty()) emptyList()
                else listOf(ServerListGroup(key = "all", title = tr("Все серверы", "All servers"), source = null, servers = ordered))
            }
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

    val manualGroupServers = groups.firstOrNull { it.isManual }?.servers.orEmpty()
    val manualGroupIds = remember(manualGroupServers) { manualGroupServers.map { it.id }.toSet() }
    val allManualIds = remember(state.servers) { state.servers.filter { it.source == null }.map { it.id }.toSet() }
    val filtersActive = activeSourceKey != null || byPing || aliveOnly || countries.isNotEmpty() || tags.isNotEmpty() || grouping != dev.local.veil.core.ListGrouping.SUBSCRIPTION
    LaunchedEffect(filtersActive) { onFilterActiveChange(filtersActive) }
    var handledFiltersSignal by remember { mutableStateOf(openFiltersSignal) }
    var handledManualSelectSignal by remember { mutableStateOf(startManualSelectSignal) }
    LaunchedEffect(openFiltersSignal) {
        if (openFiltersSignal > handledFiltersSignal) {
            handledFiltersSignal = openFiltersSignal
            showFiltersSheet = true
        }
    }
    LaunchedEffect(startManualSelectSignal) {
        if (startManualSelectSignal > handledManualSelectSignal) {
            handledManualSelectSignal = startManualSelectSignal
            if (allManualIds.isNotEmpty()) {
                if (state.settings.listGrouping != dev.local.veil.core.ListGrouping.SUBSCRIPTION) {
                    state.saveSettings(state.settings.copy(listGrouping = dev.local.veil.core.ListGrouping.SUBSCRIPTION))
                }
                collapsed = collapsed - "manual"
                searchCollapsed = searchCollapsed - "manual"
                selectedForDelete = emptySet()
                selectingManual = true
            }
        }
    }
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
    val selectedLabel = selectedServer?.name.orEmpty() + " " + state.selected?.name.orEmpty()
    val selectedCountryFlag = remember(selectedServerId, selectedLabel, selectedServer?.proto) {
        val code = selectedServerId?.let { countryByServer[it] }
            ?: dev.local.veil.core.NodeFacets.country(selectedLabel, selectedServer?.proto)
        code?.let(dev.local.veil.core.NodeFacets::flag).orEmpty()
    }
    val background = serverBackground(state.settings, selectedLabel)
    // One small thumbnail per landscape, shared by all nodes in the list.
    val thumbnails = remember { mutableMapOf<Scenery, ImageBitmap>() }
    val showScenery = state.settings.backgroundMode == dev.local.veil.core.BackgroundMode.COUNTRY
    val serverList: @Composable (Modifier, Boolean, Boolean) -> Unit = { listModifier, withStatus, narrow ->
        Column(listModifier) {
        AnimatedVisibility(
            visible = selectingManual,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        ) {
            val allSelected = manualGroupIds.isNotEmpty() && manualGroupIds.all { it in selectedForDelete }
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    androidx.compose.material3.IconButton(
                        onClick = {
                            selectingManual = false
                            selectedForDelete = emptySet()
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        AppIcon(AppIcons.Close, contentDescription = tr("Отмена", "Cancel"), modifier = Modifier.size(20.dp))
                    }
                    Text(
                        tr("Выбрано: ${selectedForDelete.size}", "Selected: ${selectedForDelete.size}"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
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
                        Text(if (allSelected) tr("Снять", "Clear") else tr("Все", "All"))
                    }
                    Button(
                        onClick = { confirmDeleteSelected = true },
                        enabled = selectedForDelete.isNotEmpty(),
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(40.dp),
                    ) {
                        AppIcon(AppIcons.Trash, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(tr("Удалить", "Delete"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        RefreshableBox(
            enabled = !state.isTv && !selectingManual,
            isRefreshing = state.busy,
            onRefresh = { state.refreshAll() },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
        if (withStatus) {
            item(key = "status") {
                StatusCard(
                    status = status,
                    server = selectedServer,
                    background = background,
                    countryFlag = selectedCountryFlag,
                    onToggle = { state.toggleTunnel(status) },
                    checkingServer = state.checkingServer,
                    now = now,
                    active = active,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (state.settings.chainServerId != null) {
                item(key = "route-chain") {
                    RouteChainCard(
                        state = state,
                        onEdit = { showChainSheet = true },
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
        }
        item(key = "server-search-and-filters") {
            val activeSourceLabel = when {
                activeSub != null -> activeSub.displayName
                activeSourceKey == MANUAL_SOURCE_KEY -> tr("Вручную", "Manual")
                else -> null
            }
            val showActiveStrip = activeSourceLabel != null || aliveOnly || countries.isNotEmpty() || tags.isNotEmpty()
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SearchPill(
                        query = query,
                        onQueryChange = onQueryChange,
                        autoFocus = false,
                        resultCount = if (needle.isNotEmpty()) matchingServers.size else null,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasFavorites || favoritesOnly) {
                        val scheme = MaterialTheme.colorScheme
                        FilledTonalIconButton(
                            onClick = { favoritesOnly = !favoritesOnly },
                            shapes = IconButtonDefaults.shapes(
                                shape = CircleShape,
                                pressedShape = RoundedCornerShape(14.dp),
                            ),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (favoritesOnly) scheme.primaryContainer else scheme.surfaceContainer,
                                contentColor = if (favoritesOnly) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.size(46.dp).tvFocusRing(CircleShape),
                        ) {
                            AppIcon(
                                if (favoritesOnly) AppIcons.Favorite else AppIcons.NotFavorite,
                                contentDescription = tr("Избранное", "Favorites"),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                if (showActiveStrip) {
                    ActiveFiltersStrip(
                        activeSourceLabel = activeSourceLabel,
                        onClearSource = { activeSourceKey = null },
                        aliveOnly = aliveOnly,
                        countries = countries,
                        tags = tags,
                        russian = russian,
                        onToggleAlive = { aliveOnly = false },
                        onToggleCountry = { code ->
                            selectedCountries = if (code in countries) countries - code else countries + code
                        },
                        onToggleTag = { tag ->
                            selectedTags = if (tag in tags) tags - tag else tags + tag
                        },
                        onClear = {
                            activeSourceKey = null
                            favoritesOnly = false
                            aliveOnly = false
                            selectedTags = emptySet()
                            selectedCountries = emptySet()
                        },
                    )
                }
            }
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
                        favoritesOnly && tags.isEmpty() && countries.isEmpty() && query.isBlank() ->
                            tr("Удерживайте сервер и нажмите «В избранное»", "Long-press a server and tap Add to favorites")
                        tags.isNotEmpty() || countries.isNotEmpty() || query.isNotBlank() ->
                            tr("Нет серверов по этим условиям", "No servers match")
                        else -> tr("Нет видимых серверов", "No visible servers")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.staggerIn(seen, "empty", 0).padding(top = 40.dp, start = 24.dp, end = 24.dp),
                )
            }
        } else {
            val hideSingleSubHeader = activeSourceKey != null &&
                grouping == dev.local.veil.core.ListGrouping.SUBSCRIPTION &&
                groups.size == 1 &&
                needle.isEmpty()
            groups.forEachIndexed { groupIndex, group ->
                val collapsedGroups = if (needle.isEmpty()) collapsed else searchCollapsed
                val expanded = hideSingleSubHeader || group.key !in collapsedGroups
                if (groupIndex > 0) {
                    item(key = "gap-${group.key}") { Spacer(Modifier.height(12.dp)) }
                }
                if (!hideSingleSubHeader) {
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
                            onPing = {
                                if (group.source != null || group.isManual) state.ping.pingSource(group.source)
                                else state.ping.pingTargets(group.servers)
                            },
                            onMore = { if (group.subscription != null || group.isManual) sheetGroup = group },
                        )
                    }
                }

                if (expanded) {
                    val isManualSelection = selectingManual && group.isManual
                    itemsIndexed(group.servers, key = { _, it -> it.id }) { i, server ->
                        val title = state.displayName(server)
                        val scene = if (showScenery) remember(server.name, title) {
                            Scenery.detect("$title ${server.name}")
                        } else null
                        val flag = remember(server.id, countryByServer) {
                            countryByServer[server.id]?.let(dev.local.veil.core.NodeFacets::flag).orEmpty()
                        }
                        ServerRow(
                            narrow = narrow,
                            thumbnail = scene?.let { thumbnails.getOrPut(it) { renderScenery(it, false, 240, 120) } },
                            countryFlag = flag,
                            modifier = if (state.isTv || reduceMotion) Modifier else Modifier.animateItem(),
                            first = hideSingleSubHeader && i == 0,
                            last = i == group.servers.lastIndex,
                            server = server,
                            selected = server.id == selectedServerId,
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
                        countryFlag = selectedCountryFlag,
                        onToggle = { state.toggleTunnel(status) },
                        checkingServer = state.checkingServer,
                        now = now,
                        active = active,
                    )
                    if (state.settings.chainServerId != null) {
                        RouteChainCard(
                            state = state,
                            onEdit = { showChainSheet = true },
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                serverList(Modifier.weight(1f).fillMaxHeight(), false, false)
            }
        } else {
            serverList(Modifier.fillMaxSize(), true, maxWidth < 390.dp * LocalDensity.current.fontScale)
        }
    }

    if (showChainSheet) {
        ChainEntrySheet(
            state = state,
            onDismiss = { showChainSheet = false },
        )
    }

    if (showFiltersSheet) {
        FiltersSheet(
            state = state,
            subscriptions = orderedSubs,
            hasManualServers = hasManualServers,
            activeSourceKey = activeSourceKey,
            manualSourceKey = MANUAL_SOURCE_KEY,
            onSelectSource = { activeSourceKey = it },
            byPing = byPing,
            aliveOnly = aliveOnly,
            grouping = grouping,
            countries = countries,
            availableCountries = availableCountries,
            tags = tags,
            availableTags = availableTags,
            russian = russian,
            onSort = {
                byPing = it
                if (it && matchingServers.none { server -> !server.isPlaceholder && server.id in state.ping.pings }) {
                    state.ping.pingTargets(matchingServers)
                }
            },
            onGrouping = { next ->
                if (next != dev.local.veil.core.ListGrouping.SUBSCRIPTION) {
                    selectingManual = false
                    selectedForDelete = emptySet()
                }
                state.saveSettings(state.settings.copy(listGrouping = next))
            },
            onAliveOnly = {
                aliveOnly = it
                if (it && matchingServers.none { server -> !server.isPlaceholder && server.id in state.ping.pings }) {
                    state.ping.pingTargets(matchingServers)
                }
            },
            onCountry = { code ->
                selectedCountries = if (code in countries) countries - code else countries + code
            },
            onTag = { tag ->
                selectedTags = if (tag in tags) tags - tag else tags + tag
            },
            onClearFilters = {
                favoritesOnly = false
                aliveOnly = false
                selectedTags = emptySet()
                selectedCountries = emptySet()
            },
            onDismiss = { showFiltersSheet = false },
        )
    }
    sheetServer?.let { server ->
        ServerActionsSheet(
            state = state,
            status = status,
            server = server,
            onDismiss = { sheetServer = null },
            onStartSelect = if (server.source == null) {
                {
                    if (state.settings.listGrouping != dev.local.veil.core.ListGrouping.SUBSCRIPTION) {
                        state.saveSettings(state.settings.copy(listGrouping = dev.local.veil.core.ListGrouping.SUBSCRIPTION))
                    }
                    collapsed = collapsed - "manual"
                    searchCollapsed = searchCollapsed - "manual"
                    selectedForDelete = setOf(server.id)
                    selectingManual = true
                }
            } else null,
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
            onStartSelect = if (group.isManual) {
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

private const val MANUAL_SOURCE_KEY = "__manual__"
