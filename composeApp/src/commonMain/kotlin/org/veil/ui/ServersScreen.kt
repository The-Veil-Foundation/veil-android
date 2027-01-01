package org.veil.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.veil.core.ConnectionStyle
import org.veil.core.ListGrouping
import org.veil.core.ProxyConfig
import org.veil.core.SOURCE_FILTER_ALL
import org.veil.core.SOURCE_FILTER_MANUAL
import org.veil.core.ServerSortOrder
import org.veil.core.resolveHomeRefreshTargets
import org.veil.core.resolveHomeSourceKey
import org.veil.core.sortServersByPing
import org.veil.platform.PlatformBackHandler
import org.veil.platform.VpnStatus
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
    onOpenSourceSettings: (String) -> Unit = {},
    onAdd: () -> Unit = {},
    onScanQr: (() -> Unit)? = null,
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    openFiltersSignal: Int = 0,
    startSelectSignal: Int = 0,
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

    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val byPing = state.settings.serverSortOrder == ServerSortOrder.PING
    val effectiveStyle = if (state.isTv) ConnectionStyle.CARD else state.settings.connectionStyle
    val hasTopCard = effectiveStyle == ConnectionStyle.CARD || effectiveStyle == ConnectionStyle.COMPACT
    val hasBottomControl = effectiveStyle == ConnectionStyle.BOTTOM_BAR || effectiveStyle == ConnectionStyle.FLOATING

    val favoritesOnly = state.homeFavoritesOnly
    val aliveOnly = state.homeAliveOnly
    val selectedTags = state.homeSelectedTags
    val selectedCountries = state.homeSelectedCountries
    val sortPings = if (byPing) state.ping.pings else null
    val reduceMotion = LocalReduceMotion.current
    val collapsed = state.settings.collapsedGroups
    val grouping = state.settings.listGrouping
    val language = LocalLanguage.current
    val russian = language == org.veil.core.AppLanguage.RU

    var sheetServer by remember { mutableStateOf<ProxyConfig?>(null) }
    var sheetGroup by remember { mutableStateOf<ServerListGroup?>(null) }
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showChainSheet by remember { mutableStateOf(false) }
    var selectingServers by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }

    val orderedSubs = state.orderedSubscriptions
    val allVisibleServers = remember(state.servers, state.settings.annotations) { state.visibleServers }
    val hasManualServers = remember(state.servers) { state.servers.any { it.source == null } }
    val selectedSource = state.selected?.source
    val hasSelectedServer = state.selected != null
    val resolvedSourceKey = remember(
        state.settings.homeSourceKey,
        orderedSubs,
        hasManualServers,
        selectedSource,
        hasSelectedServer,
    ) {
        resolveHomeSourceKey(
            storedKey = state.settings.homeSourceKey,
            subscriptionUrls = orderedSubs.map { it.url },
            hasManualServers = hasManualServers,
            selectedServerSource = selectedSource,
            hasSelectedServer = hasSelectedServer,
        )
    }

    val manualLabel = tr("Вручную", "Manual")
    val allLabel = tr("Все", "All")
    val sourceTabs = remember(orderedSubs, hasManualServers, allVisibleServers, manualLabel, allLabel) {
        val countsBySource = allVisibleServers.groupingBy { it.source }.eachCount()
        buildList {
            orderedSubs.forEach { sub ->
                add(
                    SourceTabItem(
                        key = sub.url,
                        label = sub.displayName,
                        count = countsBySource[sub.url] ?: 0,
                        subscription = sub,
                    ),
                )
            }
            if (hasManualServers) {
                add(
                    SourceTabItem(
                        key = SOURCE_FILTER_MANUAL,
                        label = manualLabel,
                        count = countsBySource[null] ?: 0,
                        isManual = true,
                    ),
                )
            }
            add(
                SourceTabItem(
                    key = SOURCE_FILTER_ALL,
                    label = allLabel,
                    count = allVisibleServers.size,
                ),
            )
        }
    }

    fun selectSource(key: String) {
        if (key == resolvedSourceKey && state.settings.homeSourceKey == key) return
        state.saveSettings(state.settings.copy(homeSourceKey = key))
        scope.launch { listState.scrollToItem(0) }
    }

    val refreshTargets = remember(resolvedSourceKey, orderedSubs) {
        resolveHomeRefreshTargets(resolvedSourceKey, orderedSubs)
    }
    val visibleServers = remember(allVisibleServers, resolvedSourceKey) {
        when (resolvedSourceKey) {
            SOURCE_FILTER_ALL -> allVisibleServers
            SOURCE_FILTER_MANUAL -> allVisibleServers.filter { it.source == null }
            else -> allVisibleServers.filter { it.source == resolvedSourceKey }
        }
    }
    val countryByServer = remember(visibleServers, state.settings.annotations) {
        buildMap(visibleServers.size) {
            visibleServers.forEach { server ->
                if (!server.isPlaceholder) {
                    val code = org.veil.core.NodeFacets.country(state.displayName(server), server.proto)
                        ?: org.veil.core.NodeFacets.country(server.name, server.proto)
                    if (code != null) put(server.id, code)
                }
            }
        }
    }
    val availableCountries = remember(countryByServer) {
        countryByServer.values.distinct().sortedBy { org.veil.core.NodeFacets.countryName(it, russian) }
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
    val otherSourcesMatches = remember(allVisibleServers, resolvedSourceKey, needle, state.settings.annotations) {
        if (needle.isEmpty() || resolvedSourceKey == SOURCE_FILTER_ALL) 0
        else allVisibleServers.count { server ->
            val inCurrent = when (resolvedSourceKey) {
                SOURCE_FILTER_MANUAL -> server.source == null
                else -> server.source == resolvedSourceKey
            }
            !inCurrent && (state.displayName(server).contains(needle, ignoreCase = true) ||
                server.endpoint.contains(needle, ignoreCase = true))
        }
    }
    val alivePings = if (aliveOnly) state.ping.pings else null
    val groups = remember(matchingServers, state.subscriptions, sortPings, alivePings, grouping, countryByServer, state.settings.annotations, language) {
        val visible = if (alivePings == null) matchingServers else matchingServers.filter { alivePings[it.id] != null }
        val ordered = if (sortPings == null) visible else sortServersByPing(visible, sortPings)

        when (grouping) {
            ListGrouping.SUBSCRIPTION -> {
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
            ListGrouping.COUNTRY -> {
                ordered.groupBy { server ->
                    if (server.isPlaceholder) "__info__" else countryByServer[server.id] ?: "__other__"
                }.entries
                    .sortedWith(compareBy({ it.key == "__other__" || it.key == "__info__" }, { it.key == "__info__" }, {
                        when (it.key) {
                            "__info__" -> tr("Инфо", "Info")
                            "__other__" -> tr("Другое", "Other")
                            else -> org.veil.core.NodeFacets.countryName(it.key, russian)
                        }
                    }))
                    .map { (code, list) ->
                        val title = when (code) {
                            "__info__" -> tr("Инфо", "Info")
                            "__other__" -> tr("Другое", "Other")
                            else -> {
                                val flag = org.veil.core.NodeFacets.flag(code)
                                val name = org.veil.core.NodeFacets.countryName(code, russian)
                                if (flag.isNotEmpty()) "$flag $name" else name
                            }
                        }
                        ServerListGroup(key = "country:$code", title = title, source = null, servers = list)
                    }
            }
            ListGrouping.TAG -> {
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
            ListGrouping.PROTOCOL -> {
                ordered.groupBy { server ->
                    if (server.isPlaceholder) "__info__" else server.proto.displayName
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
            ListGrouping.NONE -> {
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

    val visibleSelectableIds = remember(groups) {
        groups.flatMap { it.servers }.filterNot { it.isPlaceholder }.map { it.id }.toSet()
    }
    val allSelectableIds = remember(state.servers) {
        state.servers.filterNot { it.isPlaceholder }.map { it.id }.toSet()
    }
    val allManualIds = remember(state.servers) {
        state.servers.filter { it.source == null && !it.isPlaceholder }.map { it.id }.toSet()
    }
    val selectedManualIds = remember(selectedIds, allManualIds) { selectedIds.intersect(allManualIds) }
    val allSelectedFavorite = remember(selectedIds, state.settings.annotations) {
        selectedIds.isNotEmpty() && selectedIds.all { state.annotationFor(it).pinned }
    }
    PlatformBackHandler(enabled = selectingServers) {
        selectingServers = false
        selectedIds = emptySet()
    }
    val filtersActive = aliveOnly || countries.isNotEmpty() || tags.isNotEmpty()
    LaunchedEffect(filtersActive) { onFilterActiveChange(filtersActive) }
    var handledFiltersSignal by remember { mutableStateOf(openFiltersSignal) }
    var handledSelectSignal by remember { mutableStateOf(startSelectSignal) }
    LaunchedEffect(openFiltersSignal) {
        if (openFiltersSignal > handledFiltersSignal) {
            handledFiltersSignal = openFiltersSignal
            showFiltersSheet = true
        }
    }
    LaunchedEffect(startSelectSignal) {
        if (startSelectSignal > handledSelectSignal) {
            handledSelectSignal = startSelectSignal
            if (allSelectableIds.isNotEmpty()) {
                selectedIds = emptySet()
                selectingServers = true
            }
        }
    }
    LaunchedEffect(allSelectableIds) {
        if (allSelectableIds.isEmpty()) {
            selectingServers = false
            selectedIds = emptySet()
        } else if (selectedIds.isNotEmpty()) {
            selectedIds = selectedIds.intersect(allSelectableIds)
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
            ?: org.veil.core.NodeFacets.country(selectedLabel, selectedServer?.proto)
        code?.let(org.veil.core.NodeFacets::flag).orEmpty()
    }
    val activePingTarget = state.checkingServer ?: state.selected
    val activePingId = activePingTarget?.id
    val activeQuickPingMs = activePingId?.let { state.ping.pings[it] }
    val activeQuickPingMeasured = activePingId != null && activePingId in state.ping.pings
    val activeQuickPinging = activePingId != null &&
        (state.ping.quickPingingId == activePingId || activePingId in state.ping.pingingIds)
    val triggerQuickPing: (() -> Unit)? = activePingTarget
        ?.takeIf { !it.isPlaceholder }
        ?.let { target -> { state.ping.quickPing(target) } }
    val background = serverBackground(state.settings, selectedLabel)
    val thumbnails = remember { mutableMapOf<Scenery, ImageBitmap>() }
    val showScenery = state.settings.backgroundMode == org.veil.core.BackgroundMode.COUNTRY

    val topConnectionHeader: @Composable (Modifier) -> Unit = { headerModifier ->
        when (effectiveStyle) {
            ConnectionStyle.COMPACT -> CompactConnectionCard(
                status = status,
                server = selectedServer,
                onToggle = { state.toggleTunnel(status) },
                checkingServer = state.checkingServer,
                now = now,
                active = active,
                quickPingMs = activeQuickPingMs,
                quickPingMeasured = activeQuickPingMeasured,
                quickPinging = activeQuickPinging,
                onQuickPing = triggerQuickPing,
                modifier = headerModifier,
            )
            else -> StatusCard(
                status = status,
                server = selectedServer,
                background = background,
                countryFlag = selectedCountryFlag,
                onToggle = { state.toggleTunnel(status) },
                checkingServer = state.checkingServer,
                now = now,
                active = active,
                quickPingMs = activeQuickPingMs,
                quickPingMeasured = activeQuickPingMeasured,
                quickPinging = activeQuickPinging,
                onQuickPing = triggerQuickPing,
                modifier = headerModifier,
            )
        }
    }

    val serverList: @Composable (Modifier, Boolean, Boolean) -> Unit = { listModifier, withTopStatus, withBottomOverlay ->
        Box(listModifier) {
            Column(Modifier.fillMaxSize()) {
                if (sourceTabs.size > 2) {
                    SourceTabsBar(
                        tabs = sourceTabs,
                        activeKey = resolvedSourceKey,
                        onSelect = ::selectSource,
                        onLongPressTab = { tabItem ->
                            val targetSource = if (tabItem.isManual) null else tabItem.subscription?.url
                            sheetGroup = ServerListGroup(
                                key = targetSource ?: "manual",
                                title = tabItem.label,
                                source = targetSource,
                                servers = state.servers.filter { it.source == targetSource },
                                subscription = tabItem.subscription,
                                isManual = tabItem.isManual,
                            )
                        },
                    )
                }

                AnimatedVisibility(
                    visible = selectingServers,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    val allVisibleSelected = visibleSelectableIds.isNotEmpty() && visibleSelectableIds.all { it in selectedIds }
                    val scheme = MaterialTheme.colorScheme
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                androidx.compose.material3.IconButton(
                                    onClick = {
                                        selectingServers = false
                                        selectedIds = emptySet()
                                    },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    AppIcon(AppIcons.Close, contentDescription = tr("Отмена", "Cancel"), modifier = Modifier.size(20.dp))
                                }
                                Text(
                                    tr("Выбрано: ${selectedIds.size}", "Selected: ${selectedIds.size}"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = {
                                        selectedIds = if (allVisibleSelected) {
                                            selectedIds - visibleSelectableIds
                                        } else {
                                            selectedIds + visibleSelectableIds
                                        }
                                    },
                                    enabled = visibleSelectableIds.isNotEmpty(),
                                ) {
                                    Text(if (allVisibleSelected) tr("Снять", "Clear") else tr("Все", "All"))
                                }
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val hasSelection = selectedIds.isNotEmpty()
                                FilledTonalButton(
                                    onClick = {
                                        val (payload, count) = state.exportLinks(selectedIds)
                                        if (count == 0) {
                                            state.showBulletin(tr("Нет ссылок для экспорта", "No shareable links"), BulletinKind.ERROR)
                                        } else {
                                            state.share(payload)
                                            selectingServers = false
                                            selectedIds = emptySet()
                                        }
                                    },
                                    enabled = hasSelection,
                                    shapes = ButtonDefaults.shapes(),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = scheme.surfaceContainerHigh,
                                        contentColor = scheme.onSurface,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.weight(1f).height(40.dp),
                                ) {
                                    AppIcon(AppIcons.Share, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(tr("Поделиться", "Share"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        val (payload, count) = state.exportLinks(selectedIds)
                                        if (count == 0) {
                                            state.showBulletin(tr("Нет ссылок для копирования", "No copyable links"), BulletinKind.ERROR)
                                        } else {
                                            clipboard.setText(AnnotatedString(payload))
                                            state.showBulletin(
                                                tr("Скопировано ссылок: $count", "Copied links: $count"),
                                                BulletinKind.SUCCESS,
                                            )
                                            selectingServers = false
                                            selectedIds = emptySet()
                                        }
                                    },
                                    enabled = hasSelection,
                                    shapes = IconButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp)),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = scheme.surfaceContainerHigh,
                                        contentColor = scheme.onSurface,
                                    ),
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    AppIcon(AppIcons.Copy, contentDescription = tr("Копировать", "Copy"), modifier = Modifier.size(18.dp))
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        val nextFavorite = !allSelectedFavorite
                                        val count = selectedIds.size
                                        state.setFavoriteBulk(selectedIds, nextFavorite)
                                        state.showBulletin(
                                            if (nextFavorite) {
                                                tr("В избранном: +$count", "Added to favorites: $count")
                                            } else {
                                                tr("Убрано из избранного: $count", "Removed from favorites: $count")
                                            },
                                            BulletinKind.SUCCESS,
                                        )
                                    },
                                    enabled = hasSelection,
                                    shapes = IconButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp)),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = if (allSelectedFavorite) scheme.primaryContainer else scheme.surfaceContainerHigh,
                                        contentColor = if (allSelectedFavorite) scheme.onPrimaryContainer else scheme.onSurface,
                                    ),
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    AppIcon(
                                        if (allSelectedFavorite) AppIcons.Favorite else AppIcons.NotFavorite,
                                        contentDescription = if (allSelectedFavorite) {
                                            tr("Убрать из избранного", "Remove from favorites")
                                        } else {
                                            tr("В избранное", "Add to favorites")
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                if (selectedManualIds.isNotEmpty()) {
                                    FilledTonalIconButton(
                                        onClick = { confirmDeleteSelected = true },
                                        shapes = IconButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(12.dp)),
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = scheme.surfaceContainerHigh,
                                            contentColor = scheme.onSurface,
                                        ),
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        AppIcon(AppIcons.Trash, contentDescription = tr("Удалить", "Delete"), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                RefreshableBox(
                    enabled = !state.isTv && !selectingServers && refreshTargets.isNotEmpty(),
                    isRefreshing = state.isAnySubscriptionRefreshing(refreshTargets),
                    onRefresh = { state.refreshSubscriptions(refreshTargets) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = if (withBottomOverlay && !selectingServers) 104.dp else 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (withTopStatus) {
                            item(key = "status") {
                                topConnectionHeader(Modifier.padding(bottom = 8.dp))
                            }
                        }
                        if (state.settings.chainServerId != null && (withTopStatus || withBottomOverlay)) {
                            item(key = "route-chain") {
                                RouteChainCard(
                                    state = state,
                                    onEdit = { showChainSheet = true },
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                        }
                        item(key = "server-search-and-filters") {
                            val showActiveStrip = aliveOnly || countries.isNotEmpty() || tags.isNotEmpty()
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
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (hasFavorites || favoritesOnly) {
                                        val scheme = MaterialTheme.colorScheme
                                        FilledTonalIconButton(
                                            onClick = { state.homeFavoritesOnly = !favoritesOnly },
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
                                        aliveOnly = aliveOnly,
                                        countries = countries,
                                        tags = tags,
                                        russian = russian,
                                        onToggleAlive = { state.homeAliveOnly = false },
                                        onToggleCountry = { code ->
                                            state.homeSelectedCountries = if (code in countries) countries - code else countries + code
                                        },
                                        onToggleTag = { tag ->
                                            state.homeSelectedTags = if (tag in tags) tags - tag else tags + tag
                                        },
                                        onClear = { state.clearHomeFilters() },
                                    )
                                }
                            }
                        }

                        if (groups.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier.padding(top = 36.dp, start = 16.dp, end = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val pingMeasuring = aliveOnly && matchingServers.any { it.id in state.ping.pingingIds }
                                    val aliveUnmeasured = aliveOnly && matchingServers.isNotEmpty() &&
                                        matchingServers.none { it.id in state.ping.pings } && !pingMeasuring
                                    Text(
                                        text = when {
                                            pingMeasuring -> tr("Измеряем задержку…", "Measuring latency…")
                                            aliveOnly && matchingServers.any { it.id in state.ping.pings } ->
                                                tr("Нет ответивших серверов", "No servers responded")
                                            aliveUnmeasured -> tr("Сначала проверьте пинг серверов", "Test server ping to find responding servers")
                                            favoritesOnly && tags.isEmpty() && countries.isEmpty() && query.isBlank() ->
                                                tr("В избранном пока пусто", "No favorite servers yet")
                                            tags.isNotEmpty() || countries.isNotEmpty() || query.isNotBlank() ->
                                                tr("Нет серверов по этим условиям", "No matching servers")
                                            else -> tr("Нет видимых серверов", "No visible servers")
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (aliveUnmeasured) {
                                            FilledTonalButton(
                                                onClick = { state.ping.pingTargets(matchingServers) },
                                                enabled = !state.ping.pinging,
                                            ) {
                                                Text(tr("Проверить пинг", "Test ping"))
                                            }
                                        }
                                        if (otherSourcesMatches > 0) {
                                            FilledTonalButton(onClick = { selectSource(SOURCE_FILTER_ALL) }) {
                                                Text(
                                                    tr(
                                                        "Показать во «Все» ($otherSourcesMatches)",
                                                        "Show $otherSourcesMatches in All",
                                                    ),
                                                )
                                            }
                                        }
                                        if (favoritesOnly || aliveOnly || tags.isNotEmpty() || countries.isNotEmpty() || query.isNotBlank()) {
                                            TextButton(
                                                onClick = {
                                                    state.clearHomeFilters()
                                                    if (query.isNotBlank()) onQueryChange("")
                                                },
                                            ) {
                                                Text(tr("Сбросить фильтры", "Clear filters"))
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            val singleSourceView = resolvedSourceKey != SOURCE_FILTER_ALL &&
                                grouping == ListGrouping.SUBSCRIPTION &&
                                groups.size == 1 &&
                                needle.isEmpty()
                            groups.forEachIndexed { groupIndex, group ->
                                val collapsedGroups = if (needle.isEmpty()) collapsed else searchCollapsed
                                val expanded = singleSourceView || group.key !in collapsedGroups
                                val groupPinging = group.servers.any { it.id in state.ping.pingingIds }
                                val pingGroup = {
                                    if (group.source != null || group.isManual) state.ping.pingSource(group.source)
                                    else state.ping.pingTargets(group.servers)
                                }
                                if (groupIndex > 0) {
                                    item(key = "gap-${group.key}") { Spacer(Modifier.height(12.dp)) }
                                }
                                if (singleSourceView) {
                                    item(key = "single-header-${group.key}") {
                                        SingleSourceBar(
                                            group = group,
                                            pinging = groupPinging,
                                            pingEnabled = !state.ping.pinging,
                                            pingProgress = state.ping.pingProgress,
                                            onPing = pingGroup,
                                            onCancelPing = { state.ping.cancelPing() },
                                            onMore = { if (group.subscription != null || group.isManual) sheetGroup = group },
                                        )
                                    }
                                } else {
                                    item(key = "header-${group.key}") {
                                        GroupHeader(
                                            modifier = if (state.isTv || reduceMotion) Modifier else Modifier.animateItem(),
                                            group = group,
                                            expanded = expanded,
                                            pinging = groupPinging,
                                            pingEnabled = !state.ping.pinging,
                                            onToggle = {
                                                val next = if (expanded) collapsedGroups + group.key else collapsedGroups - group.key
                                                if (needle.isEmpty()) state.setCollapsedGroups(next) else searchCollapsed = next
                                            },
                                            onPing = pingGroup,
                                            onCancelPing = { state.ping.cancelPing() },
                                            onMore = { if (group.subscription != null || group.isManual) sheetGroup = group },
                                        )
                                    }
                                }

                                if (expanded) {
                                    itemsIndexed(group.servers, key = { _, it -> it.id }) { i, server ->
                                        val rowSelectable = selectingServers && !server.isPlaceholder
                                        val title = state.displayName(server)
                                        val scene = if (showScenery) remember(server.name, title) {
                                            Scenery.detect("$title ${server.name}")
                                        } else null
                                        val flag = remember(server.id, countryByServer) {
                                            countryByServer[server.id]?.let(org.veil.core.NodeFacets::flag).orEmpty()
                                        }
                                        ServerRow(
                                            thumbnail = scene?.let { thumbnails.getOrPut(it) { renderScenery(it, false, 240, 120) } },
                                            countryFlag = flag,
                                            modifier = if (state.isTv || reduceMotion) Modifier else Modifier.animateItem(),
                                            first = singleSourceView && i == 0,
                                            last = i == group.servers.lastIndex,
                                            server = server,
                                            selected = !server.isPlaceholder && server.id == selectedServerId,
                                            ping = state.ping.pings[server.id],
                                            measured = server.id in state.ping.pings,
                                            pinging = server.id in state.ping.pingingIds || state.ping.quickPingingId == server.id,
                                            title = title,
                                            selectionMode = rowSelectable,
                                            checked = server.id in selectedIds,
                                            onClick = {
                                                if (selectingServers) {
                                                    if (!server.isPlaceholder) {
                                                        selectedIds = if (server.id in selectedIds) {
                                                            selectedIds - server.id
                                                        } else {
                                                            selectedIds + server.id
                                                        }
                                                    }
                                                } else if (server.isPlaceholder) {
                                                    sheetServer = server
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

            AnimatedVisibility(
                visible = withBottomOverlay && !selectingServers && effectiveStyle == ConnectionStyle.BOTTOM_BAR,
                enter = slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 } + fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 } + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                BottomConnectionBar(
                    status = status,
                    server = selectedServer,
                    onToggle = { state.toggleTunnel(status) },
                    checkingServer = state.checkingServer,
                    now = now,
                    active = active,
                    quickPingMs = activeQuickPingMs,
                    quickPingMeasured = activeQuickPingMeasured,
                    quickPinging = activeQuickPinging,
                    onQuickPing = triggerQuickPing,
                )
            }
            AnimatedVisibility(
                visible = withBottomOverlay && !selectingServers && effectiveStyle == ConnectionStyle.FLOATING,
                enter = slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 } + fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 } + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                FloatingConnectionControl(
                    status = status,
                    onToggle = { state.toggleTunnel(status) },
                    checkingServer = state.checkingServer,
                    now = now,
                    active = active,
                    quickPingMs = activeQuickPingMs,
                    quickPingMeasured = activeQuickPingMeasured,
                    quickPinging = activeQuickPinging,
                    onQuickPing = triggerQuickPing,
                )
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= ServerSplitWidth
        val availableWidth = maxWidth
        if (wide && hasTopCard) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .width(minOf(400.dp, availableWidth * 0.40f))
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    topConnectionHeader(Modifier)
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
            serverList(
                Modifier.fillMaxSize(),
                hasTopCard,
                hasBottomControl,
            )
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
            byPing = byPing,
            aliveOnly = aliveOnly,
            grouping = grouping,
            connectionStyle = effectiveStyle,
            countries = countries,
            availableCountries = availableCountries,
            tags = tags,
            availableTags = availableTags,
            russian = russian,
            onSort = { sortByPing ->
                val next = if (sortByPing) ServerSortOrder.PING else ServerSortOrder.SOURCE
                state.saveSettings(state.settings.copy(serverSortOrder = next))
                if (sortByPing && matchingServers.none { server -> !server.isPlaceholder && server.id in state.ping.pings }) {
                    state.ping.pingTargets(matchingServers)
                }
            },
            onGrouping = { next ->
                state.saveSettings(state.settings.copy(listGrouping = next))
            },
            onConnectionStyle = { next ->
                state.saveSettings(state.settings.copy(connectionStyle = next))
            },
            onAliveOnly = {
                state.homeAliveOnly = it
                if (it && matchingServers.none { server -> !server.isPlaceholder && server.id in state.ping.pings }) {
                    state.ping.pingTargets(matchingServers)
                }
            },
            onCountry = { code ->
                state.homeSelectedCountries = if (code in countries) countries - code else countries + code
            },
            onTag = { tag ->
                state.homeSelectedTags = if (tag in tags) tags - tag else tags + tag
            },
            onClearFilters = { state.clearHomeFilters() },
            onDismiss = { showFiltersSheet = false },
        )
    }
    sheetServer?.let { server ->
        ServerActionsSheet(
            state = state,
            server = server,
            onDismiss = { sheetServer = null },
            onStartSelect = if (!server.isPlaceholder) {
                {
                    selectedIds = setOf(server.id)
                    selectingServers = true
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
            onDismiss = { sheetGroup = null },
            onOpenSettings = { onOpenSourceSettings(group.source ?: MANUAL_SOURCE_KEY) },
            onStartSelect = if (group.servers.any { !it.isPlaceholder }) {
                {
                    state.setCollapsedGroups(collapsed - group.key)
                    searchCollapsed = searchCollapsed - group.key
                    selectedIds = emptySet()
                    selectingServers = true
                }
            } else null,
        )
    }
    if (confirmDeleteSelected && selectedManualIds.isNotEmpty()) {
        val count = selectedManualIds.size
        val hasSubscriptionSelected = selectedManualIds.size < selectedIds.size
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text(tr("Удалить выбранные?", "Delete selected?"), fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    if (hasSubscriptionSelected) {
                        tr(
                            "Будут удалены только серверы, добавленные вручную ($count). Серверы из подписок останутся.",
                            "Only manually added servers ($count) will be deleted. Subscription servers will stay.",
                        )
                    } else {
                        tr(
                            "Серверов к удалению: $count. Это нельзя отменить.",
                            "Servers to delete: $count. This cannot be undone.",
                        )
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val toDelete = selectedManualIds
                    confirmDeleteSelected = false
                    selectedIds = selectedIds - toDelete
                    if (selectedIds.isEmpty()) selectingServers = false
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
