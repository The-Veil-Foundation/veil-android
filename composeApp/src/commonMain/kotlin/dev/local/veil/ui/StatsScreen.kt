package dev.local.veil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.CoreLiveStats
import dev.local.veil.core.DailyTraffic
import dev.local.veil.core.WeeklyStats
import dev.local.veil.platform.VpnPhase
import dev.local.veil.platform.VpnStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StatsScreen(
    state: VeilState,
    status: VpnStatus,
    onOpenLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var weekly by remember { mutableStateOf(state.cachedWeeklyStats) }
    var live by remember { mutableStateOf<CoreLiveStats?>(state.cachedLiveStats) }
    var selectedDayIndex by remember { mutableStateOf(6) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(state, status.phase) {
        while (isActive) {
            val (nextWeekly, nextLive) = withContext(Dispatchers.IO) {
                state.statsStore.syncFromCore() to state.statsStore.readLive()
            }
            weekly = nextWeekly
            live = nextLive
            state.updateCachedStats(nextWeekly, nextLive)
            delay(if (status.isConnected) 1500L else 4000L)
        }
    }

    val todayEpoch = remember(weekly) {
        val now = currentTimeMillis()
        WeeklyStats.localEpochDay(now, currentTimezoneOffsetMillis(now))
    }
    val days = remember(weekly, todayEpoch) { weekly.last7Days(todayEpoch) }
    val weekDown = remember(days) { days.sumOf { it.downBytes.coerceAtLeast(0L) } }
    val weekUp = remember(days) { days.sumOf { it.upBytes.coerceAtLeast(0L) } }
    val weekTotal = weekDown + weekUp
    val maxDayTotal = remember(days) { days.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L }
    val selectedDay = days.getOrElse(selectedDayIndex.coerceIn(0, days.lastIndex)) { days.last() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Hero Weekly Card + Traffic Down/Up connected tiles
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                shape = RoundedCornerShape(32.dp, 32.dp, 12.dp, 12.dp),
                color = scheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                tr("Эта неделя", "This week"),
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                formatBytes(weekTotal),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val reduced = LocalReduceMotion.current || LocalTvMode.current
                        val badgeOrbit = if (!reduced && status.isConnected) {
                            val spin = rememberInfiniteTransition(label = "stats-orbit")
                            val deg by spin.animateFloat(
                                initialValue = 0f,
                                targetValue = 360f,
                                animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing)),
                                label = "stats-orbit-deg",
                            )
                            deg
                        } else 0f
                        Box(
                            modifier = Modifier.size(54.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { rotationZ = badgeOrbit }
                                    .clip(CachedMaterialShapes.Cookie9Sided)
                                    .background(scheme.primaryContainer),
                            )
                            AppIcon(AppIcons.Stats, tint = scheme.onPrimaryContainer, modifier = Modifier.size(26.dp))
                        }
                    }

                    WeeklyBarChart(
                        days = days,
                        maxTotal = maxDayTotal,
                        selectedIndex = selectedDayIndex,
                        onSelect = { selectedDayIndex = it },
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                weekdayFull(WeeklyStats.dayOfWeekIndex(selectedDay.dayEpoch)),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "↓ ${formatBytes(selectedDay.downBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurface,
                            )
                            Text(
                                "↑ ${formatBytes(selectedDay.upBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TrafficStatTile(
                    title = tr("Скачано", "Download"),
                    weeklyValue = formatBytes(weekDown),
                    sessionSubtitle = if (status.isConnected) {
                        "${formatSpeed(status.downlinkSpeed)} · ${formatBytes(status.downlink)}"
                    } else {
                        tr("За 7 дней", "Last 7 days")
                    },
                    download = true,
                    modifier = Modifier.weight(1f),
                )
                TrafficStatTile(
                    title = tr("Отдано", "Upload"),
                    weeklyValue = formatBytes(weekUp),
                    sessionSubtitle = if (status.isConnected) {
                        "${formatSpeed(status.uplinkSpeed)} · ${formatBytes(status.uplink)}"
                    } else {
                        tr("За 7 дней", "Last 7 days")
                    },
                    download = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Packet Loss & Core Health Card
        PacketLossCard(
            state = state,
            status = status,
            live = live,
        )

        // Core Logs quick entry card
        SettingsGroup(
            title = tr("Логи ядра", "Core logs"),
            icon = AppIcons.Terminal,
            rows = listOf {
                SegmentAction(
                    title = tr("Открыть логи приложения и ядра", "Open app and core logs"),
                    subtitle = when (status.phase) {
                        VpnPhase.CONNECTED -> when {
                            status.noNetwork -> tr("Нет сети · ${status.serverName}", "No network · ${status.serverName}")
                            status.serverFailing -> tr("Сервер не отвечает · ${status.serverName}", "Server unreachable · ${status.serverName}")
                            else -> tr("Туннель активен · ${status.serverName}", "Tunnel active · ${status.serverName}")
                        }
                        VpnPhase.CONNECTING -> if (status.reconnecting) {
                            tr("Переподключение (${status.reconnectAttempt})…", "Reconnecting (${status.reconnectAttempt})…")
                        } else {
                            tr("Подключение…", "Connecting…")
                        }
                        VpnPhase.PAUSED -> tr("Туннель на паузе", "Tunnel paused")
                        VpnPhase.ERROR -> status.message ?: tr("Ошибка подключения", "Connection error")
                        VpnPhase.DISCONNECTED -> tr("Просмотр, фильтр и экспорт журнала", "Inspect, filter and share logs")
                    },
                    onClick = onOpenLogs,
                    icon = AppIcons.Note,
                )
            },
        )

        if (weekTotal > 0L) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(onClick = { confirmClear = true }) {
                    Text(
                        tr("Очистить статистику трафика", "Clear traffic statistics"),
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(tr("Сбросить статистику?", "Clear statistics?"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("История трафика за неделю будет удалена.", "Weekly traffic history will be cleared.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    state.statsStore.clearWeekly()
                    weekly = WeeklyStats()
                    state.updateCachedStats(weekly, live)
                }) {
                    Text(tr("Очистить", "Clear"), color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(tr("Отмена", "Cancel"))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WeeklyBarChart(
    days: List<DailyTraffic>,
    maxTotal: Long,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current || LocalTvMode.current

    Row(
        modifier = Modifier.fillMaxWidth().height(128.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.forEachIndexed { index, day ->
            val selected = index == selectedIndex
            val targetFraction = if (day.totalBytes <= 0L) 0.06f
            else (day.totalBytes.toFloat() / maxTotal.toFloat()).coerceIn(0.10f, 1f)
            val fraction by animateFloatAsState(
                targetValue = targetFraction,
                animationSpec = if (reduced) snap() else MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "bar-$index",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(index) }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(0.68f)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHighest.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(fraction)
                            .clip(CircleShape)
                            .background(
                                if (selected) scheme.primary
                                else if (day.totalBytes > 0L) scheme.primary.copy(alpha = 0.48f)
                                else scheme.outlineVariant.copy(alpha = 0.5f),
                            ),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    weekdayShort(WeeklyStats.dayOfWeekIndex(day.dayEpoch)),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) scheme.primary else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TrafficStatTile(
    title: String,
    weeklyValue: String,
    sessionSubtitle: String,
    download: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = if (download) RoundedCornerShape(12.dp, 12.dp, 12.dp, 32.dp)
    else RoundedCornerShape(12.dp, 12.dp, 32.dp, 12.dp)
    Surface(
        modifier = modifier,
        shape = shape,
        color = if (download) scheme.secondaryContainer else scheme.tertiaryContainer,
        contentColor = if (download) scheme.onSecondaryContainer else scheme.onTertiaryContainer,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppIcon(if (download) AppIcons.Down else AppIcons.Up, modifier = Modifier.size(16.dp))
                Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(
                weeklyValue,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                sessionSubtitle,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PacketLossCard(
    state: VeilState,
    status: VpnStatus,
    live: CoreLiveStats?,
) {
    val scheme = MaterialTheme.colorScheme
    val probe = state.packetLossResult
    val lossPercent = probe?.lossPercent ?: live?.proxyLossPercent ?: 0f
    val lossRounded = (lossPercent * 10f).roundToInt() / 10f
    val lossText = if (lossRounded == lossRounded.toInt().toFloat()) {
        "${lossRounded.toInt()}%"
    } else {
        "$lossRounded%"
    }
    val (pillBgTarget, pillFgTarget) = when {
        lossPercent >= 10f -> scheme.errorContainer to scheme.onErrorContainer
        lossPercent >= 2f -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        else -> scheme.secondaryContainer to scheme.onSecondaryContainer
    }
    val pillBg by animateColorAsState(pillBgTarget, MaterialTheme.motionScheme.fastEffectsSpec(), label = "loss-bg")
    val pillFg by animateColorAsState(pillFgTarget, MaterialTheme.motionScheme.fastEffectsSpec(), label = "loss-fg")

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = scheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AccentIcon(AppIcons.Bolt, Accent.TERTIARY, size = 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        tr("Потери пакетов", "Packet loss"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        when {
                            probe != null -> tr(
                                "Тест ${probe.serverName}: ${probe.received}/${probe.sent}" +
                                    (probe.avgPingMs?.let { " · $it мс" } ?: ""),
                                "Probe ${probe.serverName}: ${probe.received}/${probe.sent}" +
                                    (probe.avgPingMs?.let { " · $it ms" } ?: ""),
                            )
                            status.isConnected -> tr("Счётчики ядра в реальном времени", "Real-time core counters")
                            else -> tr("Подключитесь или запустите проверку", "Connect or run a quick loss probe")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(shape = CircleShape, color = pillBg, contentColor = pillFg) {
                    Text(
                        lossText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricChip(
                    label = tr("TUN потери", "TUN drops"),
                    value = (live?.tunDropped ?: 0L).toString(),
                    modifier = Modifier.weight(1f),
                )
                MetricChip(
                    label = tr("Ошибки", "Errors"),
                    value = (live?.totalErrors ?: 0L).toString(),
                    modifier = Modifier.weight(1f),
                )
                MetricChip(
                    label = tr("Соединения", "Active"),
                    value = ((live?.tcpActive ?: 0L) + (live?.udpActive ?: 0L)).toString(),
                    modifier = Modifier.weight(1f),
                )
            }

            FilledTonalButton(
                onClick = { state.runPacketLossProbe() },
                shapes = ButtonDefaults.shapes(),
                enabled = !state.probingPacketLoss && state.selected != null,
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.probingPacketLoss) {
                    ExpressiveLoader(diameter = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Проверяем потери (5 пакетов)…", "Probing packet loss (5 packets)…"))
                } else {
                    AppIcon(AppIcons.Stopwatch, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Проверить потери пакетов", "Test packet loss"))
                }
            }
        }
    }
}

@Composable
private fun MetricChip(label: String, value: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun weekdayShort(index: Int): String = when (index) {
    0 -> tr("Пн", "Mon")
    1 -> tr("Вт", "Tue")
    2 -> tr("Ср", "Wed")
    3 -> tr("Чт", "Thu")
    4 -> tr("Пт", "Fri")
    5 -> tr("Сб", "Sat")
    else -> tr("Вс", "Sun")
}

@Composable
private fun weekdayFull(index: Int): String = when (index) {
    0 -> tr("Понедельник", "Monday")
    1 -> tr("Вторник", "Tuesday")
    2 -> tr("Среда", "Wednesday")
    3 -> tr("Четверг", "Thursday")
    4 -> tr("Пятница", "Friday")
    5 -> tr("Суббота", "Saturday")
    else -> tr("Воскресенье", "Sunday")
}
