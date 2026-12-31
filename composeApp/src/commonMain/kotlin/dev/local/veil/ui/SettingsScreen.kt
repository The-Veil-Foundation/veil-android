package dev.local.veil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import dev.local.veil.core.AppIconStyle
import dev.local.veil.core.Appearance
import dev.local.veil.core.ColorTheme
import dev.local.veil.core.ConnectionStyle
import dev.local.veil.core.ServerDnsMode
import dev.local.veil.core.SplitMode
import dev.local.veil.core.SpoofPreset
import dev.local.veil.core.SubscriptionPayload
import dev.local.veil.core.TcpStack
import dev.local.veil.platform.VpnPhase
import dev.local.veil.platform.VpnStatus

private val VpnPhase.label: String
    get() = when (this) {
        VpnPhase.DISCONNECTED -> tr("выключен", "off")
        VpnPhase.CONNECTING -> tr("подключение", "connecting")
        VpnPhase.CONNECTED -> tr("подключено", "connected")
        VpnPhase.PAUSED -> tr("пауза", "paused")
        VpnPhase.ERROR -> tr("ошибка", "error")
    }

internal enum class SettingsPage(val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    HOME(AppIcons.Settings),
    CONNECTION(AppIcons.Power),
    APPEARANCE(AppIcons.Palette),
    SPOOFER(AppIcons.Incognito),
    SUBSCRIPTIONS(AppIcons.Layers),
    NETWORK(AppIcons.Global),
    DIAGNOSTICS(AppIcons.Note),
    ABOUT(AppIcons.Info);

    fun title() = when (this) {
        HOME -> tr("Настройки", "Settings")
        CONNECTION -> tr("Подключение", "Connection")
        APPEARANCE -> tr("Оформление", "Appearance")
        SPOOFER -> tr("Спуфер", "Spoofer")
        SUBSCRIPTIONS -> tr("Подписки", "Subscriptions")
        NETWORK -> tr("Сеть туннеля", "Tunnel network")
        DIAGNOSTICS -> tr("Диагностика", "Diagnostics")
        ABOUT -> tr("О приложении", "About")
    }
}

