package org.veil.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.veil.core.DockStyle
import org.veil.platform.AppContainer
import org.veil.platform.PlatformBackHandler
import org.veil.platform.VpnPhase
import org.veil.platform.isLowRamDevice
import kotlinx.coroutines.delay

private enum class Tab {
    SERVERS,
    STATS,
    SUBS,
    ROUTING,
    SHARING,
    SETTINGS,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun App(container: AppContainer) {
    val scope = rememberCoroutineScope()
    val state = remember(container) { VeilState(container, scope) }
    val status by container.vpn.status.collectAsState()
    val foreground by container.vpn.foreground.collectAsState()
    val network by container.network.network.collectAsState()

    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val darkTheme = when (state.settings.appearance) {
        org.veil.core.Appearance.LIGHT -> false
        org.veil.core.Appearance.DARK -> true
        org.veil.core.Appearance.SYSTEM -> state.isTv || systemDark
    }

    val serverListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val hasTopConnectCard = state.isTv ||
        state.settings.connectionStyle == org.veil.core.ConnectionStyle.CARD ||
        state.settings.connectionStyle == org.veil.core.ConnectionStyle.COMPACT
    val compactStatus by remember(hasTopConnectCard) {
        androidx.compose.runtime.derivedStateOf { hasTopConnectCard && serverListState.firstVisibleItemIndex > 0 }
    }
    var tab by remember { mutableStateOf(Tab.SERVERS) }

    var settingsPage by remember { mutableStateOf(SettingsPage.HOME) }
    var openedSource by remember { mutableStateOf<String?>(null) }
    var lastOpenedSource by remember { mutableStateOf<String?>(null) }
    var homeSourceDetail by remember { mutableStateOf<String?>(null) }
    var lastHomeSourceDetail by remember { mutableStateOf<String?>(null) }
    val settingsScroll = rememberScrollState()
    val routingScroll = rememberScrollState()

    fun openSourceInTab(key: String?) {
        if (key != null) lastOpenedSource = key
        openedSource = key
    }

    fun openHomeSourceDetail(key: String) {
        lastHomeSourceDetail = key
        homeSourceDetail = key
    }

    fun selectTab(next: Tab) {
        if (next == Tab.SETTINGS && tab == Tab.SETTINGS) settingsPage = SettingsPage.HOME
        if (next == Tab.SUBS && tab == Tab.SUBS) openedSource = null
        tab = next
    }

    val tabs = remember(
        state.settings.showStatsTab,
        state.settings.showSourcesTab,
        state.settings.showRoutingTab,
        state.settings.showSharingTab,
        state.sharing != null,
    ) {
        Tab.entries.filter { candidate ->
            (candidate != Tab.STATS || state.settings.showStatsTab) &&
                (candidate != Tab.SUBS || state.settings.showSourcesTab) &&
                (candidate != Tab.ROUTING || state.settings.showRoutingTab) &&
                (candidate != Tab.SHARING || (state.sharing != null && state.settings.showSharingTab))
        }
    }
    val isFirstSetup = state.servers.isEmpty() && !status.isConnected
    val navTabs = remember(isFirstSetup, tabs) {
        if (isFirstSetup) listOf(Tab.SERVERS, Tab.SETTINGS) else tabs
    }
    LaunchedEffect(isFirstSetup) {
        if (isFirstSetup && tab != Tab.SERVERS && tab != Tab.SETTINGS) {
            tab = Tab.SERVERS
        }
    }

    val incoming by org.veil.core.IncomingLinks.link.collectAsState()
    LaunchedEffect(incoming) {
        org.veil.core.IncomingLinks.take()?.let { state.addInput(it) }
    }
    LaunchedEffect(status.isConnected, status.noNetwork) {
        if (status.isConnected && status.noNetwork) {
            state.showBulletin(
                tr("Нет подключения к сети — туннель ждёт сеть", "No network connection — waiting for network"),
                BulletinKind.ERROR,
            )
        }
    }
    LaunchedEffect(status.isConnected, status.serverFailing, status.noNetwork) {
        if (status.isConnected && status.serverFailing && !status.noNetwork) {
            state.showBulletin(
                tr("Сервер не отвечает — попробуйте выбрать другой", "Server unreachable — try another server"),
                BulletinKind.ERROR,
            )
        }
    }
    var showSplit by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }

