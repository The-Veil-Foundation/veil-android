package dev.local.veil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ProxyConfig
import dev.local.veil.platform.VpnStatus

private data class Group(
    val key: String,
    val title: String,
    val source: String?,
    val servers: List<ProxyConfig>,
    val subscription: dev.local.veil.core.Subscription? = null,
)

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
    val sortPings = if (byPing && !state.pinging) state.pings else null
    val reduceMotion = LocalReduceMotion.current
    var collapsed by remember { mutableStateOf<Set<String>>(emptySet()) }
    val seen = remember { mutableSetOf<Any>() }

    var sheetServer by remember { mutableStateOf<ProxyConfig?>(null) }
    var sheetGroup by remember { mutableStateOf<Group?>(null) }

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
    val alivePings = if (aliveOnly) state.pings else null
    val groups = remember(matchingServers, state.subscriptions, sortPings, alivePings, LocalLanguage.current) {
        val visible = if (alivePings == null) matchingServers else matchingServers.filter { alivePings[it.id] != null }
        val ordered = if (sortPings == null) visible else visible.sortedBy { sortPings[it.id] ?: Int.MAX_VALUE }

        val order = state.orderedSubscriptions.mapIndexed { index, sub -> sub.url to index }.toMap()
        val subByUrl = state.subscriptions.associateBy { it.url }
        ordered.groupBy { it.source }.entries
            .sortedBy { (source, _) -> source?.let { order[it] } ?: Int.MAX_VALUE }
            .map { (source, list) ->
            val subscription = source?.let { subByUrl[it] }
            Group(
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
        RefreshableBox(
            enabled = !state.isTv,
            isRefreshing = state.busy,
            onRefresh = { state.refreshAll() },
            modifier = listModifier,
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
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
                    if (it && matchingServers.none { server -> server.id in state.pings }) {
                        state.pingTargets(matchingServers)
                    }
                },
                onAliveOnly = {
                    aliveOnly = it
                    if (it && matchingServers.none { server -> server.id in state.pings }) {
                        state.pingTargets(matchingServers)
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
                        aliveOnly && matchingServers.any { it.id in state.pingingIds } ->
                            tr("Измеряем задержку…", "Measuring latency…")
                        aliveOnly && matchingServers.any { it.id in state.pings } ->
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
                        pinging = group.servers.any { it.id in state.pingingIds },
                        pingEnabled = !state.pinging,
                        onToggle = {
                            val next = if (expanded) collapsedGroups + group.key else collapsedGroups - group.key
                            if (needle.isEmpty()) collapsed = next else searchCollapsed = next
                        },
                        onPing = { state.pingSource(group.source) },
                        onMore = { sheetGroup = group },
                    )
                }

                if (expanded) {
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
                            ping = state.pings[server.id],
                            measured = server.id in state.pings,
                            pinging = server.id in state.pingingIds,
                            title = title,
                            onClick = { state.select(server.id, status) },
                            onLongClick = { sheetServer = server },
                        )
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
        )
    }
}

@Composable
internal fun EmptyServers(onAdd: () -> Unit, onOpenReceive: () -> Unit, modifier: Modifier, tv: Boolean = false) {

    val primary = remember { androidx.compose.ui.focus.FocusRequester() }
    if (tv) {
        androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { primary.requestFocus() } }
    }
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.widthIn(max = 460.dp).padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.fillMaxWidth().height(if (tv) 120.dp else 184.dp)
                    .clip(MaterialTheme.shapes.extraLarge).valley(scheme.primaryContainer, scheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(94.dp).bloom(scheme.surface), contentAlignment = Alignment.Center) {
                    VeilMark(72.dp, background = scheme.primary, foreground = scheme.onPrimary)
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                tr("Серверов пока нет", "No servers yet"),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (tv) {
                    tr(
                        "Отсканируйте QR телефоном с Veil — подписки приедут сюда. Или введите ссылку пультом.",
                        "Scan the QR with Veil on your phone and the subscriptions arrive here. Or type a link with the remote.",
                    )
                } else {
                    tr(
                        "Добавьте ссылку на подписку или отдельный узел — они появятся здесь.",
                        "Add a subscription link or a single server and it will show up here.",
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = if (tv) onOpenReceive else onAdd,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(56.dp).tvFocusRing(CircleShape).focusRequester(primary),
            ) {
                AppIcon(if (tv) AppIcons.Qr else AppIcons.Add, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    if (tv) tr("Принять с телефона", "Receive from phone") else tr("Добавить подписку", "Add subscription"),
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = if (tv) onAdd else onOpenReceive, modifier = Modifier.fillMaxWidth().height(48.dp).tvFocusRing(CircleShape)) {
                AppIcon(if (tv) AppIcons.Add else AppIcons.Qr, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (tv) tr("Ввести ссылку", "Enter a link") else tr("Принять с другого устройства", "Receive from another device"))
            }
        }
    }
}

