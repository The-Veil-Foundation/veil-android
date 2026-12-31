package dev.local.veil.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.local.veil.platform.SharingMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SharingSettings(state: VeilState) {
    val sharing = state.sharing ?: return
    val status by sharing.status.collectAsState()
    var show by remember { mutableStateOf(false) }
    SettingsGroup(
        title = tr("Раздача интернета", "Internet sharing"),
        icon = AppIcons.Share,
        rows = listOf({
            SegmentAction(
                title = tr("Раздача через VPN", "Share VPN connection"),
                subtitle = when {
                    status.busy -> tr("Настройка…", "Setting up…")
                    status.active && status.mode == SharingMode.SHIZUKU -> tr("Shizuku включён", "Shizuku active")
                    status.active -> "${status.host}:${status.port}"
                    else -> tr("Выключено", "Off")
                },
                subtitleMonospace = status.active && status.mode != SharingMode.SHIZUKU,
                icon = AppIcons.Power,
                onClick = { show = true },
            )
        }),
    )
    if (show) {
        VeilBottomSheet(onDismiss = { show = false }) {
            SharingScreen(state, Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp))
        }
    }
}

@Composable
internal fun SharingScreen(
    state: VeilState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
) {
    val sharing = state.sharing ?: return
    val status by sharing.status.collectAsState()
    val shizuku by sharing.shizuku.collectAsState()
    val vpnConnected by sharing.vpnConnected.collectAsState()
    val clipboard = LocalClipboardManager.current
    var mode by remember { mutableStateOf(if (sharing.shizukuSupported) SharingMode.SHIZUKU else SharingMode.PROXY) }
    var details by remember { mutableStateOf(false) }
    var revealPassword by remember { mutableStateOf(false) }
    var addresses by remember { mutableStateOf(sharing.addresses()) }
    var address by remember { mutableStateOf(addresses.firstOrNull().orEmpty()) }
    val locked = status.active || status.busy
    val selectedMode = if (locked && status.mode != SharingMode.OFF) status.mode else mode
    val experimental = selectedMode == SharingMode.SHIZUKU
    val reduced = LocalReduceMotion.current || LocalTvMode.current

    LaunchedEffect(sharing) {
        while (isActive) {
            sharing.refreshShizuku()
            val currentAddresses = sharing.addresses()
            addresses = currentAddresses
            if (address !in currentAddresses) address = currentAddresses.firstOrNull().orEmpty()
            delay(3000)
        }
    }
    LaunchedEffect(status.active, status.password) { revealPassword = false }
    LaunchedEffect(status.mode) { if (status.mode != SharingMode.OFF) mode = status.mode }

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val scheme = MaterialTheme.colorScheme
        Surface(
            shape = RoundedCornerShape(32.dp, 32.dp, 12.dp, 12.dp),
            color = if (status.active) scheme.primaryContainer else scheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            when {
                                status.busy -> tr("Настройка…", "Setting up…")
                                status.active -> tr("Раздача включена", "Sharing is on")
                                else -> tr("Раздача выключена", "Sharing is off")
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            when {
                                status.message.isNotBlank() -> status.message
                                status.active -> tr("Устройства идут через VPN", "Devices route through VPN")
                                vpnConnected -> tr("Можно запускать", "Ready to start")
                                else -> tr("Сначала подключите VPN", "Connect VPN first")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (status.active) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        )
                    }
                    AccentIcon(AppIcons.Wifi, if (status.active) Accent.SECONDARY else Accent.PRIMARY, 60.dp)
                }
                if (status.busy) ExpressiveWavyProgress(Modifier.fillMaxWidth())
                ExpressiveActionButton(
                    onClick = {
                        when {
                            locked -> sharing.stop()
                            experimental -> sharing.startShizuku()
                            else -> sharing.startProxy(address)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    active = locked,
                    enabled = locked || (vpnConnected && if (experimental) {
                        sharing.shizukuSupported && shizuku.running && shizuku.authorized
                    } else address in addresses),
                ) {
                    AppIcon(if (locked) AppIcons.Close else AppIcons.Power)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (locked) tr("Остановить раздачу", "Stop sharing") else tr("Включить раздачу", "Start sharing"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        ConnectedChoices(
            count = 2,
            selected = if (experimental) 0 else 1,
            enabled = { !locked && (it == 1 || sharing.shizukuSupported) },
            onSelect = { mode = if (it == 0) SharingMode.SHIZUKU else SharingMode.PROXY },
        ) { i ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppIcon(if (i == 0) AppIcons.Bolt else AppIcons.Global, modifier = Modifier.size(18.dp))
                Text(if (i == 0) "Shizuku" else tr("Прокси", "Proxy"), style = MaterialTheme.typography.labelLarge)
            }
        }

        if (experimental) {
            SettingsGroup(
                title = "Shizuku",
                icon = AppIcons.Bolt,
                rows = buildList {
                    add {
                        SharingReadinessRow(
                            AppIcons.Power,
                            tr("Сервис", "Service"),
                            if (shizuku.running) {
                                if (shizuku.root) tr("Запущен (root)", "Running (root)")
                                else tr("Запущен (ADB)", "Running (ADB)")
                            } else {
                                tr("Не запущен", "Not running")
                            },
                            shizuku.running,
                        )
                    }
                    add {
                        SharingReadinessRow(
                            AppIcons.ShieldCheck,
                            tr("Доступ Veil", "Veil access"),
                            if (shizuku.authorized) tr("Разрешён", "Granted") else tr("Не разрешён", "Not granted"),
                            shizuku.authorized,
                        )
                    }
                    if (!shizuku.running || !shizuku.authorized) {
                        add {
                            SegmentAction(
                                title = tr("Обновить статус", "Refresh status"),
                                icon = AppIcons.Refresh,
                                onClick = sharing::refreshShizuku,
                            )
                        }
                    }
                    if (!shizuku.running) {
                        add {
                            SegmentAction(
                                title = tr("Открыть Shizuku", "Open Shizuku"),
                                subtitle = tr("Запустите через USB ADB, Wi-Fi отладку или root", "Start via USB ADB, wireless debugging or root"),
                                icon = AppIcons.Bolt,
                                enabled = !status.busy,
                                onClick = sharing::openShizuku,
                            )
                        }
                    } else if (!shizuku.authorized) {
                        add {
                            SegmentAction(
                                title = tr("Разрешить доступ Veil", "Grant Veil access"),
                                icon = AppIcons.ShieldCheck,
                                enabled = !status.busy,
                                onClick = sharing::authorizeShizuku,
                            )
                        }
                    }
                },
            )
            SharingNotice(
                tr("Экспериментальный режим", "Experimental mode"),
                tr("Android может кратковременно пустить трафик мимо VPN. При потере Shizuku выключите точку доступа вручную.",
                    "Android may briefly route traffic outside VPN. If Shizuku is lost, turn off the hotspot manually."),
            )
        } else {
            SettingsGroup(
                title = tr("Адрес телефона", "Phone address"),
                icon = AppIcons.Wifi,
                rows = buildList {
                    if (addresses.isEmpty()) {
                        add {
                            Text(
                                tr("Включите точку доступа, чтобы появился локальный адрес.", "Enable the hotspot to get a local address."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            )
                        }
                    } else {
                        addresses.forEach { candidate ->
                            add {
                                val chosen = address == candidate
                                Surface(
                                    onClick = { address = candidate },
                                    enabled = !locked,
                                    color = if (chosen) scheme.primaryContainer else scheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            candidate,
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                                            fontWeight = FontWeight.Medium,
                                            color = if (chosen) scheme.onPrimaryContainer else scheme.onSurface,
                                        )
                                        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                                            if (chosen) {
                                                AppIcon(AppIcons.Check, modifier = Modifier.size(20.dp), tint = scheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    add {
                        SegmentAction(
                            title = tr("Настройки точки доступа", "Hotspot settings"),
                            icon = AppIcons.Settings,
                            enabled = !status.busy,
                            onClick = sharing::openHotspotSettings,
                        )
                    }
                },
            )
            if (status.active && status.mode == SharingMode.PROXY) {
                SettingsGroup(
                    title = tr("Подключение устройств", "Connect your devices"),
                    icon = AppIcons.Global,
                    rows = listOf(
                        { SegmentInfo(tr("Протокол", "Protocol"), "HTTP / SOCKS5") },
                        { SegmentInfo(tr("Адрес", "Address"), "${status.host}:${status.port}", monospace = true) },
                        { SegmentInfo(tr("Логин", "Username"), status.username, monospace = true) },
                        {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    tr("Пароль", "Password"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    if (revealPassword) status.password else "••••••••",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                    fontWeight = FontWeight.SemiBold,
                                )
                                IconButton(onClick = { revealPassword = !revealPassword }) {
                                    AppIcon(
                                        if (revealPassword) AppIcons.EyeOff else AppIcons.Eye,
                                        contentDescription = if (revealPassword) tr("Скрыть пароль", "Hide password") else tr("Показать пароль", "Show password"),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        },
                        {
                            SegmentAction(
                                title = tr("Скопировать параметры", "Copy connection details"),
                                icon = AppIcons.Copy,
                                onClick = {
                                    clipboard.setText(AnnotatedString("HTTP / SOCKS5: ${status.host}:${status.port}\n${status.username}\n${status.password}"))
                                    state.showBulletin(tr("Параметры прокси скопированы", "Proxy details copied"))
                                },
                            )
                        },
                    ),
                )
            }
            SharingNotice(
                tr("Нужна настройка на устройствах", "Client setup required"),
                tr("Через VPN идут только приложения с поддержкой прокси. Остальные могут подключаться напрямую.",
                    "Only proxy-aware apps use VPN. Other apps may connect directly."),
                warning = false,
            )
        }

        Spacer(Modifier.height(4.dp))
        SegmentedGroup(
            rows = listOf {
                Column(if (reduced) Modifier else Modifier.animateContentSize()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = { details = !details },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        ) {
                            AppIcon(AppIcons.Info, modifier = Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                tr("Как это работает", "How it works"),
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            AppIcon(
                                if (details) AppIcons.ChevronUp else AppIcons.ChevronDown,
                                tint = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (details) {
                        Column(
                            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                if (experimental) tr(
                                    "Перед запуском выключите обычную точку доступа. Veil подготовит туннель и включит её сам. На подключённых устройствах прокси настраивать не нужно. Работа зависит от прошивки.",
                                    "Turn off the existing hotspot first. Veil prepares the tunnel and starts it for you. Connected devices need no proxy configuration. Support depends on the firmware.",
                                ) else tr(
                                    "Включите точку доступа Android и выберите её IP. На клиенте задайте HTTP или SOCKS5, порт, логин и пароль из карточки подключения.",
                                    "Enable the Android hotspot and select its IP. Enter HTTP or SOCKS5, port, username and password on the client.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                            Text(
                                tr("Раздача использует выбранный VPN-сервер и ваши правила маршрутизации. Отключение или смена сервера останавливает раздачу.",
                                    "Sharing uses the selected VPN server and routing rules. Disconnecting or switching servers stops sharing."),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun SharingReadinessRow(icon: ImageVector, title: String, value: String, ready: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(icon, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        AppIcon(
            if (ready) AppIcons.Check else AppIcons.Close,
            modifier = Modifier.size(16.dp),
            tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SharingNotice(title: String, text: String, warning: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (warning) scheme.errorContainer.copy(alpha = 0.28f) else scheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIcon(
                if (warning) AppIcons.Danger else AppIcons.Info,
                modifier = Modifier.size(20.dp),
                tint = if (warning) scheme.error else scheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(text, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}