    var serverQuery by remember { mutableStateOf("") }
    var openFiltersSignal by remember { mutableStateOf(0) }
    var hiddenReturnTab by remember { mutableStateOf(Tab.SERVERS) }
    var startSelectSignal by remember { mutableStateOf(0) }
    var serversFilterActive by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }
    var showReceive by remember { mutableStateOf(false) }
    var showIpServices by remember { mutableStateOf(false) }

    val language = when (state.settings.language) {
        org.veil.core.AppLanguage.SYSTEM -> systemLanguage()
        else -> state.settings.language
    }

    ProvideLanguage(language) {
    OrbitTheme(
        darkTheme = darkTheme,
        colorTheme = state.settings.colorTheme,
        pitchBlack = state.settings.pitchBlack,
    ) {

    SystemBarsAppearance(
        darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f,
    )
    TvIndicationProvider(state.isTv) {
        val reduceMotion = isLowRamDevice()
        CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {

        LaunchedEffect(Unit) {
            delay(900)
            state.autoConnectOnLaunch(status)
        }
        LaunchedEffect(status.phase) {
            org.veil.core.AppLog.event("VPN state: ${status.phase.name}")
        }

        LaunchedEffect(tab, state.servers.isEmpty()) {
            if (tab != Tab.SERVERS || state.servers.isEmpty()) serverQuery = ""
        }
        PlatformBackHandler(enabled = showQr || showAdd || showLogs || showSplit || showReceive || homeSourceDetail != null || serverQuery.isNotEmpty() || (isFirstSetup && tab == Tab.SETTINGS)) {
            when {
                showQr -> showQr = false
                showAdd -> showAdd = false
                showLogs -> showLogs = false
                showSplit -> showSplit = false
                showReceive -> showReceive = false
                homeSourceDetail != null -> homeSourceDetail = null
                serverQuery.isNotEmpty() && tab == Tab.SERVERS -> serverQuery = ""
                isFirstSetup && tab == Tab.SETTINGS && settingsPage != SettingsPage.HOME -> settingsPage = SettingsPage.HOME
                else -> tab = Tab.SERVERS
            }
        }

        LaunchedEffect(status.message, status.phase) {
            val message = status.message
            if (status.phase == VpnPhase.ERROR && !message.isNullOrBlank()) {
                state.showBulletin(message, BulletinKind.ERROR)
            }
        }

        LaunchedEffect(Unit) {
            state.ensureGeo()
            if (org.veil.AppVersion.SELF_UPDATE_ENABLED) {
                state.updates.checkUpdates(silent = true)
            }
        }

        if (!state.isTv) {
            LaunchedEffect(Unit) {
                state.community.refreshCommunityDue()
            }

            LaunchedEffect(state.subscriptionsLoaded, foreground) {
                if (state.subscriptionsLoaded && foreground) {
                    state.refreshDueSubscriptions(network)
                }
            }

            var lastNetwork by remember { mutableStateOf<org.veil.platform.NetworkKind?>(null) }
            LaunchedEffect(state.subscriptionsLoaded, network) {
                if (state.subscriptionsLoaded) {
                    state.onNetworkChanged(lastNetwork, network)
                    lastNetwork = network
                }
            }

            var wasVpnConnected by remember { mutableStateOf(false) }
            LaunchedEffect(state.subscriptionsLoaded, status.isConnected, status.noNetwork) {
                val connected = status.isConnected && !status.noNetwork
                if (state.subscriptionsLoaded && connected && !wasVpnConnected) {
                    state.onVpnConnected()
                }
                wasVpnConnected = connected
            }
        }

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .then(
                    if (state.isTv) Modifier.padding(horizontal = 28.dp, vertical = 16.dp)
                    else Modifier,
                ),
        ) {

            val landscape = !state.isTv && (maxWidth >= 600.dp || maxWidth > maxHeight)

            val cutout = WindowInsets.safeDrawing
            val bars = WindowInsets.systemBars
            val density = LocalDensity.current
            val layoutDirection = LocalLayoutDirection.current
            val cutoutStart = with(density) {
                (cutout.getLeft(this, layoutDirection) - bars.getLeft(this, layoutDirection))
                    .coerceAtLeast(0)
                    .toDp()
            }
            val cutoutEnd = with(density) {
                (cutout.getRight(this, layoutDirection) - bars.getRight(this, layoutDirection))
                    .coerceAtLeast(0)
                    .toDp()
            }
            val showRail = !isFirstSetup && (state.isTv || landscape)
            val railWidth = when {
                !showRail -> 0.dp
                state.isTv -> 88.dp
                landscape -> 78.dp + cutoutStart + cutoutEnd
                else -> 0.dp
            }
            val splitServers = maxWidth - railWidth >= ServerSplitWidth
            val showAddButton = !showSplit && !showLogs && !showReceive && homeSourceDetail == null && when (tab) {
                Tab.SERVERS -> state.servers.isNotEmpty()
                Tab.SUBS -> openedSource == null && (state.servers.isNotEmpty() || state.subscriptions.isNotEmpty())
                else -> false
            }

            Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    when {
                        !showRail -> Modifier
                        state.isTv -> Modifier.padding(start = 88.dp)
                        landscape -> Modifier.padding(start = 78.dp + cutoutStart, end = cutoutEnd)
                        else -> Modifier
                    },
                ),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                val bottomConnectOverlay = tab == Tab.SERVERS &&
                    !state.isTv &&
                    state.servers.isNotEmpty() &&
                    !showSplit && !showLogs && !showReceive && homeSourceDetail == null &&
                    (state.settings.connectionStyle == org.veil.core.ConnectionStyle.BOTTOM_BAR ||
                        state.settings.connectionStyle == org.veil.core.ConnectionStyle.FLOATING)
                BulletinHost(
                    bulletin = state.bulletin,
                    onDismiss = state::dismissBulletin,
                    modifier = if (bottomConnectOverlay) Modifier.padding(bottom = 86.dp) else Modifier,
                )
            },
            topBar = {
              Surface(color = MaterialTheme.colorScheme.background) {
              val barEnter = remember { tween<Float>(durationMillis = 190, delayMillis = 45, easing = VeilMotion.emphasizedDecelerate) }
              val barExit = remember { tween<Float>(durationMillis = 75, easing = VeilMotion.emphasizedAccelerate) }
              AnimatedContent(
                targetState = when {
                    showLogs -> 100
                    showSplit -> 101
                    showReceive -> 102
                    homeSourceDetail != null -> 103
                    tab == Tab.SUBS && openedSource != null -> 104
                    else -> tab.ordinal
                },
                transitionSpec = {
                    if (state.isTv || reduceMotion || !state.settings.animateTabTransitions) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(barEnter) togetherWith fadeOut(barExit)
                    }
                },
                label = "topbar",
              ) { bar ->
                val servers = bar == Tab.SERVERS.ordinal
                val compact = servers && compactStatus && !splitServers && state.servers.isNotEmpty()
                val nestedSettings = bar == Tab.SETTINGS.ordinal && settingsPage != SettingsPage.HOME
                val onboardingSettings = isFirstSetup && bar == Tab.SETTINGS.ordinal
                val hiddenTab = bar in Tab.entries.indices && Tab.entries[bar] !in tabs
                val activeSourceKey = when (bar) {
                    103 -> homeSourceDetail ?: lastHomeSourceDetail
                    104 -> openedSource ?: lastOpenedSource
                    else -> null
                }
                val activeSourceSub = activeSourceKey?.let { key -> state.subscriptions.firstOrNull { it.url == key } }
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.background,
                    ),
                    navigationIcon = {
                        if (bar >= 100 || hiddenTab || nestedSettings || onboardingSettings) {
                            IconButton(
                                onClick = {
                                    when (bar) {
                                        Tab.SETTINGS.ordinal -> if (nestedSettings) settingsPage = SettingsPage.HOME else tab = Tab.SERVERS
                                        100 -> showLogs = false
                                        101 -> showSplit = false
                                        102 -> showReceive = false
                                        103 -> homeSourceDetail = null
                                        104 -> openedSource = null
                                        else -> tab = if (hiddenReturnTab in tabs) hiddenReturnTab else Tab.SERVERS
                                    }
                                },
                                shapes = IconButtonDefaults.shapes(),
                            ) { AppIcon(AppIcons.ArrowLeft, tr("Назад", "Back")) }
                        } else if (showAddButton && servers && !state.isTv) {
                            FilledTonalIconButton(
                                onClick = { showAdd = true },
                                shapes = IconButtonDefaults.shapes(
                                    shape = RoundedCornerShape(16.dp),
                                    pressedShape = RoundedCornerShape(10.dp),
                                ),
                                modifier = Modifier.padding(start = 8.dp, end = 4.dp).size(42.dp),
                            ) { AppIcon(AppIcons.Add, tr("Добавить", "Add")) }
                        }
                    },
                    title = {
                        when {
                            compact -> CompactStatusBar(
                                status = status,
                                server = state.selected?.let { it.copy(name = state.displayName(it)) },
                                onToggle = { state.toggleTunnel(status) },
                                active = foreground, checkingServer = state.checkingServer,
                            )
                            servers -> if (state.servers.isEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    VeilMark(
                                        34.dp,
                                        background = MaterialTheme.colorScheme.primaryContainer,
                                        foreground = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text("Veil", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    VeilMark(
                                        40.dp,
                                        background = MaterialTheme.colorScheme.primary,
                                        foreground = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Column {
                                        Text("Veil", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        if (!hasTopConnectCard) {
                                            Text(
                                                when {
                                                    status.reconnecting -> tr("Переподключение (${status.reconnectAttempt})…", "Reconnecting (${status.reconnectAttempt})…")
                                                    status.isConnected && status.noNetwork -> tr("Нет сети", "No network")
                                                    status.isConnected && status.serverFailing -> tr("Сервер не отвечает", "Server unreachable")
                                                    status.isConnected -> tr("Защищено", "Protected")
                                                    status.isPaused && status.waitingForVpn -> tr("Ожидание другого VPN", "Waiting for other VPN")
                                                    status.isPaused -> tr("Пауза", "Paused")
                                                    status.phase == VpnPhase.CONNECTING -> tr("Подключаем…", "Connecting…")
                                                    status.phase == VpnPhase.ERROR -> tr("Ошибка подключения", "Connection error")
                                                    else -> tr("Не защищено", "Unprotected")
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = when {
                                                    status.phase == VpnPhase.ERROR || status.isDegraded -> MaterialTheme.colorScheme.error
                                                    status.isConnected -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                            else -> Text(
                                when (bar) {
                                    100 -> tr("Логи приложения и ядра", "App and core logs")
                                    101 -> tr("Раздельный туннель", "Split tunneling")
                                    102 -> tr("Принять с другого устройства", "Receive from another device")
                                    103, 104 -> activeSourceSub?.displayName ?: tr("Вручную", "Manual")
                                    Tab.STATS.ordinal -> tr("Статистика", "Stats")
                                    Tab.SETTINGS.ordinal -> settingsPage.title()
                                    Tab.ROUTING.ordinal -> tr("Маршрутизация", "Routing")
                                    else -> tabLabel(Tab.entries[bar])
                                },
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                style = if (bar >= 100 || nestedSettings) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                            )
                        }
                    },
                    actions = {
                        if (servers && isFirstSetup && !showSplit && !showLogs && !showReceive) {
                            FilledTonalIconButton(
                                onClick = {
                                    settingsPage = SettingsPage.HOME
                                    tab = Tab.SETTINGS
                                },
                                shapes = IconButtonDefaults.shapes(
                                    shape = RoundedCornerShape(16.dp),
                                    pressedShape = RoundedCornerShape(10.dp),
                                ),
                                modifier = Modifier.padding(end = 8.dp).size(42.dp),
                            ) {
                                AppIcon(AppIcons.Settings, tr("Настройки", "Settings"))
                            }
                        }
                        if (servers && !state.isTv && state.servers.isNotEmpty()) {
                            val scheme = MaterialTheme.colorScheme
                            FilledTonalIconButton(
                                onClick = { openFiltersSignal++ },
                                shapes = IconButtonDefaults.shapes(
                                    shape = CircleShape,
                                    pressedShape = RoundedCornerShape(12.dp),
                                ),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = if (serversFilterActive) scheme.primaryContainer else scheme.secondaryContainer,
                                    contentColor = if (serversFilterActive) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                                ),
                                modifier = Modifier.size(42.dp),
                            ) {
                                AppIcon(AppIcons.Tuning, tr("Вид и фильтры", "View & filters"))
                            }

                            var showTopMenu by remember { mutableStateOf(false) }
                            val hasManualServers = state.servers.any { it.source == null }
                            val hasSources = state.subscriptions.isNotEmpty() || hasManualServers
                            Box(Modifier.padding(start = 6.dp, end = 8.dp)) {
                                FilledTonalIconButton(
                                    onClick = { showTopMenu = true },
                                    shapes = IconButtonDefaults.shapes(
                                        shape = CircleShape,
                                        pressedShape = RoundedCornerShape(12.dp),
                                    ),
                                    modifier = Modifier.size(42.dp),
                                ) {
                                    AppIcon(AppIcons.MoreHorizontal, tr("Меню", "Menu"))
                                }
                                DropdownMenu(
                                    expanded = showTopMenu,
                                    onDismissRequest = { showTopMenu = false },
                                    offset = DpOffset(0.dp, 8.dp),
                                    shape = RoundedCornerShape(28.dp),
                                    containerColor = scheme.surfaceContainerHigh,
                                    tonalElevation = 0.dp,
                                    shadowElevation = 10.dp,
                                ) {
                                    val hasSelectableServers = state.servers.any { !it.isPlaceholder }
                                    val activeHomeSourceKey = org.veil.core.resolveHomeSourceKey(
                                        storedKey = state.settings.homeSourceKey,
                                        subscriptionUrls = state.orderedSubscriptions.map { it.url },
                                        hasManualServers = hasManualServers,
                                        selectedServerSource = state.selected?.source,
                                        hasSelectedServer = state.selected != null,
                                    )
                                    val homeRefreshTargets = org.veil.core.resolveHomeRefreshTargets(
                                        activeSourceKey = activeHomeSourceKey,
                                        subscriptions = state.orderedSubscriptions,
                                    )
                                    val primaryItems = buildList {
                                        add(
                                            ExpressiveMenuEntry(
                                                label = tr("IP и сервисы", "IP & services"),
                                                icon = AppIcons.Global,
                                                badgeBg = scheme.surfaceContainer,
                                                badgeFg = scheme.onSurfaceVariant,
                                            ) {
                                                showTopMenu = false
                                                showIpServices = true
                                            },
                                        )
                                        if (homeRefreshTargets.isNotEmpty()) {
                                            add(
                                                ExpressiveMenuEntry(
                                                    label = if (homeRefreshTargets.size == 1) {
                                                        tr("Обновить подписку", "Refresh subscription")
                                                    } else {
                                                        tr("Обновить подписки", "Refresh subscriptions")
                                                    },
                                                    icon = AppIcons.Refresh,
                                                    badgeBg = scheme.surfaceContainer,
                                                    badgeFg = scheme.onSurfaceVariant,
                                                ) {
                                                    showTopMenu = false
                                                    state.refreshSubscriptions(homeRefreshTargets)
                                                },
                                            )
                                        }
                                        if (state.ping.pinging) {
                                            add(
                                                ExpressiveMenuEntry(
                                                    label = tr("Остановить пинг", "Stop ping"),
                                                    icon = AppIcons.Close,
                                                    badgeBg = scheme.errorContainer,
                                                    badgeFg = scheme.onErrorContainer,
                                                ) {
                                                    showTopMenu = false
                                                    state.ping.cancelPing()
                                                },
                                            )
                                        } else {
                                            add(
                                                ExpressiveMenuEntry(
                                                    label = tr("Проверить пинг", "Test ping"),
                                                    icon = AppIcons.Stopwatch,
                                                    badgeBg = scheme.surfaceContainer,
                                                    badgeFg = scheme.onSurfaceVariant,
                                                ) {
                                                    showTopMenu = false
                                                    val targets = when (activeHomeSourceKey) {
                                                        org.veil.core.SOURCE_FILTER_ALL -> state.visibleServers
                                                        org.veil.core.SOURCE_FILTER_MANUAL -> state.visibleServers.filter { it.source == null }
                                                        else -> state.visibleServers.filter { it.source == activeHomeSourceKey }
                                                    }
                                                    state.ping.pingTargets(targets.ifEmpty { state.servers })
                                                },
                                            )
                                        }
                                        if (hasSelectableServers) {
                                            add(
                                                ExpressiveMenuEntry(
                                                    label = tr("Выбрать серверы", "Select servers"),
                                                    icon = AppIcons.Check,
                                                    badgeBg = scheme.surfaceContainer,
                                                    badgeFg = scheme.onSurfaceVariant,
                                                ) {
                                                    showTopMenu = false
                                                    startSelectSignal++
                                                },
                                            )
                                        }
                                    }
                                    val hiddenTabItems = buildList {
                                        if (Tab.STATS !in tabs) {
                                            add(
                                                ExpressiveMenuEntry(
                                                    label = tr("Статистика", "Stats"),
                                                    icon = AppIcons.Stats,
                                                    badgeBg = scheme.surfaceContainer,
                                                    badgeFg = scheme.onSurfaceVariant,
                                                ) {
                                                    showTopMenu = false
                                                    hiddenReturnTab = Tab.SERVERS
                                                    tab = Tab.STATS
                                                },
                                            )
                                        }
                                        if (hasSources && Tab.SUBS !in tabs) {
                                            add(
                                                ExpressiveMenuEntry(
                                                    label = tr("Источники", "Sources"),
                                                    icon = AppIcons.Layers,
                                                    badgeBg = scheme.surfaceContainer,
                                                    badgeFg = scheme.onSurfaceVariant,
                                                ) {
                                                    showTopMenu = false
                                                    openedSource = null
                                                    hiddenReturnTab = Tab.SERVERS
                                                    tab = Tab.SUBS
                                                },
                                            )
                                        }
                                        if (Tab.ROUTING !in tabs) {
                                            add(
                                                ExpressiveMenuEntry(
                                                    label = tr("Маршрут", "Routing"),
                                                    icon = AppIcons.Routing,
                                                    badgeBg = scheme.surfaceContainer,
                                                    badgeFg = scheme.onSurfaceVariant,
                                                ) {
                                                    showTopMenu = false
                                                    hiddenReturnTab = Tab.SERVERS
                                                    tab = Tab.ROUTING
                                                },
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier
                                            .widthIn(min = 240.dp)
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        ExpressiveMenuGroup(primaryItems)
                                        if (hiddenTabItems.isNotEmpty()) {
                                            ExpressiveMenuGroup(hiddenTabItems)
                                        }
                                        ExpressiveMenuGroup(
                                            listOf(
                                                ExpressiveMenuEntry(
                                                    label = tr("Логи", "Logs"),
                                                    icon = AppIcons.Terminal,
                                                    badgeBg = scheme.surfaceContainer,
                                                    badgeFg = scheme.onSurfaceVariant,
                                                ) {
                                                    showTopMenu = false
                                                    showLogs = true
                                                },
                                            ),
                                        )
                                    }
                                }
                            }
                        } else if (bar == 103 || bar == 104) {
                            SourceDetailHeaderActions(state = state, subscription = activeSourceSub)
                        } else if (showAddButton && bar == Tab.SUBS.ordinal) {
                            FilledTonalIconButton(
                                onClick = { showAdd = true },
                                shapes = IconButtonDefaults.shapes(
                                    shape = RoundedCornerShape(16.dp),
                                    pressedShape = RoundedCornerShape(10.dp),
                                ),
                                modifier = Modifier.padding(start = 6.dp, end = 8.dp).size(42.dp),
                            ) { AppIcon(AppIcons.Add, tr("Добавить", "Add")) }
                        }
                    },
                )
              }
              }
            },
            bottomBar = {
                if (!state.isTv && !landscape) {
                AnimatedVisibility(
                    visible = !isFirstSetup && !showSplit && !showLogs && !showReceive && homeSourceDetail == null,
                    enter = slideInVertically(tween(220)) { it } + fadeIn(tween(180)),
                    exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
                ) {
                    VeilNavigationBar(
                        current = tab,
                        tabs = tabs,
                        activeLabelOnly = state.settings.dockActiveLabelOnly,
                        dockStyle = state.settings.dockStyle,
                        onSelect = ::selectTab,
                    )
                }
                }
            },
        ) { insets ->
            val modifier = Modifier.padding(insets)

            PredictiveNavigation(
                page = when {
                    showLogs -> 2
                    showSplit -> 1
                    showReceive -> 3
                    homeSourceDetail != null -> 4
                    else -> 0
                },
                previous = if (showLogs || showSplit || showReceive || homeSourceDetail != null) 0 else null,
                onBack = {
                    showLogs = false
                    showSplit = false
                    showReceive = false
                    homeSourceDetail = null
                },
            ) { overlay ->
            if (overlay == 2) {
                LogsScreen(
                    provider = container.logs,
                    modifier = modifier.fillMaxSize(),
                    onBulletin = { state.showBulletin(it) },
                )
            } else if (overlay == 1) {
                SplitTunnelScreen(state = state, modifier = modifier.fillMaxSize())
            } else if (overlay == 3) {
                ReceiveScreen(state = state, modifier = modifier.fillMaxSize())
            } else if (overlay == 4) {
                val key = homeSourceDetail ?: lastHomeSourceDetail
                SourceDetail(
                    state = state,
                    subscription = key?.let { k -> state.subscriptions.firstOrNull { it.url == k } },
                    modifier = modifier.fillMaxSize(),
                    onBack = { homeSourceDetail = null },
                )
            } else {
                TabNavigation(
                    page = tab,
                    tabs = navTabs,
                    previous = when {
                        showLogs || showSplit || showReceive || homeSourceDetail != null || serverQuery.isNotEmpty() -> null
                        tab == Tab.SUBS && openedSource != null -> null
                        tab !in tabs -> if (hiddenReturnTab in tabs) hiddenReturnTab else Tab.SERVERS
                        tab == Tab.SETTINGS && settingsPage != SettingsPage.HOME -> null
                        tab != Tab.SERVERS -> Tab.SERVERS
                        else -> null
                    },
                    onSelect = ::selectTab,
                    swipeEnabled = !isFirstSetup && state.settings.swipeTabs && serverQuery.isEmpty() && !showAdd && !showQr,
                    animationsEnabled = state.settings.animateTabTransitions,
                ) { current ->
                    when (current) {
                        Tab.SERVERS -> ServersScreen(
                            state = state,
                            status = status,
                            listState = serverListState,
                            modifier = modifier,
                            active = foreground,
                            onOpenReceive = { showReceive = true },
                            onOpenSpoofer = {
                                settingsPage = SettingsPage.SPOOFER
                                tab = Tab.SETTINGS
                            },
                            onOpenSourceSettings = ::openHomeSourceDetail,
                            onAdd = { showAdd = true },
                            onScanQr = if (qrSupported && !state.isTv) ({ showQr = true }) else null,
                            query = serverQuery,
                            onQueryChange = { serverQuery = it },
                            openFiltersSignal = openFiltersSignal,
                            startSelectSignal = startSelectSignal,
                            onFilterActiveChange = { serversFilterActive = it },
                        )
                        Tab.STATS -> StatsScreen(
                            state = state,
                            status = status,
                            onOpenLogs = { showLogs = true },
                            modifier = modifier,
                        )
                        Tab.SUBS -> SubscriptionsScreen(
                            state = state,
                            modifier = modifier.fillMaxSize(),
                            opened = openedSource,
                            onOpen = ::openSourceInTab,
                            onBackFromDetail = { openedSource = null },
                            onAdd = { showAdd = true },
                            onOpenReceive = { showReceive = true },
                            onScanQr = if (qrSupported && !state.isTv) ({ showQr = true }) else null,
                        )
                        Tab.ROUTING -> RoutingScreen(
                            state = state,
                            onOpenSplit = { showSplit = true },
                            modifier = modifier,
                            homeScroll = routingScroll,
                        )
                        Tab.SHARING -> SharingScreen(state = state, modifier = modifier.fillMaxSize())
                        Tab.SETTINGS -> SettingsScreen(
                            state = state,
                            status = status,
                            onOpenSplit = { showSplit = true },
                            onOpenSubscriptions = {
                                openedSource = null
                                hiddenReturnTab = Tab.SETTINGS
                                tab = Tab.SUBS
                            },
                            onOpenLogs = { showLogs = true },
                            onOpenReceive = { showReceive = true },
                            modifier = modifier,
                            scroll = settingsScroll,
                            page = settingsPage,
                            onPage = { settingsPage = it },
                        )
                    }
                }
            }
            }
        }

            if (showRail) {
                TvNavigationRail(
                    current = tab,
                    tabs = tabs,
                    onSelect = ::selectTab,
                    activeLabelOnly = !state.isTv && state.settings.dockActiveLabelOnly,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = cutoutStart)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .fillMaxHeight()
                        .width(if (state.isTv) 72.dp else 74.dp),
                )
            }

        }

        if (state.pendingPairing != null) {
            TransferPicker(state)
        }
        TransferProgressDialog(state)
        AppUpdateDialog(state)

        if (showQr) {
            QrScannerDialog(
                onResult = { scanned ->
                    showQr = false
                    showAdd = false
                    state.addInput(scanned)
                },
                onDismiss = { showQr = false },
            )
        }

        val addSheet: @Composable () -> Unit = {
            AddSheet(
                state = state,
                onDone = { showAdd = false },
                onCancel = if (state.isTv) ({ showAdd = false }) else null,

                onScan = if (qrSupported && !state.isTv) {
                    {
                        showAdd = false
                        showQr = true
                    }
                } else {
                    null
                },
                onReceive = {
                    showAdd = false
                    showReceive = true
                },
            )
        }

        if (showAdd) {
            if (state.isTv) {
                Dialog(onDismissRequest = { showAdd = false }) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) { addSheet() }
                }
            } else {
                CompositionLocalProvider(LocalOverscrollFactory provides null) {
                    ModalBottomSheet(
                        onDismissRequest = { showAdd = false },
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
                    ) {
                        CompositionLocalProvider(LocalOverscrollFactory provides null) {
                            addSheet()
                        }
                    }
                }
            }
        }
        if (showIpServices) {
            IpAndServicesSheet(
                state = state,
                status = status,
                onDismiss = { showIpServices = false },
            )
        }
        CoreToolsDialogs(state)
        }
    }
    }
    }
}