@Composable
internal fun SearchPill(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier, autoFocus: Boolean = false) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    if (autoFocus) {
        androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIcon(
                AppIcons.Search,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f).focusRequester(focus),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            tr("Поиск серверов…", "Search servers…"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    inner()
                },
            )
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(48.dp),
                ) {
                    AppIcon(
                        AppIcons.Close,
                        contentDescription = tr("Очистить", "Clear"),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun GroupHeader(
    group: Group,
    narrow: Boolean,
    expanded: Boolean,
    pinging: Boolean,
    pingEnabled: Boolean,
    onToggle: () -> Unit,
    onPing: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {

    val chevron by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (LocalReduceMotion.current || LocalTvMode.current) androidx.compose.animation.core.snap() else VeilMotion.fastSpatial,
        label = "chevron",
    )
    val subscription = group.subscription
    val scheme = MaterialTheme.colorScheme
    var showAll by remember { mutableStateOf(false) }
    val cardNow = remember(subscription?.lastFetched) { currentTimeMillis() }
    val bottom by androidx.compose.animation.core.animateDpAsState(
        if (expanded) Md3Shapes.xs else 28.dp,
        animationSpec = tween(180),
        label = "card-bottom",
    )
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = bottom, bottomEnd = bottom),
        color = scheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().padding(bottom = 2.dp),
    ) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = if (subscription != null) 14.dp else 6.dp)) {
            Row(
                Modifier.fillMaxWidth().combinedClickable(onClick = onToggle, onLongClick = onMore),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccentIcon(AppIcons.Layers, Accent.SECONDARY, 40.dp)
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            group.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        AppIcon(
                            AppIcons.ChevronDown,
                            contentDescription = if (expanded) tr("Свернуть", "Collapse") else tr("Развернуть", "Expand"),
                            modifier = Modifier.size(20.dp).rotate(chevron),
                            tint = scheme.primary,
                        )
                    }
                    Text(
                        tr("Серверов: ${group.servers.size}", "Servers: ${group.servers.size}") +
                            (subscription?.lastFetched?.takeIf { !narrow && it > 0 }?.let { " · " + formatAgo(it, cardNow) } ?: ""),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }

                if (group.servers.size > 1) {
                    IconButton(onClick = onPing, enabled = pingEnabled) {
                        if (pinging) {
                            ExpressiveLoader(diameter = 18.dp)
                        } else {
                            AppIcon(AppIcons.Stopwatch, contentDescription = tr("Пинг группы", "Ping group"), modifier = Modifier.size(20.dp))
                        }
                    }
                }

                IconButton(onClick = onMore) {
                    AppIcon(AppIcons.More, contentDescription = tr("Действия", "Actions"), modifier = Modifier.size(20.dp))
                }
            }

            if (subscription != null) {
                if (subscription.description.isNotBlank()) {
                    Text(
                        subscription.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                        maxLines = if (showAll) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(end = 12.dp, top = 2.dp, bottom = 10.dp)
                            .combinedClickable(onClick = { showAll = !showAll }),
                    )
                }

                SubscriptionUsage(subscription, cardNow, Modifier.padding(end = 12.dp))
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SubscriptionUsage(sub: dev.local.veil.core.Subscription, now: Long, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val used = sub.usedBytes.coerceAtLeast(0)
    val total = sub.totalBytes
    val fraction = if (total > 0) (used.toFloat() / total).coerceIn(0f, 1f) else 0f
    if (total <= 0 && used == 0L && sub.expireAt <= 0) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (total > 0) tr("${formatBytes(used)} из ${formatBytes(total)}", "${formatBytes(used)} of ${formatBytes(total)}")
                else formatBytes(used) + " · " + tr("Безлимит", "Unlimited"),
                style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f),
                color = if (fraction >= .9f) scheme.error else scheme.onSurfaceVariant,
            )
            if (sub.expireAt > 0) Text(
                formatRemaining(sub.expireAt, now),
                color = if (sub.expireAt - now/1000 < 3 * 86400) scheme.error else scheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        if (total > 0) androidx.compose.material3.LinearWavyProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            waveSpeed = 0.dp,
            color = if (fraction >= .9f) scheme.error else scheme.primary,
            trackColor = scheme.surfaceContainerHighest,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerRow(
    thumbnail: ImageBitmap?,
    narrow: Boolean,
    first: Boolean,
    last: Boolean,
    server: ProxyConfig,
    selected: Boolean,
    favorite: Boolean,
    onFavorite: () -> Unit,
    ping: Int?,
    measured: Boolean,
    pinging: Boolean,
    title: String = server.name,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = pressScale(interaction, .98f)

    val corner by animateDpAsState(
        targetValue = if (pressed) 16.dp else if (selected) 28.dp else 24.dp,
        animationSpec = if (LocalReduceMotion.current || LocalTvMode.current) androidx.compose.animation.core.snap()
            else spring(dampingRatio = 0.75f, stiffness = 700f),
        label = "row-corner",
    )
    val rowColor by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = spring(dampingRatio = 1f, stiffness = 1600f),
        label = "row-bg",
    )
    val rowContent by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface,
        label = "row-fg",
    )
    val haptics = LocalHapticFeedback.current
    val topRadius = if (first || pressed) corner else 5.dp
    val bottomRadius = if (last || pressed) corner else 5.dp
    val rowShape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )
    Surface(
        shape = rowShape,
        color = rowColor,
        contentColor = rowContent,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(rowShape)

            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            ),
    ) {
        Row(
            Modifier.heightIn(min = 72.dp).padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = rememberMorphShape(selected, MaterialShapePresets.Cookie, turn = .25f),
                color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    if (thumbnail != null && !selected) {
                        Image(
                            thumbnail, contentDescription = null, modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd,
                        )
                    } else {
                        AppIcon(
                            if (selected) AppIcons.Check else AppIcons.Global,
                            contentDescription = if (selected) tr("Выбран", "Selected") else null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (narrow && (pinging || measured)) {
                    PingPill(ms = ping, measured = measured, pinging = pinging)
                } else Text(
                    text = if (server.balanced > 1) {
                        tr("${server.proto.wire.uppercase()} · авто из ${server.balanced} транспортов", "${server.proto.wire.uppercase()} · auto from ${server.balanced} transports")
                    } else {
                        "${server.proto.wire.uppercase()} · ${server.endpoint}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!narrow) PingPill(ms = ping, measured = measured, pinging = pinging)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val favoriteScale by animateFloatAsState(
                    if (favorite) 1.15f else 1f,
                    if (LocalReduceMotion.current || LocalTvMode.current) androidx.compose.animation.core.snap()
                    else spring(dampingRatio = .45f, stiffness = 520f),
                    label = "favorite",
                )
                androidx.compose.material3.IconToggleButton(
                    checked = favorite,
                    onCheckedChange = { onFavorite() },
                    modifier = Modifier.tvFocusRing(CircleShape),
                ) {
                    AppIcon(
                        if (favorite) AppIcons.Favorite else AppIcons.NotFavorite,
                        contentDescription = if (favorite) tr("Убрать из избранного", "Remove from favorites")
                            else tr("В избранное", "Add to favorites"),
                        modifier = Modifier.size(22.dp).graphicsLayer { scaleX = favoriteScale; scaleY = favoriteScale },
                        tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onLongClick,
                    modifier = Modifier.tvFocusRing(CircleShape),
                ) {
                    AppIcon(
                        AppIcons.More,
                        contentDescription = tr("Действия с сервером", "Server actions"),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
