package dev.local.veil.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import dev.local.veil.core.Appearance
import dev.local.veil.core.ServerDnsMode
import dev.local.veil.core.SplitMode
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
    APPEARANCE(AppIcons.Moon),
    SUBSCRIPTIONS(AppIcons.Layers),
    NETWORK(AppIcons.Global),
    DEVICE(AppIcons.Transfer),
    DIAGNOSTICS(AppIcons.Note),
    ABOUT(AppIcons.Info);

    fun title() = when (this) {
        HOME -> tr("Настройки", "Settings")
        CONNECTION -> tr("Подключение", "Connection")
        APPEARANCE -> tr("Оформление", "Appearance")
        SUBSCRIPTIONS -> tr("Подписки", "Subscriptions")
        NETWORK -> tr("Сеть туннеля", "Tunnel network")
        DEVICE -> tr("Устройство", "Device")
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
                Text(tr("Фон, язык и вкладки", "Background, language and tabs"),
                    style = MaterialTheme.typography.bodyMedium, color = Color.White)
            }
            AccentIcon(AppIcons.Edit, Accent.SECONDARY, size = 52.dp)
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
    SegmentedGroup(rows = listOf(
        entry(SettingsPage.CONNECTION, tr("Раздельный туннель, уведомления", "Split tunneling, notifications")),
        entry(SettingsPage.SUBSCRIPTIONS, tr("Подписок: ${state.subscriptions.size}", "Subscriptions: ${state.subscriptions.size}")),
        entry(SettingsPage.NETWORK, "DNS · IPv6 · MTU ${settings.mtu}"),
    ))
    Spacer(Modifier.height(4.dp))
    SegmentedGroup(rows = listOf(
        entry(SettingsPage.DEVICE, tr("ID устройства", "Device ID")),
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
    var showAbout by remember { mutableStateOf(false) }
    var confirmNewHwid by remember { mutableStateOf(false) }
    var editingHwid by remember { mutableStateOf(false) }
    var choosingLanguage by remember { mutableStateOf(false) }
    var choosingChain by remember { mutableStateOf(false) }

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
                                val entry = settings.chainServerId?.let { id -> state.servers.firstOrNull { it.id == id } }
                                SegmentAction(
                                    title = tr("Цепочка серверов", "Server chain"),
                                    subtitle = if (entry != null) {
                                        tr("Вход: ${state.displayName(entry)}", "Entry: ${state.displayName(entry)}")
                                    } else {
                                        tr("Выключена — подключение напрямую к узлу", "Off — connect directly to the server")
                                    },
                                    onClick = { choosingChain = true },
                                    icon = AppIcons.Routing,
                                )
                            },
                            {
                                SegmentSwitch(
                                    title = tr("Только локальный прокси", "Proxy-only mode"),
                                    subtitle = tr(
                                        "Без VPN-интерфейса: SOCKS/HTTP на 127.0.0.1:${settings.proxyPort}",
                                        "No TUN interface: local SOCKS/HTTP on 127.0.0.1:${settings.proxyPort}",
                                    ),
                                    checked = settings.proxyOnly,
                                    onCheckedChange = { state.saveSettings(settings.copy(proxyOnly = it)) },
                                    icon = AppIcons.Server,
                                )
                            },
                        ) + listOfNotNull<@Composable () -> Unit>(
                            if (settings.proxyOnly) {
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
                    BackgroundSettings(state)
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
                                    subtitle = tr("Направление движения следует порядку вкладок", "Motion follows the order of the tabs"),
                                    checked = settings.animateTabTransitions,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(animateTabTransitions = it)) },
                                    icon = AppIcons.Layers,
                                )
                            },
                        ) + listOfNotNull<@Composable () -> Unit>(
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
                        rows = listOf(
                            {
                                SegmentAction(
                                    title = if (state.subscriptions.isEmpty()) {
                                        tr("Подписок нет", "No subscriptions")
                                    } else {
                                        tr("Подписок: ${state.subscriptions.size}", "Subscriptions: ${state.subscriptions.size}")
                                    },
                                    subtitle = tr("Обновить, добавить, удалить", "Refresh, add, remove"),
                                    onClick = onOpenSubscriptions,
                                    icon = AppIcons.Layers,
                                )
                            },
                            {
                                SegmentSwitch(
                                    title = tr("Показывать вкладку «Источники»", "Show the Sources tab"),
                                    subtitle = tr(
                                        "Откуда взялись серверы и что вернул каждый источник. Без вкладки страница открывается рядом выше.",
                                        "Where the servers came from and what each source returned. Without the tab, the row above opens it.",
                                    ),
                                    checked = settings.showSourcesTab,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(showSourcesTab = it)) },
                                    icon = AppIcons.Eye,
                                )
                            },
                            {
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
                            },
                            {
                                SegmentAction(
                                    title = tr("Принять с другого устройства", "Receive from another device"),
                                    subtitle = tr("QR-код для переноса подписок", "QR code to transfer subscriptions"),
                                    onClick = onOpenReceive,
                                    icon = AppIcons.Qr,
                                )
                            },
                            {
                                UserAgentInput(
                                    stored = settings.userAgent,
                                    onCommit = { state.saveSettings(state.settings.copy(userAgent = it)) },
                                )
                            },
                        ),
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
                                    checked = settings.fakeDns,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(fakeDns = it)) },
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
<<<<<<< HEAD
                    PingSettings(state)
                }
                SettingsPage.DEVICE -> {
                    SettingsGroup(
                        title = tr("Устройство", "Device"),
                        icon = AppIcons.Transfer,
                        rows = buildList<@Composable () -> Unit> {
                            add {
                                SegmentSwitch(
                                    title = tr("Отправлять HWID", "Send HWID"),
                                    subtitle = tr("Нужен провайдерам, которые считают устройства", "Needed by providers that count devices"),
                                    checked = settings.sendHwid,
                                    onCheckedChange = { state.saveSettings(state.settings.copy(sendHwid = it)) },
                                    icon = AppIcons.Shield,
                                )
                            }
                            if (settings.sendHwid) {
                                add {
                                    SegmentAction(
                                        title = tr("ID устройства", "Device ID"),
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
                                        title = tr("Новый ID", "New ID"),
                                        subtitle = tr("Для провайдера это новое устройство", "Your provider will see a new device"),
                                        onClick = { confirmNewHwid = true },
                                        icon = AppIcons.Refresh,
                                    )
                                }
                                add {
                                    SegmentAction(
                                        title = tr("Задать вручную", "Set by hand"),
                                        subtitle = tr("ID, который выдал провайдер", "The ID your provider issued"),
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
                    Surface(
                        shape = RoundedCornerShape(32.dp, 32.dp, 12.dp, 12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(20.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VeilMark(
                                56.dp,
                                background = MaterialTheme.colorScheme.primary,
                                foreground = MaterialTheme.colorScheme.onPrimary,
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Veil", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    tr("Версия ${state.updates.appVersion}", "Version ${state.updates.appVersion}"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    coreLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    SettingsGroup(
                        title = tr("Сведения", "Details"),
                        icon = AppIcons.Info,
                        rows = listOf(
                            { SegmentInfo(tr("Приложение", "App version"), state.updates.appVersion) },
                            { SegmentInfo(tr("Ядро", "Core"), coreLabel) },
                            { SegmentInfo(tr("Узлов / подписок", "Servers / subscriptions"), "${state.servers.size} / ${state.subscriptions.size}") },
                            { SegmentInfo(tr("Туннель", "Tunnel"), status.phase.label) },
                        ),
                    )
                    SettingsGroup(
                        title = tr("Обновления и код", "Updates & source"),
                        icon = AppIcons.Update,
                        rows = buildList<@Composable () -> Unit> {
                            if (dev.local.veil.AppVersion.SELF_UPDATE_ENABLED) {
                                add {
                                    SegmentAction(
                                        title = tr("Проверить обновления", "Check for updates"),
                                        subtitle = tr("Текущая версия ${state.updates.appVersion} · GitHub Releases", "Current version ${state.updates.appVersion} · GitHub Releases"),
                                        onClick = { state.updates.checkUpdates() },
                                        icon = AppIcons.Update,
                                    )
                                }
                            }
                            add {
                                SegmentAction(
                                    title = tr("Исходный код", "Source code"),
                                    subtitle = "The-Veil-Foundation/veil-android",
                                    onClick = { state.updates.openSource() },
                                    icon = AppIcons.Document,
                                )
                            }
                        },
                    )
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

    if (choosingChain) {
        AlertDialog(
            onDismissRequest = { choosingChain = false },
            title = { Text(tr("Входной сервер цепочки", "Chain entry server"), fontWeight = FontWeight.Black) },
            text = {
                Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    TextButton(onClick = {
                        state.saveSettings(state.settings.copy(chainServerId = null))
                        choosingChain = false
                    }) {
                        val mark = if (settings.chainServerId == null) "✓ " else ""
                        Text(mark + tr("Выключена (напрямую)", "Off (direct)"))
                    }
                    state.visibleServers.filter { it.isUsable && !it.isPlaceholder }.forEach { srv ->
                        TextButton(onClick = {
                            state.saveSettings(state.settings.copy(chainServerId = srv.id))
                            choosingChain = false
                        }) {
                            val mark = if (settings.chainServerId == srv.id) "✓ " else ""
                            Text("$mark${state.displayName(srv)} (${srv.proto.wire.uppercase()})")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choosingChain = false }) { Text(tr("Закрыть", "Close")) }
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

    if (showAbout) {
        val coreLabel = state.coreVersion?.takeIf { it.isNotBlank() }
            ?.let { if (it.startsWith("veil-core", ignoreCase = true)) it else "veil-core $it" }
            ?: tr("veil-core недоступно", "veil-core unavailable")
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("Veil", fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Версия ${state.updates.appVersion}", "Version ${state.updates.appVersion}"), style = MaterialTheme.typography.bodyMedium)
                    Text(coreLabel, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        tr("Узлов: ${state.servers.size} · подписок: ${state.subscriptions.size}", "Servers: ${state.servers.size} · subscriptions: ${state.subscriptions.size}"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        tr("Туннель: ${status.phase.label}", "Tunnel: ${status.phase.label}"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) { Text(tr("Закрыть", "Close")) }
            },
            dismissButton = {
                TextButton(onClick = { state.updates.openSource() }) { Text(tr("Исходный код", "Source code")) }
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
private fun UserAgentInput(stored: String, onCommit: (String) -> Unit) {
    var text by remember { mutableStateOf(dev.local.veil.core.effectiveUserAgent(stored)) }
    SegmentInput(
        value = text,
        onValueChange = { raw ->
            text = raw
            val trimmed = raw.trim()
            onCommit(if (trimmed == dev.local.veil.AppVersion.USER_AGENT) "" else trimmed)
        },
        label = tr("User-Agent подписки", "Subscription User-Agent"),
    )
}