@Composable
private fun SettingsIndex(state: VeilState, status: VpnStatus, onPage: (SettingsPage) -> Unit) {
    val settings = state.settings
    val scheme = MaterialTheme.colorScheme
    val selected = state.selected
    val landscape = serverBackground(settings, selected?.let { state.displayName(it) + " " + it.name }.orEmpty())
    Surface(
        onClick = { onPage(SettingsPage.APPEARANCE) },
        shape = RoundedCornerShape(32.dp, 32.dp, 12.dp, 12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 132.dp)
                .then(if (landscape == null) Modifier.valley(scheme.primaryContainer, scheme.primary)
                    else Modifier.cover(landscape))
                .background(Brush.horizontalGradient(listOf(Color(0xCB0D1224), Color(0x120D1224))))
                .padding(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(SettingsPage.APPEARANCE.title(), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                Text(
                    colorThemeTitle(settings.colorTheme) + " · " + languageTitle(settings.language),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
            }
            AccentIcon(AppIcons.Palette, Accent.SECONDARY, size = 52.dp)
        }
    }
    ConnectedChoices(
        count = Appearance.entries.size,
        selected = if (settings.pitchBlack) Appearance.DARK.ordinal else settings.appearance.ordinal,
        onSelect = { state.saveSettings(settings.copy(appearance = Appearance.entries[it], pitchBlack = false)) },
    ) { index ->
        val appearance = Appearance.entries[index]
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AppIcon(when (appearance) {
                Appearance.SYSTEM -> AppIcons.Settings
                Appearance.LIGHT -> AppIcons.Sun
                Appearance.DARK -> AppIcons.Moon
            }, modifier = Modifier.size(22.dp))
            Text(appearanceTitle(appearance), style = MaterialTheme.typography.labelMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
    Spacer(Modifier.height(2.dp))
    fun entry(page: SettingsPage, summary: String): @Composable () -> Unit = {
        SegmentAction(page.title(), summary, { onPage(page) }, page.icon)
    }
    val spoofSummary = buildString {
        append(spoofPresetTitle(settings.spoofPreset))
        append(" · HWID ")
        append(if (settings.sendHwid) tr("вкл", "on") else tr("выкл", "off"))
    }
    SegmentedGroup(rows = listOf(
        entry(
            SettingsPage.CONNECTION,
            tr("Автопереподключение, порт, раздача", "Auto-reconnect, port, sharing"),
        ),
        entry(SettingsPage.SPOOFER, spoofSummary),
        entry(SettingsPage.NETWORK, "DNS · IPv6 · MTU ${settings.mtu}"),
    ))
    Spacer(Modifier.height(4.dp))
    SegmentedGroup(rows = listOf(
        entry(SettingsPage.SUBSCRIPTIONS, tr("Подписок: ${state.subscriptions.size}", "Subscriptions: ${state.subscriptions.size}")),
        entry(SettingsPage.DIAGNOSTICS, tr("Туннель: ${status.phase.label}", "Tunnel: ${status.phase.label}")),
        entry(SettingsPage.ABOUT, "Veil ${state.updates.appVersion}"),
    ))
}

@Composable
internal fun SettingsScreen(
    state: VeilState,
    status: VpnStatus,
    onOpenSplit: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenLogs: () -> Unit = {},
    onOpenReceive: () -> Unit = {},
    page: SettingsPage,
    onPage: (SettingsPage) -> Unit,
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
) {
    val settings = state.settings
    val clipboard = LocalClipboardManager.current
    var confirmNewHwid by remember { mutableStateOf(false) }
    var editingHwid by remember { mutableStateOf(false) }
    var choosingLanguage by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }

    PredictiveNavigation(
        page = page,
        previous = if (page == SettingsPage.HOME) null else SettingsPage.HOME,
        onBack = { onPage(SettingsPage.HOME) },
        modifier = modifier.fillMaxSize(),
    ) { current ->
        val pageScroll = if (current == SettingsPage.HOME) scroll else rememberScrollState()
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(pageScroll)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (current) {
                SettingsPage.HOME -> SettingsIndex(state, status, onPage)
                SettingsPage.CONNECTION -> {
                    SettingsGroup(
                        title = tr("Подключение", "Connection"),
                        icon = AppIcons.Power,
                        rows = listOf<@Composable () -> Unit>(
                            {
                                SegmentSwitch(
                                    title = tr("Подключаться при запуске", "Connect on launch"),
                                    subtitle = tr("Сразу поднимать туннель к выбранному узлу", "Bring the tunnel up to the selected server"),
                                    checked = settings.autoConnect,
                                    onCheckedChange = { state.saveSettings(settings.copy(autoConnect = it)) },
                                    icon = AppIcons.Power,
                                )
                            },
                            {
                                SegmentSwitch(
                                    title = tr("Автопереподключение", "Auto-reconnect"),
                                    subtitle = tr("Восстанавливать туннель при обрыве соединения", "Automatically restore the tunnel after drops"),
                                    checked = settings.autoReconnect,
                                    onCheckedChange = { state.saveSettings(settings.copy(autoReconnect = it)) },
                                    icon = AppIcons.AutoRefresh,
                                )
                            },
                            {
                                SegmentAction(
                                    title = tr("Раздельный туннель", "Split tunneling"),
                                    subtitle = when (settings.splitMode) {
                                        SplitMode.OFF -> tr("Выключен — весь трафик в VPN", "Off — all traffic goes through the VPN")
                                        SplitMode.EXCLUDE -> tr("Все, кроме ${settings.splitPackages.size} прил.", "All except ${settings.splitPackages.size} apps")
                                        SplitMode.INCLUDE -> tr("Только ${settings.splitPackages.size} прил.", "Only ${settings.splitPackages.size} apps")
                                    },
                                    onClick = onOpenSplit,
                                    icon = AppIcons.Devices,
                                )
                            },
                            {
                                SegmentSwitch(
                                    title = tr("Живое уведомление", "Live notification"),
                                    subtitle = if (state.isTv) tr("Таймер подключения в уведомлении VPN", "Connection timer in the VPN notification") else tr(
                                        "Таймер VPN. Системная пилюля — на совместимых устройствах",
                                        "VPN timer. Live chip on supported devices",
                                    ),
                                    checked = settings.liveNotification,
                                    onCheckedChange = { state.saveSettings(settings.copy(liveNotification = it)) },
                                    icon = AppIcons.Bell,
                                )
                            },
                            {
                                SegmentSwitch(
                                    title = tr("Только локальный прокси", "Proxy-only mode"),
                                    subtitle = if (settings.randomLocalPort) {
                                        tr(
                                            "Без VPN-интерфейса: SOCKS/HTTP на случайном порту",
                                            "No TUN interface: local SOCKS/HTTP on a random port",
                                        )
                                    } else {
                                        tr(
                                            "Без VPN-интерфейса: SOCKS/HTTP на 127.0.0.1:${settings.proxyPort}",
                                            "No TUN interface: local SOCKS/HTTP on 127.0.0.1:${settings.proxyPort}",
                                        )
                                    },
                                    checked = settings.proxyOnly,
                                    onCheckedChange = { state.saveSettings(settings.copy(proxyOnly = it)) },
                                    icon = AppIcons.Server,
                                )
                            },
                            {
                                SegmentSwitch(
                                    title = tr("Случайный локальный порт", "Random local port"),
                                    subtitle = tr(
                                        "Выбирать свободный порт при каждом подключении",
                                        "Pick a free local port on every connection",
                                    ),
                                    checked = settings.randomLocalPort,
                                    onCheckedChange = { state.saveSettings(settings.copy(randomLocalPort = it)) },
                                    icon = AppIcons.Shuffle,
                                )
                            },
                        ) + listOfNotNull<@Composable () -> Unit>(
                            if (settings.proxyOnly && !settings.randomLocalPort) {
                                @Composable {
                                    PortInput(
                                        value = settings.proxyPort,
                                        label = tr("Порт локального прокси", "Local proxy port"),
                                        onCommit = { state.saveSettings(state.settings.copy(proxyPort = it)) },
                                    )
                                }
                            } else null,
                            state.openNotificationSettings?.takeUnless { state.isTv }?.let { openSettings ->
                                @Composable {
                                    SegmentAction(
                                        title = tr("Настройки уведомлений Android", "Android notification settings"),
                                        subtitle = tr("Разрешения и показ живых уведомлений", "Permissions and Live Update visibility"),
                                        icon = AppIcons.Settings,
                                        onClick = openSettings,
                                    )
                                }
                            },
                        ),
                    )

                    SettingsGroup(
                        title = tr("Обход блокировок", "Censorship bypass"),
                        icon = AppIcons.Shield,
                        rows = listOf(
                            {
                                SegmentSwitch(
                                    title = tr("Фрагментация TLS", "TLS fragmentation"),
                                    subtitle = tr("Дробит ClientHello, чтобы DPI не резал рукопожатие", "Splits ClientHello so DPI cannot cut the handshake"),
                                    checked = settings.fragment,
                                    onCheckedChange = { state.saveSettings(settings.copy(fragment = it)) },
                                    icon = AppIcons.ShieldCheck,
                                )
                            },
                            {
                                SegmentSwitch(
                                    title = tr("Keep-Alive (Hysteria2)", "Keep-Alive (Hysteria2)"),
                                    subtitle = tr("Поддерживает QUIC-соединение при простое (15 с)", "Keeps QUIC connections alive while idle (15s)"),
                                    checked = settings.keepalive,
                                    onCheckedChange = { state.saveSettings(settings.copy(keepalive = it)) },
                                    icon = AppIcons.Bolt,
                                )
                            },
                        ),
                    )
                    SharingSettings(state)
                }
                SettingsPage.APPEARANCE -> {
                    ColorThemePicker(
                        selected = settings.colorTheme,
                        dark = when (settings.appearance) {
                            Appearance.LIGHT -> false
                            Appearance.DARK -> true
                            Appearance.SYSTEM -> isSystemInDarkTheme()
                        } || settings.pitchBlack,
                        onSelect = { state.saveSettings(state.settings.copy(colorTheme = it)) },
                    )
                    if (state.supportsAppIconSwitch) {
                        AppIconPicker(
                            selected = settings.appIcon,
                            onSelect = { state.selectAppIcon(it) },
                        )
                    }
                    if (!state.isTv) {
                        ConnectionStylePicker(
                            selected = settings.connectionStyle,
                            onSelect = { state.saveSettings(state.settings.copy(connectionStyle = it)) },
                        )
                    }
                    SettingsGroup(
                        title = tr("Оформление", "Appearance"),
                        icon = AppIcons.Moon,
                        rows = listOf(
                            {
                                SegmentSwitch(
                                    title = "Pitch Black",
                                    subtitle = tr("Чёрный фон для OLED", "Pure black background for OLED"),
                                    checked = settings.pitchBlack,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(pitchBlack = it)) },
                                    icon = AppIcons.EyeOff,
                                )
                            },
                            {
                                SegmentAction(
                                    title = tr("Язык", "Language"),
                                    subtitle = languageTitle(settings.language),
                                    onClick = { choosingLanguage = true },
                                    icon = AppIcons.Global,
                                )
                            },
                        ),
                    )
                    BackgroundSettings(state)

                    SettingsGroup(
                        title = tr("Кастомизация", "Customization"),
                        icon = AppIcons.Tuning,
                        rows = listOf<@Composable () -> Unit>(
                            {
                                SegmentSwitch(
                                    title = tr("Подпись активной вкладки", "Label only the active tab"),
                                    subtitle = tr("В докбаре остальные вкладки показаны иконками", "Other dock tabs show only icons"),
                                    checked = settings.dockActiveLabelOnly,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(dockActiveLabelOnly = it)) },
                                    icon = AppIcons.Layers,
                                )
                            },
                            {
                                SegmentSwitch(
                                    title = tr("Свайпы между вкладками", "Swipe between tabs"),
                                    subtitle = tr("Проведите влево или вправо по экрану", "Swipe left or right across the screen"),
                                    checked = settings.swipeTabs,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(swipeTabs = it)) },
                                    icon = AppIcons.ChevronRight,
                                )
                            },
                            {
                                SegmentSwitch(
                                    title = tr("Анимация переходов", "Tab transition animation"),
                                    subtitle = tr("Плавное появление при смене вкладок", "Smooth fade-through when switching tabs"),
                                    checked = settings.animateTabTransitions,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(animateTabTransitions = it)) },
                                    icon = AppIcons.Layers,
                                )
                            },
                        ) + listOfNotNull<@Composable () -> Unit>(
                            {
                                SegmentSwitch(
                                    title = tr("Источники в докбаре", "Sources in the dock"),
                                    subtitle = tr("Отдельная вкладка со списком подписок", "Dedicated tab for the subscriptions list"),
                                    checked = settings.showSourcesTab,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(showSourcesTab = it)) },
                                    icon = AppIcons.Layers,
                                )
                            },
                            state.sharing?.let {
                                @Composable {
                                    SegmentSwitch(
                                        title = tr("Раздача в докбаре", "Sharing in the dock"),
                                        subtitle = tr("Быстрый доступ к Shizuku и прокси", "Quick access to Shizuku and proxy"),
                                        checked = settings.showSharingTab,
                                        onCheckedChange = { state.saveSettings(state.settings.copy(showSharingTab = it)) },
                                        icon = AppIcons.Share,
                                    )
                                }
                            },
                        ),
                    )
                }
                SettingsPage.SUBSCRIPTIONS -> {
                    SettingsGroup(
                        title = tr("Подписки", "Subscriptions"),
                        icon = AppIcons.Cloud,
                        rows = buildList<@Composable () -> Unit> {
                            add {
                                SegmentAction(
                                    title = if (state.subscriptions.isEmpty()) {
                                        tr("Подписок нет", "No subscriptions")
                                    } else {
                                        tr("Подписок: ${state.subscriptions.size}", "Subscriptions: ${state.subscriptions.size}")
                                    },
                                    subtitle = tr("Открыть список источников", "Open sources overview"),
                                    onClick = onOpenSubscriptions,
                                    icon = AppIcons.Layers,
                                )
                            }
                            add {
                                SegmentChoice(
                                    title = tr("Автообновление", "Auto refresh"),
                                    subtitle = tr("Как часто обновлять при запуске", "How often to refresh on launch"),
                                    options = listOf(0, 6, 12, 24).map { hours ->
                                        SegmentOption(
                                            if (hours == 0) tr("выкл", "off") else tr("${hours} ч", "${hours} h"),
                                            settings.autoRefreshHours == hours,
                                        ) {
                                            state.saveSettings(settings.copy(autoRefreshHours = hours))
                                        }
                                    },
                                    icon = AppIcons.Refresh,
                                )
                            }
                            if (settings.autoRefreshHours > 0) {
                                add {
                                    SegmentSwitch(
                                        title = tr("Только по Wi-Fi", "Wi-Fi only"),
                                        subtitle = tr(
                                            "Не запускать автообновление в мобильной сети; вручную доступно всегда",
                                            "Skip auto-refresh on cellular; manual refresh still works",
                                        ),
                                        checked = settings.autoRefreshWifiOnly,
                                        onCheckedChange = { state.saveSettings(settings.copy(autoRefreshWifiOnly = it)) },
                                        icon = AppIcons.Wifi,
                                    )
                                }
                            }
                            add {
                                SegmentAction(
                                    title = tr("Принять с другого устройства", "Receive from another device"),
                                    subtitle = tr("QR-код для переноса подписок", "QR code to transfer subscriptions"),
                                    onClick = onOpenReceive,
                                    icon = AppIcons.Qr,
                                )
                            }
                        },
                    )
                }
                SettingsPage.NETWORK -> {
                    SettingsGroup(
                        title = tr("Сеть туннеля", "Tunnel network"),
                        icon = AppIcons.Tuning,
                        rows = buildList<@Composable () -> Unit> {
                            add {
                                SegmentSwitch(
                                    title = "IPv6",
                                    subtitle = if (settings.ipv6) {
                                        tr("IPv6 идёт через VPN", "IPv6 goes through the VPN")
                                    } else {
                                        tr("Выключено: IPv6 пойдёт мимо VPN", "Off: IPv6 bypasses the VPN")
                                    },
                                    checked = settings.ipv6,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(ipv6 = it)) },
                                    icon = AppIcons.Global,
                                )
                            }
                            add {
                                SegmentSwitch(
                                    title = "FakeDNS",
                                    subtitle = tr(
                                        "Мгновенный DNS без задержек и утечек (198.18.0.0/15)",
                                        "Instant DNS with zero leaks (198.18.0.0/15)",
                                    ),
                                    checked = settings.fakeDns || settings.dnsSettings.fakeIpEnabled,
                                    onCheckedChange = {
                                        state.saveSettings(
                                            state.settings.copy(
                                                fakeDns = it,
                                                dnsSettings = state.settings.dnsSettings.copy(fakeIpEnabled = it),
                                            ),
                                        )
                                    },
                                    icon = AppIcons.Bolt,
                                )
                            }
                            add {
                                SegmentChoice(
                                    title = tr("TCP-стек TUN", "TUN TCP stack"),
                                    subtitle = tr("Пользовательский (smoltcp) или системный стек", "Userspace (smoltcp) or system stack"),
                                    options = listOf(
                                        TcpStack.USER to tr("User", "User"),
                                        TcpStack.SYSTEM to tr("System", "System"),
                                    ).map { (stack, label) ->
                                        SegmentOption(label, settings.tcpStack == stack) {
                                            state.saveSettings(state.settings.copy(tcpStack = stack))
                                        }
                                    },
                                    icon = AppIcons.Layers,
                                )
                            }
                            add {
                                SegmentChoice(
                                    title = "MTU",
                                    subtitle = tr("Размер пакета в туннеле", "Packet size in the tunnel"),
                                    options = listOf(1280, 1400, 1500).map { mtu ->
                                        SegmentOption("$mtu", settings.mtu == mtu) {
                                            state.saveSettings(state.settings.copy(mtu = mtu))
                                        }
                                    },
                                    icon = AppIcons.Tuning,
                                )
                            }
                            add {
                                SegmentChoice(
                                    title = tr("DNS для адреса сервера", "Bootstrap server DNS"),
                                    subtitle = tr("Через что резолвить домен самого VPN-сервера", "Resolver used for the VPN server hostname"),
                                    options = listOf(
                                        ServerDnsMode.AUTO to tr("Авто", "Auto"),
                                        ServerDnsMode.SYSTEM to tr("Система", "System"),
                                        ServerDnsMode.CLOUDFLARE to "CF",
                                        ServerDnsMode.GOOGLE to "Google",
                                        ServerDnsMode.CUSTOM to tr("Свой", "Custom"),
                                    ).map { (mode, label) ->
                                        SegmentOption(label, settings.serverDns == mode) {
                                            state.saveSettings(state.settings.copy(serverDns = mode))
                                        }
                                    },
                                    icon = AppIcons.Server,
                                )
                            }
                            if (settings.serverDns == ServerDnsMode.CUSTOM) {
                                add {
                                    TextSettingInput(
                                        stored = settings.customServerDns,
                                        label = tr("Bootstrap DNS (IP, tls:// или https://)", "Bootstrap DNS (IP, tls:// or https://)"),
                                        onCommit = { state.saveSettings(state.settings.copy(customServerDns = it)) },
                                    )
                                }
                            }
                            add {
                                ListInput(
                                    values = settings.dns,
                                    label = tr("DNS, если свой DNS в «Маршруте» выключен", "DNS when custom DNS in Routing is off"),
                                    onCommit = { state.saveSettings(state.settings.copy(dns = it)) },
                                )
                            }
                            add {
                                SegmentSwitch(
                                    title = tr("Фоновые пробы балансировщика", "Background balancer probes"),
                                    subtitle = tr("Периодически перепроверять узлы групп в фоне", "Periodically re-probe group members in the background"),
                                    checked = settings.balancerBackgroundProbes,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(balancerBackgroundProbes = it)) },
                                    icon = AppIcons.AutoRefresh,
                                )
                            }
                            add {
                                OptionalListInput(
                                    values = settings.proxyHosts,
                                    label = tr("Всегда через прокси (домены через запятую)", "Always proxy hosts (comma-separated)"),
                                    onCommit = { state.saveSettings(state.settings.copy(proxyHosts = it)) },
                                )
                            }
                        },
                    )
                    PingSettings(state)
                }
                SettingsPage.SPOOFER -> {
                    SettingsGroup(
                        title = tr("Маскировка клиента", "Client spoofing"),
                        icon = AppIcons.Incognito,
                        rows = listOf(
                            {
                                SegmentChoice(
                                    title = tr("Spoof as", "Spoof as"),
                                    subtitle = tr(
                                        "Каким клиентом Veil представляется при загрузке подписок",
                                        "Which client Veil identifies as when fetching subscriptions",
                                    ),
                                    options = listOf(
                                        SpoofPreset.HAPP to "Happ",
                                        SpoofPreset.VEIL to "Veil",
                                        SpoofPreset.CUSTOM to tr("Свой", "Custom"),
                                    ).map { (preset, label) ->
                                        SegmentOption(label, settings.spoofPreset == preset) {
                                            val updatedUa = when (preset) {
                                                SpoofPreset.HAPP -> ""
                                                SpoofPreset.VEIL -> ""
                                                SpoofPreset.CUSTOM -> settings.userAgent.ifBlank { SubscriptionPayload.HAPP_USER_AGENT }
                                            }
                                            state.saveSettings(
                                                state.settings.copy(
                                                    spoofPreset = preset,
                                                    userAgent = updatedUa,
                                                ),
                                            )
                                        }
                                    },
                                    icon = AppIcons.Incognito,
                                )
                            },
                            {
                                SpooferUserAgentInput(
                                    preset = settings.spoofPreset,
                                    stored = settings.userAgent,
                                    onCommit = { raw ->
                                        val clean = raw.trim()
                                        val nextPreset = when (clean) {
                                            SubscriptionPayload.HAPP_USER_AGENT -> SpoofPreset.HAPP
                                            dev.local.veil.AppVersion.USER_AGENT -> SpoofPreset.VEIL
                                            else -> SpoofPreset.CUSTOM
                                        }
                                        state.saveSettings(
                                            state.settings.copy(
                                                spoofPreset = nextPreset,
                                                userAgent = if (nextPreset == SpoofPreset.CUSTOM) clean else "",
                                            ),
                                        )
                                    },
                                )
                            },
                        ),
                    )
                    SettingsGroup(
                        title = tr("Идентичность (HWID)", "Identity (HWID)"),
                        icon = AppIcons.Transfer,
                        rows = buildList<@Composable () -> Unit> {
                            add {
                                SegmentSwitch(
                                    title = tr("Отправлять HWID и данные устройства", "Send HWID & device info"),
                                    subtitle = tr(
                                        "Отправлять HWID, модель и версию ОС провайдерам, которые считают устройства",
                                        "Send HWID, device model, and OS version to providers that count devices",
                                    ),
                                    checked = settings.sendHwid,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(sendHwid = it)) },
                                    icon = AppIcons.Shield,
                                )
                            }
                            if (settings.sendHwid) {
                                add {
                                    SegmentAction(
                                        title = tr("Identity (HWID)", "Identity (HWID)"),
                                        subtitle = state.deviceId + " · " + tr("нажмите, чтобы скопировать", "tap to copy"),
                                        onClick = {
                                            clipboard.setText(AnnotatedString(state.deviceId))
                                            state.showBulletin(tr("ID скопирован", "ID copied"), BulletinKind.SUCCESS)
                                        },
                                        icon = AppIcons.Copy,
                                    )
                                }
                                add {
                                    SegmentAction(
                                        title = tr("Перегенерировать identity", "Regenerate identity"),
                                        subtitle = tr("Выпустить новый HWID (провайдер увидит новое устройство)", "Issue a new HWID (provider will see a new device)"),
                                        onClick = { confirmNewHwid = true },
                                        icon = AppIcons.Refresh,
                                    )
                                }
                                add {
                                    SegmentAction(
                                        title = tr("Редактировать вручную", "Edit manually"),
                                        subtitle = tr("Задать HWID, который выдал провайдер", "Set a custom HWID issued by your provider"),
                                        onClick = { editingHwid = true },
                                        icon = AppIcons.Edit,
                                    )
                                }
                            }
                        },
                    )
                }
                SettingsPage.DIAGNOSTICS -> {
                    SettingsGroup(
                        title = tr("Диагностика", "Diagnostics"),
                        icon = AppIcons.Note,
                        rows = buildList<@Composable () -> Unit> {
                            add {
                                SegmentAction(
                                    title = tr("Проверить соединение", "Test connection"),
                                    subtitle = tr("Проверить выбранный узел", "Test the selected server"),
                                    onClick = { state.checkConnection() },
                                    icon = AppIcons.ShieldCheck,
                                )
                            }
                            if (state.coreAvailable) {
                                add {
                                    SegmentAction(
                                        title = tr("Тест скорости", "Speedtest"),
                                        subtitle = state.selected?.let { state.displayName(it) } ?: tr("Выберите узел", "Select a server"),
                                        onClick = {
                                            state.selected?.let(state.tools::startSpeedtest)
                                                ?: state.showBulletin(tr("Сначала выберите узел", "Select a server first"), BulletinKind.INFO)
                                        },
                                        icon = AppIcons.Stopwatch,
                                    )
                                }
                                add {
                                    SegmentAction(
                                        title = tr("Доступность сервисов", "Service availability"),
                                        subtitle = tr("ChatGPT · Claude · Gemini через выбранный узел", "ChatGPT · Claude · Gemini via selected server"),
                                        onClick = {
                                            state.selected?.let(state.tools::checkServices)
                                                ?: state.showBulletin(tr("Сначала выберите узел", "Select a server first"), BulletinKind.INFO)
                                        },
                                        icon = AppIcons.Global,
                                    )
                                }
                                add {
                                    SegmentAction(
                                        title = tr("Определить страны серверов", "Detect server countries"),
                                        subtitle = if (state.tools.countriesBusy) {
                                            tr("Проверяем…", "Detecting…")
                                        } else if (state.tools.detectedCountries.isNotEmpty()) {
                                            tr("Определено: ${state.tools.detectedCountries.size}", "Detected: ${state.tools.detectedCountries.size}")
                                        } else {
                                            tr("Узнать реальную страну выхода через ядро", "Check actual exit country via core")
                                        },
                                        onClick = { state.tools.detectCountries(state.visibleServers) },
                                        icon = AppIcons.Search,
                                    )
                                }
                                add {
                                    SegmentAction(
                                        title = tr("Маршрутизация ядра", "Inspect core routing"),
                                        subtitle = tr("Итоговые правила и DNS, собранные ядром", "Effective rules and DNS built by the core"),
                                        onClick = {
                                            state.selected?.let(state.tools::inspectRouting)
                                                ?: state.showBulletin(tr("Сначала выберите узел", "Select a server first"), BulletinKind.INFO)
                                        },
                                        icon = AppIcons.Routing,
                                    )
                                }
                                if (status.isConnected) {
                                    add {
                                        SegmentAction(
                                            title = tr("DNS через туннель", "Tunnel DNS lookup"),
                                            subtitle = tr("Разрешить домен через активный движок", "Resolve a hostname through the active core"),
                                            onClick = { state.tools.openResolveDialog() },
                                            icon = AppIcons.Server,
                                        )
                                    }
                                }
                            }
                            add {
                                SegmentAction(
                                    title = tr("Логи приложения и ядра", "App and core logs"),
                                    subtitle = tr("Туннель: ${status.phase.label}", "Tunnel: ${status.phase.label}"),
                                    onClick = onOpenLogs,
                                    icon = AppIcons.Note,
                                )
                            }
                            add {
                                SegmentAction(
                                    title = tr("Поделиться диагностикой", "Share diagnostics"),
                                    subtitle = tr("Без адресов, ссылок, ключей и логов", "No addresses, links, keys or logs"),
                                    onClick = {
                                        state.share("Veil ${state.updates.appVersion}\n" + dev.local.veil.core.diagnosticSummary(state.servers, state.subscriptions.size))
                                    },
                                    icon = AppIcons.Document,
                                )
                            }
                            add {
                                SegmentChoice(
                                    title = tr("Уровень лога", "Log level"),
                                    subtitle = tr("Подробность диагностики ядра", "Core diagnostics verbosity"),
                                    options = listOf(
                                        "error" to tr("Ошибки", "Errors"),
                                        "warning" to tr("Предупреждения", "Warnings"),
                                        "info" to tr("Инфо", "Info"),
                                        "debug" to tr("Отладка", "Debug"),
                                    ).map { (value, label) ->
                                        SegmentOption(label, settings.logLevel == value) {
                                            state.saveSettings(state.settings.copy(logLevel = value))
                                        }
                                    },
                                    icon = AppIcons.Filter,
                                )
                            }
                        },
                    )
                }
                SettingsPage.ABOUT -> {
                    val coreLabel = state.coreVersion?.takeIf { it.isNotBlank() }
                        ?.let { if (it.startsWith("veil-core", ignoreCase = true)) it else "veil-core $it" }
                        ?: tr("veil-core недоступно", "veil-core unavailable")
                    AboutHeroCard(
                        appVersion = state.updates.appVersion,
                        coreLabel = coreLabel,
                    )
                    SettingsGroup(
                        title = tr("Ссылки", "Links"),
                        icon = AppIcons.Link,
                        rows = listOf(
                            {
                                SegmentAction(
                                    title = tr("Telegram-канал", "Telegram channel"),
                                    subtitle = "t.me/veilclient",
                                    onClick = { state.updates.openUrl(TELEGRAM_CHANNEL_URL) },
                                    icon = AppIcons.Send,
                                )
                            },
                            {
                                SegmentAction(
                                    title = tr("GitHub · Veil Android", "GitHub · Veil Android"),
                                    subtitle = "The-Veil-Foundation/veil-android",
                                    onClick = { state.updates.openSource() },
                                    icon = AppIcons.OpenInNew,
                                )
                            },
                            {
                                SegmentAction(
                                    title = tr("GitHub · veil-core", "GitHub · veil-core"),
                                    subtitle = "The-Veil-Foundation/veil-core",
                                    onClick = { state.updates.openUrl("https://github.com/The-Veil-Foundation/veil-core") },
                                    icon = AppIcons.OpenInNew,
                                )
                            },
                        ),
                    )
                    SettingsGroup(
                        title = tr("Лицензия", "License"),
                        icon = AppIcons.Document,
                        rows = listOf(
                            { SegmentInfo(tr("Лицензия приложения", "App license"), "GNU GPL-3.0-or-later") },
                            { SegmentInfo(tr("Лицензия ядра", "Core license"), "GPL-3.0-or-later (veil-core / ryNet)") },
                            {
                                SegmentAction(
                                    title = tr("Текст лицензии (GPLv3)", "View license (GPLv3)"),
                                    subtitle = tr("Свободное ПО без каких-либо гарантий", "Free software without warranty"),
                                    onClick = { state.updates.openUrl("https://github.com/The-Veil-Foundation/veil-android/blob/main/LICENSE") },
                                    icon = AppIcons.OpenInNew,
                                )
                            },
                            {
                                SegmentAction(
                                    title = tr("Сторонние лицензии", "Open-source notices"),
                                    subtitle = tr("veil-core (ryNet), v2rayNG, AOSP, Compose, ZXing, Shizuku", "veil-core (ryNet), v2rayNG, AOSP, Compose, ZXing, Shizuku"),
                                    onClick = { showLicenses = true },
                                    icon = AppIcons.Info,
                                )
                            },
                        ),
                    )
                    SettingsGroup(
                        title = tr("Сведения", "Details"),
                        icon = AppIcons.Info,
                        rows = listOf(
                            { SegmentInfo(tr("Разработчик", "Developer"), "The Veil Foundation") },
                            { SegmentInfo(tr("Приложение", "App version"), state.updates.appVersion) },
                            { SegmentInfo(tr("Ядро", "Core"), coreLabel) },
                            { SegmentInfo(tr("Узлов / подписок", "Servers / subscriptions"), "${state.servers.size} / ${state.subscriptions.size}") },
                            { SegmentInfo(tr("Туннель", "Tunnel"), status.phase.label) },
                        ),
                    )
                    if (dev.local.veil.AppVersion.SELF_UPDATE_ENABLED) {
                        SettingsGroup(
                            title = tr("Обновления", "Updates"),
                            icon = AppIcons.Update,
                            rows = listOf {
                                SegmentAction(
                                    title = tr("Проверить обновления", "Check for updates"),
                                    subtitle = tr("Текущая версия ${state.updates.appVersion} · GitHub Releases", "Current version ${state.updates.appVersion} · GitHub Releases"),
                                    onClick = { state.updates.checkUpdates() },
                                    icon = AppIcons.Update,
                                )
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    if (choosingLanguage) {
        LanguageActionsSheet(
            selectedLanguage = settings.language,
            onSelect = { state.saveSettings(state.settings.copy(language = it)) },
            onDismiss = { choosingLanguage = false },
        )
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text(tr("Лицензии и уведомления", "Licenses & notices"), fontWeight = FontWeight.Black) },
            text = {
                Column(
                    Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        tr(
                            "Veil для Android — свободное ПО под лицензией GNU GPL-3.0-or-later. Поставляется «как есть», без каких-либо гарантий.\nCopyright © 2026 The Veil Foundation.",
                            "Veil for Android is free software licensed under GNU GPL-3.0-or-later, provided AS IS without any warranty.\nCopyright © 2026 The Veil Foundation.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "• veil-core (librynet.so) — GPL-3.0-or-later (based on yzewe/ryNet)\n" +
                            "• ShellContextCompat.kt — adapted from v2rayNG PR #5903 (GPL-3.0)\n" +
                            "• LoadingShapes.kt — The Android Open Source Project (Apache-2.0)\n" +
                            "• Kotlin, Compose Multiplatform, AndroidX, ZXing, Shizuku — Apache-2.0\n\n" +
                            tr(
                                "Полные тексты лицензий включены в APK (assets/licenses/) и доступны в репозитории GitHub.",
                                "Full license texts are bundled in the APK (assets/licenses/) and available in the GitHub repository.",
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) { Text(tr("Закрыть", "Close")) }
            },
        )
    }

    if (confirmNewHwid) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmNewHwid = false },
            title = { Text(tr("Выпустить новый ID?", "Issue a new ID?"), fontWeight = FontWeight.Black) },
            text = { Text(tr("Провайдер увидит новое устройство: оно может занять ещё один слот, а старое останется в списке панели.", "Your provider will see a new device: it may take another slot, and the old one stays in the panel's list.")) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmNewHwid = false
                    state.regenerateDeviceId()
                }) { Text(tr("Новый ID", "New ID")) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmNewHwid = false }) { Text(tr("Отмена", "Cancel")) }
            },
        )
    }

    if (editingHwid) {
        TextDialog(
            title = tr("ID устройства", "Device ID"),
            initial = state.deviceId,
            placeholder = state.deviceId,
            hint = tr("Можно поправить текущий или вставить ID от провайдера. Буквы станут заглавными.", "Edit the current one or paste the ID your provider issued. Letters become uppercase."),
            onDismiss = { editingHwid = false },
            onSave = { value ->
                if (state.setDeviceId(value)) editingHwid = false
            },
        )
    }
}

