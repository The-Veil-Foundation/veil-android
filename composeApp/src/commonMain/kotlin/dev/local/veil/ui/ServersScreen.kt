package dev.local.veil.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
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
    val meta: String? = null,
    val description: String = "",
    val subscription: dev.local.veil.core.Subscription? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServersScreen(
    state: VeilState,
    status: VpnStatus,
    onOpenSubscriptions: () -> Unit,
    modifier: Modifier = Modifier,
    now: Long = 0L,
    onOpenReceive: () -> Unit = {},
    onAdd: () -> Unit = {},
    query: String = "",
    searchOpen: Boolean = false,
    onOpenSearch: (() -> Unit)? = null,
) {

    if (state.servers.isEmpty()) {
        EmptyServers(onAdd = onAdd, onOpenReceive = onOpenReceive, modifier = modifier, tv = state.isTv)
        return
    }

    var byPing by remember { mutableStateOf(false) }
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
    val matchingServers = remember(visibleServers, state.settings.annotations, query, tags) {
        val needle = query.trim()
        visibleServers.filter { server ->
            (needle.isEmpty() || state.displayName(server).contains(needle, ignoreCase = true) ||
                server.endpoint.contains(needle, ignoreCase = true)) &&
                (tags.isEmpty() || state.annotationFor(server.id).tags.any { it in tags })
        }
    }
    val alivePings = if (aliveOnly) state.pings else null
    val groups = remember(matchingServers, state.subscriptions, sortPings, alivePings) {
        val visible = if (alivePings == null) matchingServers else matchingServers.filter { alivePings[it.id] != null }
        val ordered = if (sortPings == null) visible else visible.sortedBy { sortPings[it.id] ?: Int.MAX_VALUE }

        val order = state.orderedSubscriptions.mapIndexed { index, sub -> sub.url to index }.toMap()
        ordered.groupBy { it.source }.entries
            .sortedBy { (source, _) -> source?.let { order[it] } ?: Int.MAX_VALUE }
            .map { (source, list) ->
            val subscription = state.subscriptions.firstOrNull { it.url == source }
            val meta = subscription?.let { sub ->
                buildList {
                    if (sub.totalBytes > 0) {
                        add(tr("${formatBytes(sub.usedBytes)} из ${formatBytes(sub.totalBytes)}", "${formatBytes(sub.usedBytes)} of ${formatBytes(sub.totalBytes)}"))
                    }
                    if (sub.expireAt > 0) add(tr("до ${formatDate(sub.expireAt)}", "until ${formatDate(sub.expireAt)}"))
                }.joinToString(" · ").ifBlank { null }
            }
            Group(
                key = source ?: "manual",
                title = when {
                    source == null -> tr("Вручную", "Manual")
                    subscription != null -> subscription.displayName
                    else -> source.substringAfter("://").substringBefore('/')
                },
                source = source,
                servers = list,
                meta = meta,
                description = subscription?.description.orEmpty(),
                subscription = subscription,
            )
        }
    }

    val listState = rememberLazyListState()
    var positionBeforeSearch by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val searchButtonScrollThreshold = with(LocalDensity.current) { 76.dp.roundToPx() }
    val compact by remember(listState, onOpenSearch != null, searchButtonScrollThreshold) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                (onOpenSearch != null && listState.firstVisibleItemScrollOffset >= searchButtonScrollThreshold)
        }
    }
    val searchAction: (@Composable () -> Unit)? = if (!searchOpen && onOpenSearch != null) {
        {
            ServerSearchButton {
                positionBeforeSearch = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                onOpenSearch()
            }
        }
    } else {
        null
    }

    LaunchedEffect(searchOpen, query) {
        if (searchOpen) {
            listState.scrollToItem(0)
        } else {
            positionBeforeSearch?.let { (index, offset) ->
                listState.requestScrollToItem(index, offset)
                positionBeforeSearch = null
            }
        }
    }

    val serverList: @Composable (Modifier, Boolean) -> Unit = { listModifier, withStatus ->
        RefreshableBox(
            enabled = !state.isTv,
            isRefreshing = state.busy,
            onRefresh = { state.refreshAll() },
            modifier = listModifier,
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
        if (withStatus && !searchOpen) {
            item(key = "status") {
                StatusCard(
                    status = status,
                    server = state.selected,
                    onToggle = { state.toggleTunnel(status) },
                    checkingServer = state.checkingServer,
                    now = now,
                    modifier = Modifier.padding(bottom = 6.dp),
                    headerAction = searchAction,
                )
            }
        }
        if (state.update != null) {
            item(key = "update") { UpdateAvailableRow(state = state) }
        }
        item(key = "server-controls") {
            ServerListControls(
                state = state,
                targets = matchingServers,
                byPing = byPing,
                aliveOnly = aliveOnly,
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
                val expanded = group.key !in collapsed

                val merged = expanded
                if (groupIndex > 0) {
                    item(key = "gap-${group.key}") { Spacer(Modifier.height(12.dp)) }
                }
                item(key = "header-${group.key}") {
                    GroupHeader(
                        modifier = if (state.isTv || reduceMotion) Modifier else Modifier.animateItem(),
                        group = group,
                        expanded = group.key !in collapsed,
                        pinging = group.servers.any { it.id in state.pingingIds },
                        pingEnabled = !state.pinging,
                        onToggle = {
                            collapsed = if (group.key in collapsed) collapsed - group.key else collapsed + group.key
                        },
                        onPing = { state.pingSource(group.source) },
                        onMore = { sheetGroup = group },
                    )
                }

                if (group.key !in collapsed) {
                    itemsIndexed(group.servers, key = { _, it -> it.id }) { i, server ->
                        ServerRow(
                            modifier = if (state.isTv || reduceMotion) Modifier else Modifier.animateItem(),
                            first = i == 0 && !merged,
                            last = i == group.servers.lastIndex,
                            server = server,
                            selected = server.id == state.selected?.id,
                            ping = state.pings[server.id],
                            measured = server.id in state.pings,
                            pinging = server.id in state.pingingIds,
                            title = state.displayName(server),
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
        val wide = maxWidth >= 720.dp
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
                        server = state.selected,
                        onToggle = { state.toggleTunnel(status) },
                        checkingServer = state.checkingServer,
                        now = now,
                        headerAction = searchAction,
                    )
                }
                serverList(Modifier.weight(1f).fillMaxHeight(), false)
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                serverList(Modifier.fillMaxSize(), true)
                androidx.compose.animation.AnimatedVisibility(
                    visible = compact && !searchOpen,
                    enter = if (reduceMotion) androidx.compose.animation.EnterTransition.None
                        else slideInVertically(tween(180)) { -it } + fadeIn(tween(150)),
                    exit = if (reduceMotion) androidx.compose.animation.ExitTransition.None
                        else slideOutVertically(tween(150)) { -it } + fadeOut(tween(120)),
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                ) {
                    val background = MaterialTheme.colorScheme.background
                    Row(
                        Modifier.fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    0f to background,
                                    0.8f to background,
                                    1f to background.copy(alpha = 0f),
                                ),
                            )
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompactStatusBar(
                            status = status,
                            server = state.selected,
                            onToggle = { state.toggleTunnel(status) },
                            checkingServer = state.checkingServer,
                            now = now,
                            modifier = Modifier.weight(1f),
                        )
                        searchAction?.invoke()
                    }
                }
            }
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
private fun ServerSearchButton(onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        shape = CircleShape,
    ) {
        AppIcon(AppIcons.Search, contentDescription = tr("Поиск серверов", "Search servers"))
    }
}

@Composable
private fun EmptyServers(onAdd: () -> Unit, onOpenReceive: () -> Unit, modifier: Modifier, tv: Boolean = false) {

    val primary = remember { androidx.compose.ui.focus.FocusRequester() }
    if (tv) {
        androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { primary.requestFocus() } }
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .padding(horizontal = 32.dp)
            .padding(bottom = if (tv) 0.dp else 96.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(88.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                AppIcon(AppIcons.Server, modifier = Modifier.size(40.dp))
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
        animationSpec = VeilMotion.fastSpatial,
        label = "chevron",
    )
    run {
        SubscriptionCard(
            group = group,
            subscription = group.subscription,
            expanded = expanded,
            chevron = chevron,
            pinging = pinging,
            pingEnabled = pingEnabled,
            onToggle = onToggle,
            onPing = onPing,
            onMore = onMore,
            modifier = modifier,
        )
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onToggle, onLongClick = onMore)
            .padding(start = 6.dp, end = 4.dp, top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            AppIcons.ChevronDown,
            modifier = Modifier.size(18.dp).rotate(chevron),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(6.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = "${group.servers.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            group.meta?.let { meta ->
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (group.description.isNotBlank()) {
                Text(
                    text = group.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        IconButton(onClick = onPing, enabled = pingEnabled) {
            if (pinging) {
                ExpressiveLoader(diameter = 18.dp)
            } else {
                AppIcon(
                    AppIcons.Stopwatch,
                    contentDescription = tr("Пинг группы", "Ping group"),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        IconButton(onClick = onMore) {
            AppIcon(AppIcons.More, contentDescription = tr("Действия", "Actions"), modifier = Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubscriptionCard(
    group: Group,
    subscription: dev.local.veil.core.Subscription?,
    expanded: Boolean,
    chevron: Float,
    pinging: Boolean,
    pingEnabled: Boolean,
    onToggle: () -> Unit,
    onPing: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val used = subscription?.usedBytes?.coerceAtLeast(0) ?: 0L
    val total = subscription?.totalBytes ?: 0L
    val unlimited = total <= 0
    val fraction = if (unlimited) 1f else (used.toFloat() / total).coerceIn(0f, 1f)
    val expire = subscription?.expireAt ?: 0L
    val secondsLeft = if (expire > 0) expire - currentTimeMillis() / 1000 else Long.MAX_VALUE
    val expiring = secondsLeft < 3 * 86400
    val trafficLow = !unlimited && fraction > 0.9f
    var showAll by remember { mutableStateOf(false) }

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
        Column(Modifier.padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = if (subscription != null) 16.dp else 6.dp)) {
            Row(
                Modifier.fillMaxWidth().combinedClickable(onClick = onToggle, onLongClick = onMore),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(
                        group.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        tr("Серверов: ${group.servers.size}", "Servers: ${group.servers.size}") +
                            (subscription?.lastFetched?.takeIf { it > 0 }?.let { " · " + formatAgo(it) } ?: ""),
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

                if (subscription != null) {
                    IconButton(onClick = onMore) {
                        AppIcon(AppIcons.More, contentDescription = tr("Действия", "Actions"), modifier = Modifier.size(20.dp))
                    }
                }
                IconButton(onClick = onToggle) {
                    AppIcon(
                        AppIcons.ChevronDown,
                        contentDescription = tr("Свернуть", "Collapse"),
                        modifier = Modifier.size(20.dp).rotate(chevron),
                    )
                }
            }

            if (subscription != null) {
                if (subscription.description.isNotBlank()) {
                    Text(
                        subscription.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                        maxLines = if (showAll) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(end = 12.dp, top = 2.dp, bottom = 10.dp)
                            .combinedClickable(onClick = { showAll = !showAll }),
                    )
                }

                Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Потрачено", "Used"), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        Text(
                            if (unlimited) formatBytes(used) else tr("${formatBytes(used)} из ${formatBytes(total)}", "${formatBytes(used)} of ${formatBytes(total)}"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (trafficLow) scheme.error else scheme.onSurface,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            if (expire > 0) tr("до ${formatDate(expire)}", "until ${formatDate(expire)}") else tr("Срок", "Expiry"),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        Text(
                            if (expire > 0) formatRemaining(expire) else tr("бессрочно", "no expiry"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (expiring) scheme.error else scheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.size(10.dp))
                Box(
                    Modifier
                        .padding(end = 12.dp)
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(scheme.onSurfaceVariant.copy(alpha = 0.14f), CircleShape),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction.coerceAtLeast(0.03f))
                            .height(8.dp)
                            .background(
                                when {
                                    trafficLow -> scheme.error
                                    unlimited -> scheme.primary.copy(alpha = 0.55f)
                                    else -> scheme.primary
                                },
                                CircleShape,
                            ),
                    )
                }
                Text(
                    when {
                        unlimited -> tr("Безлимитный трафик", "Unlimited traffic")
                        else -> tr("Осталось ${formatBytes((total - used).coerceAtLeast(0))}", "${formatBytes((total - used).coerceAtLeast(0))} left")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerRow(
    first: Boolean,
    last: Boolean,
    server: ProxyConfig,
    selected: Boolean,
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
        if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = spring(dampingRatio = 1f, stiffness = 1600f),
        label = "row-bg",
    )
    val rowContent by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onSecondaryContainer
        else MaterialTheme.colorScheme.onSurface,
        label = "row-fg",
    )
    val haptics = LocalHapticFeedback.current
    val topRadius = if (first || selected || pressed) corner else Md3Shapes.xs
    val bottomRadius = if (last || selected || pressed) corner else Md3Shapes.xs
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
            Modifier.heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = rememberMorphShape(selected, MaterialShapePresets.Cookie, turn = .25f),
                color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    AppIcon(
                        if (selected) AppIcons.Check else AppIcons.Server,
                        contentDescription = if (selected) tr("Выбран", "Selected") else null,
                        modifier = Modifier.size(22.dp),
                    )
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
                Text(
                    text = if (server.balanced > 1) {
                        tr("${server.proto.wire.uppercase()} · авто из ${server.balanced} транспортов", "${server.proto.wire.uppercase()} · auto from ${server.balanced} transports")
                    } else {
                        "${server.proto.wire.uppercase()} · ${server.endpoint}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PingPill(ms = ping, measured = measured, pinging = pinging)
            if (LocalTvMode.current) {
                IconButton(
                    onClick = onLongClick,
                    modifier = Modifier.tvFocusRing(CircleShape),
                ) {
                    AppIcon(
                        AppIcons.More,
                        contentDescription = tr("Действия с сервером", "Server actions"),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateAvailableRow(state: VeilState) {
    val release = state.update ?: return
    val progress = state.updateProgress
    Surface(
        onClick = { if (progress == null) state.downloadUpdate() },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(
                AppIcons.Update,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    tr("Доступно обновление ${release.version}", "Update ${release.version} available"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (progress != null) tr("Загрузка… ${(progress * 100).toInt()}%", "Downloading… ${(progress * 100).toInt()}%") else tr("Нажмите, чтобы скачать", "Tap to download"),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            IconButton(onClick = { state.dismissUpdate() }) {
                AppIcon(AppIcons.Close, contentDescription = tr("Скрыть", "Hide"), modifier = Modifier.size(18.dp))
            }
        }
    }
}