private data class ExpressiveMenuEntry(
    val label: String,
    val icon: ImageVector,
    val badgeBg: Color,
    val badgeFg: Color,
    val onClick: () -> Unit,
)

@Composable
private fun ExpressiveMenuGroup(items: List<ExpressiveMenuEntry>) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEachIndexed { index, item ->
            val top = if (index == 0) 20.dp else 6.dp
            val bottom = if (index == items.lastIndex) 20.dp else 6.dp
            Surface(
                onClick = item.onClick,
                shape = RoundedCornerShape(
                    topStart = top,
                    topEnd = top,
                    bottomStart = bottom,
                    bottomEnd = bottom,
                ),
                color = scheme.surfaceContainerHighest,
                contentColor = scheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(item.badgeBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(
                            item.icon,
                            tint = item.badgeFg,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppUpdateDialog(state: VeilState) {
    state.updates.update?.let { release ->
        AlertDialog(
            onDismissRequest = { state.updates.dismissUpdate() },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tr("Доступно обновление", "Update available"), fontWeight = FontWeight.Bold)
                    Text(
                        "${state.updates.appVersion} → ${release.version}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (release.notes.isNotBlank()) {
                        MarkdownNotes(release.notes)
                    }
                    state.updates.updateError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                    val progress = state.updates.updateProgress
                    if (progress != null) {
                        ExpressiveWavyProgress(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { state.updates.downloadUpdate() },
                    shapes = ButtonDefaults.shapes(),
                    enabled = !state.updates.installingUpdate,
                ) {
                    Text(if (state.updates.updateDownloaded) tr("Установить", "Install") else tr("Скачать и установить", "Download and install"))
                }
            },
            dismissButton = {
                TextButton(onClick = { state.updates.dismissUpdate() }, enabled = !state.updates.installingUpdate) {
                    Text(tr("Позже", "Later"))
                }
            },
        )
    }
}

@Composable
private fun MarkdownNotes(raw: String) {
    val lines = remember(raw) { raw.replace("\r\n", "\n").lines() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            when {
                trimmed.startsWith("#### ") -> Text(
                    inlineMarkdown(trimmed.removePrefix("#### ")),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                )
                trimmed.startsWith("### ") -> Text(
                    inlineMarkdown(trimmed.removePrefix("### ")),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp),
                )
                trimmed.startsWith("## ") -> Text(
                    inlineMarkdown(trimmed.removePrefix("## ")),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 6.dp),
                )
                trimmed.startsWith("# ") -> Text(
                    inlineMarkdown(trimmed.removePrefix("# ")),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp),
                )
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("•", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Text(
                        inlineMarkdown(trimmed.drop(2)),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                }
                else -> Text(
                    inlineMarkdown(trimmed),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun inlineMarkdown(text: String): androidx.compose.ui.text.AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i + 2) {
                        pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold))
                        append(text.substring(i + 2, end))
                        pop()
                        i = end + 2
                    } else {
                        append("**"); i += 2
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i + 1) {
                        pushStyle(androidx.compose.ui.text.SpanStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
                        append(text.substring(i + 1, end))
                        pop()
                        i = end + 1
                    } else {
                        append('`'); i++
                    }
                }
                else -> {
                    append(text[i]); i++
                }
            }
        }
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VeilNavigationBar(
    current: Tab,
    tabs: List<Tab>,
    activeLabelOnly: Boolean,
    dockStyle: DockStyle,
    onSelect: (Tab) -> Unit,
) {
    if (dockStyle == DockStyle.FLOATING) {
        VeilFloatingDock(
            current = current,
            tabs = tabs,
            activeLabelOnly = activeLabelOnly,
            onSelect = onSelect,
        )
        return
    }
    val shown = if (current in tabs) current else Tab.SETTINGS
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        tabs.forEach { entry ->
            val isSelected = shown == entry
            val showLabel = !activeLabelOnly || isSelected
            val iconScale by animateFloatAsState(
                targetValue = if (isSelected) 1.08f else 1f,
                animationSpec = if (reduced) snap()
                else MaterialTheme.motionScheme.fastSpatialSpec(),
                label = "tab-icon-scale",
            )
            ShortNavigationBarItem(
                selected = isSelected,
                onClick = { onSelect(entry) },
                icon = {
                    TabIcon(
                        entry = entry,
                        description = if (showLabel) null else tabLabel(entry),
                        modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                    )
                },
                label = if (!showLabel) null else {
                    {
                        Text(
                            tabLabel(entry),
                            maxLines = 1,
                            style = MaterialTheme.typography.labelSmall,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                colors = ShortNavigationBarItemDefaults.colors(
                    selectedIndicatorColor = MaterialTheme.colorScheme.primary,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VeilFloatingDock(
    current: Tab,
    tabs: List<Tab>,
    activeLabelOnly: Boolean,
    onSelect: (Tab) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shown = if (current in tabs) current else Tab.SETTINGS
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    val selectedIndex = tabs.indexOf(shown).coerceAtLeast(0)
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val indicatorPos = remember { Animatable(selectedIndex.toFloat()) }
    var lastTabCount by remember { mutableStateOf(tabs.size) }
    LaunchedEffect(selectedIndex, tabs.size, reduced) {
        val target = selectedIndex.toFloat()
        if (reduced || lastTabCount != tabs.size) {
            lastTabCount = tabs.size
            indicatorPos.snapTo(target)
        } else {
            indicatorPos.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 460f,
                ),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
            ) {
                val count = tabs.size.coerceAtLeast(1)
                val slotWidth = maxWidth / count
                val slotWidthPx = with(density) { slotWidth.toPx() }
                val pillHeight = 54.dp

                // Single gliding indicator pill — pure graphicsLayer translationX, 0 relayouts per frame.
                Box(
                    modifier = Modifier
                        .width(slotWidth)
                        .height(pillHeight)
                        .graphicsLayer {
                            val dir = if (rtl) -1f else 1f
                            translationX = indicatorPos.value * slotWidthPx * dir
                        }
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(pillHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { entry ->
                        val isSelected = shown == entry
                        val label = tabLabel(entry)
                        val interaction = remember { MutableInteractionSource() }
                        val pressScale = pressScale(interaction, 0.92f)
                        val progress by animateFloatAsState(
                            targetValue = if (isSelected) 1f else 0f,
                            animationSpec = if (reduced) snap() else tween(200, easing = FastOutSlowInEasing),
                            label = "dock-item-progress",
                        )
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            animationSpec = if (reduced) snap() else tween(180, easing = FastOutSlowInEasing),
                            label = "dock-item-fg",
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = { onSelect(entry) },
                                )
                                .graphicsLayer {
                                    scaleX = pressScale
                                    scaleY = pressScale
                                }
                                .semantics {
                                    selected = isSelected
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (activeLabelOnly) {
                                TabIcon(
                                    entry = entry,
                                    description = if (isSelected) null else label,
                                    size = 23.dp,
                                    tint = contentColor,
                                    modifier = Modifier.graphicsLayer {
                                        translationY = -8.dp.toPx() * progress
                                        val s = 1f - 0.08f * progress
                                        scaleX = s
                                        scaleY = s
                                    },
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = contentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(start = 3.dp, end = 3.dp, bottom = 5.dp)
                                        .graphicsLayer {
                                            alpha = progress
                                            translationY = (1f - progress) * 4.dp.toPx()
                                        },
                                )
                            } else {
                                Column(
                                    modifier = Modifier.padding(horizontal = 3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                                ) {
                                    TabIcon(
                                        entry = entry,
                                        description = null,
                                        size = 21.dp,
                                        tint = contentColor,
                                        modifier = Modifier.graphicsLayer {
                                            val s = 1f + 0.06f * progress
                                            scaleX = s
                                            scaleY = s
                                        },
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = contentColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun tabLabel(entry: Tab): String = when (entry) {
    Tab.SERVERS -> tr("Главная", "Home")
    Tab.STATS -> tr("Статистика", "Stats")
    Tab.SUBS -> tr("Источники", "Sources")
    Tab.ROUTING -> tr("Маршрут", "Routing")
    Tab.SHARING -> tr("Раздача", "Sharing")
    Tab.SETTINGS -> tr("Настройки", "Settings")
}

@Composable
private fun TabIcon(
    entry: Tab,
    description: String? = null,
    size: Dp = 24.dp,
    tint: Color = androidx.compose.material3.LocalContentColor.current,
    modifier: Modifier = Modifier,
) {
    AppIcon(
        icon = when (entry) {
            Tab.SERVERS -> AppIcons.Shield
            Tab.STATS -> AppIcons.Stats
            Tab.SUBS -> AppIcons.Layers
            Tab.ROUTING -> AppIcons.Routing
            Tab.SHARING -> AppIcons.Wifi
            Tab.SETTINGS -> AppIcons.Settings
        },
        contentDescription = description,
        tint = tint,
        modifier = modifier.size(size),
    )
}

@Composable
private fun TvNavigationRail(
    current: Tab,
    tabs: List<Tab>,
    onSelect: (Tab) -> Unit,
    activeLabelOnly: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val requesters = remember { Tab.entries.associateWith { FocusRequester() } }

    val shown = if (current in tabs) current else Tab.SETTINGS

    val tv = LocalTvMode.current
    LaunchedEffect(shown, tv) {
        if (!tv) return@LaunchedEffect
        repeat(12) {
            delay(180)
            val ok = runCatching { requesters.getValue(shown).requestFocus() }.isSuccess
            if (ok) return@LaunchedEffect
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()).padding(vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            tabs.forEach { entry ->
                NavigationRailItem(
                    selected = shown == entry,
                    onClick = { onSelect(entry) },
                    icon = { TabIcon(entry) },
                    label = {
                        Text(
                            text = tabLabel(entry),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    },
                    alwaysShowLabel = !activeLabelOnly,
                    modifier = Modifier
                        .tvFocusRing(RoundedCornerShape(20.dp))
                        .focusRequester(requesters.getValue(entry)),
                )
            }
        }
    }
}