@Composable
private fun ListInput(values: List<String>, label: String, onCommit: (List<String>) -> Unit) {
    var text by remember { mutableStateOf(values.joinToString(", ")) }
    SegmentInput(
        value = text,
        onValueChange = { raw ->
            text = raw
            val parsed = raw.split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() }

            if (parsed.isNotEmpty()) onCommit(parsed)
        },
        label = label,
    )
}

@Composable
private fun OptionalListInput(values: List<String>, label: String, onCommit: (List<String>) -> Unit) {
    var text by remember { mutableStateOf(values.joinToString(", ")) }
    SegmentInput(
        value = text,
        onValueChange = { raw ->
            text = raw
            val parsed = raw.split(',', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            onCommit(parsed)
        },
        label = label,
    )
}

@Composable
private fun TextSettingInput(stored: String, label: String, onCommit: (String) -> Unit) {
    var text by remember { mutableStateOf(stored) }
    SegmentInput(
        value = text,
        onValueChange = { raw ->
            text = raw
            onCommit(raw.trim())
        },
        label = label,
    )
}

@Composable
private fun PortInput(value: Int, label: String, onCommit: (Int) -> Unit) {
    var text by remember { mutableStateOf(value.toString()) }
    SegmentInput(
        value = text,
        onValueChange = { raw ->
            text = raw.filter { it.isDigit() }.take(5)
            text.toIntOrNull()?.takeIf { it in 1024..65535 }?.let(onCommit)
        },
        label = label,
    )
}

@Composable
private fun SpooferUserAgentInput(
    preset: SpoofPreset,
    stored: String,
    onCommit: (String) -> Unit,
) {
    val activeValue = when (preset) {
        SpoofPreset.HAPP -> SubscriptionPayload.HAPP_USER_AGENT
        SpoofPreset.VEIL -> dev.local.veil.AppVersion.USER_AGENT
        SpoofPreset.CUSTOM -> stored
    }
    var text by remember(preset) { mutableStateOf(activeValue) }
    SegmentInput(
        value = text,
        onValueChange = { raw ->
            text = raw
            onCommit(raw)
        },
        label = tr("User-Agent (можно редактировать)", "User-Agent (editable)"),
        icon = AppIcons.Edit,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
    )
}

private const val TELEGRAM_CHANNEL_URL = "https://t.me/veilclient"

@Composable
private fun colorThemeTitle(theme: ColorTheme): String = when (theme) {
    ColorTheme.MATERIAL_YOU -> "Material You"
    ColorTheme.DEFAULT -> tr("Стандартная", "Default")
    ColorTheme.OCEAN -> tr("Океан", "Ocean")
    ColorTheme.FOREST -> tr("Лес", "Forest")
    ColorTheme.SUNSET -> tr("Закат", "Sunset")
    ColorTheme.LAVENDER -> tr("Лаванда", "Lavender")
    ColorTheme.MONOCHROME -> tr("Монохром", "Monochrome")
}

@Composable
private fun spoofPresetTitle(preset: SpoofPreset): String = when (preset) {
    SpoofPreset.HAPP -> "Happ"
    SpoofPreset.VEIL -> "Veil"
    SpoofPreset.CUSTOM -> tr("Свой", "Custom")
}

@Composable
private fun appIconTitle(style: AppIconStyle): String = when (style) {
    AppIconStyle.CLASSIC -> tr("Классическая", "Classic")
    AppIconStyle.DARK -> tr("Тёмная", "Dark")
    AppIconStyle.LIGHT -> tr("Светлая", "Light")
    AppIconStyle.MONOCHROME -> tr("Монохром", "Mono")
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ColorThemePicker(
    selected: ColorTheme,
    dark: Boolean,
    onSelect: (ColorTheme) -> Unit,
) {
    val dynamic = dynamicColorScheme(dark)
    val scheme = MaterialTheme.colorScheme
    SettingsGroup(
        title = tr("Цветовая тема", "Color theme"),
        icon = AppIcons.Palette,
        rows = listOf {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ColorTheme.entries.forEach { theme ->
                    val palette = paletteScheme(theme, dark, if (theme == ColorTheme.MATERIAL_YOU) dynamic else null)
                    val isSelected = selected == theme
                    val swatchShape = rememberMorphShape(isSelected, MaterialShapePresets.Cookie, turn = 0.25f)
                    val interaction = remember { MutableInteractionSource() }
                    val scale = pressScale(interaction, 0.94f)
                    val cardBg by animateColorAsState(
                        if (isSelected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        MaterialTheme.motionScheme.fastEffectsSpec(),
                        label = "theme-bg",
                    )
                    val cardFg by animateColorAsState(
                        if (isSelected) scheme.onPrimaryContainer else scheme.onSurface,
                        MaterialTheme.motionScheme.fastEffectsSpec(),
                        label = "theme-fg",
                    )
                    Surface(
                        onClick = { onSelect(theme) },
                        interactionSource = interaction,
                        shape = RoundedCornerShape(22.dp),
                        color = cardBg,
                        contentColor = cardFg,
                        modifier = Modifier.width(96.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                    ) {
                        Column(
                            Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(swatchShape)
                                    .background(palette.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(palette.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        AppIcon(
                                            AppIcons.Check,
                                            tint = palette.onPrimary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                colorThemeTitle(theme),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectionStylePicker(
    selected: ConnectionStyle,
    onSelect: (ConnectionStyle) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    SettingsGroup(
        title = tr("Кнопка подключения", "Connection button"),
        icon = AppIcons.Power,
        rows = listOf {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ConnectionStyle.entries.forEach { style ->
                    val isSelected = selected == style
                    val interaction = remember { MutableInteractionSource() }
                    val scale = pressScale(interaction, 0.94f)
                    val cardBg by animateColorAsState(
                        if (isSelected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        MaterialTheme.motionScheme.fastEffectsSpec(),
                        label = "conn-style-bg",
                    )
                    val cardFg by animateColorAsState(
                        if (isSelected) scheme.onPrimaryContainer else scheme.onSurface,
                        MaterialTheme.motionScheme.fastEffectsSpec(),
                        label = "conn-style-fg",
                    )
                    val accent = if (isSelected) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.7f)
                    val muted = if (isSelected) scheme.onPrimaryContainer.copy(alpha = 0.2f) else scheme.onSurfaceVariant.copy(alpha = 0.16f)

                    Surface(
                        onClick = { onSelect(style) },
                        interactionSource = interaction,
                        shape = RoundedCornerShape(20.dp),
                        color = cardBg,
                        contentColor = cardFg,
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            },
                    ) {
                        Column(
                            Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ConnectionStyleThumbnail(
                                style = style,
                                frameColor = scheme.surfaceContainerLowest.copy(alpha = if (isSelected) 0.85f else 0.65f),
                                accentColor = accent,
                                mutedColor = muted,
                            )
                            Text(
                                connectionStyleLabel(style),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun ConnectionStyleThumbnail(
    style: ConnectionStyle,
    frameColor: Color,
    accentColor: Color,
    mutedColor: Color,
) {
    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(frameColor)
            .padding(5.dp),
    ) {
        when (style) {
            ConnectionStyle.CARD -> Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor),
                )
                repeat(2) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(mutedColor),
                    )
                }
            }
            ConnectionStyle.COMPACT -> Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(accentColor),
                )
                repeat(3) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(mutedColor),
                    )
                }
            }
            ConnectionStyle.BOTTOM_BAR -> Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(3) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(mutedColor),
                    )
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(11.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(accentColor),
                )
            }
            ConnectionStyle.FLOATING -> Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(4) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(mutedColor),
                        )
                    }
                }
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppIconPicker(
    selected: AppIconStyle,
    onSelect: (AppIconStyle) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    SettingsGroup(
        title = tr("Иконка приложения", "App icon"),
        icon = AppIcons.Shield,
        rows = listOf {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppIconStyle.entries.forEach { style ->
                    val isSelected = selected == style
                    val (bg, fg) = when (style) {
                        AppIconStyle.CLASSIC -> Color(0xFFDCE8D5) to Color(0xFF304E40)
                        AppIconStyle.DARK -> Color(0xFF0B0C12) to Color(0xFFC5BDFF)
                        AppIconStyle.LIGHT -> Color(0xFFF4F3FF) to Color(0xFF4944B9)
                        AppIconStyle.MONOCHROME -> Color(0xFF1E1E22) to Color(0xFFF5F5F7)
                    }
                    val interaction = remember { MutableInteractionSource() }
                    val scale = pressScale(interaction, 0.94f)
                    val badgeShape = rememberMorphShape(isSelected, MaterialShapePresets.Cookie, turn = 0.25f)
                    val cardBg by animateColorAsState(
                        if (isSelected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        MaterialTheme.motionScheme.fastEffectsSpec(),
                        label = "icon-bg",
                    )
                    val cardFg by animateColorAsState(
                        if (isSelected) scheme.onPrimaryContainer else scheme.onSurface,
                        MaterialTheme.motionScheme.fastEffectsSpec(),
                        label = "icon-fg",
                    )
                    Surface(
                        onClick = { onSelect(style) },
                        interactionSource = interaction,
                        shape = RoundedCornerShape(20.dp),
                        color = cardBg,
                        contentColor = cardFg,
                        modifier = Modifier.weight(1f).graphicsLayer { scaleX = scale; scaleY = scale },
                    ) {
                        Column(
                            Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(badgeShape)
                                    .background(if (isSelected) scheme.primary else Color.Transparent)
                                    .padding(3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                VeilMark(size = 38.dp, background = bg, foreground = fg)
                            }
                            Text(
                                appIconTitle(style),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AboutHeroCard(
    appVersion: String,
    coreLabel: String,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    val orbit = if (!reduced) {
        val spin = rememberInfiniteTransition(label = "about-orbit")
        val deg by spin.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(26000, easing = LinearEasing)),
            label = "about-orbit-deg",
        )
        deg
    } else 0f
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = scheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.size(88.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = orbit }
                        .clip(CachedMaterialShapes.Cookie9Sided)
                        .background(scheme.primaryContainer),
                )
                VeilMark(
                    size = 58.dp,
                    background = scheme.primary,
                    foreground = scheme.onPrimary,
                )
            }
            Text("Veil", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = CircleShape, color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer) {
                    Text(
                        "v$appVersion",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
                Surface(shape = CircleShape, color = scheme.secondaryContainer, contentColor = scheme.onSecondaryContainer) {
                    Text(
                        coreLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}
