package dev.local.veil.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.ui.graphics.Color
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
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            tr("Эта неделя", "This week"),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            formatBytes(weekTotal),
                            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                AppIcon(AppIcons.Down, tint = scheme.onSurface, modifier = Modifier.size(14.dp))
                                Text(
                                    formatBytes(selectedDay.downBytes),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                AppIcon(AppIcons.Up, tint = scheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                Text(
                                    formatBytes(selectedDay.upBytes),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TrafficStatTile(
                    title = tr("Скачано", "Download"),
                    weeklyValue = formatBytes(weekDown),
                    sessionSpeed = if (status.isConnected) formatSpeed(status.downlinkSpeed) else null,
                    sessionTotal = if (status.isConnected) formatBytes(status.downlink) else null,
                    download = true,
                    modifier = Modifier.weight(1f),
                )
                TrafficStatTile(
                    title = tr("Отдано", "Upload"),
                    weeklyValue = formatBytes(weekUp),
                    sessionSpeed = if (status.isConnected) formatSpeed(status.uplinkSpeed) else null,
                    sessionTotal = if (status.isConnected) formatBytes(status.uplink) else null,
                    download = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // IP Info & Service Availability
        IpAndServicesCard(
            state = state,
            status = status,
        )

        // Packet Loss & Core Health Card
        PacketLossCard(
            state = state,
            status = status,
            live = live,
        )

        // Logs quick entry
        SegmentedGroup(
            rows = listOf {
                SegmentAction(
                    title = tr("Логи", "Logs"),
                    subtitle = status.message?.takeIf { status.phase == VpnPhase.ERROR && it.isNotBlank() },
                    onClick = onOpenLogs,
                    icon = AppIcons.Terminal,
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
                    fontWeight = FontWeight.Medium,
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
    sessionSpeed: String?,
    sessionTotal: String?,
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
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (sessionSpeed != null && sessionTotal != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        sessionSpeed,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        sessionTotal,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = (if (download) scheme.onSecondaryContainer else scheme.onTertiaryContainer).copy(alpha = 0.72f),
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
private fun PacketLossCard(
    state: VeilState,
    status: VpnStatus,
    live: CoreLiveStats?,
) {
    val scheme = MaterialTheme.colorScheme
    val probe = state.packetLossResult
    val showLive = status.isConnected && live != null
    val measured = probe != null || showLive
    val lossPercent = probe?.lossPercent ?: if (showLive) live.proxyLossPercent else 0f
    val lossRounded = (lossPercent * 10f).roundToInt() / 10f
    val lossText = if (lossRounded == lossRounded.toInt().toFloat()) {
        "${lossRounded.toInt()}%"
    } else {
        "$lossRounded%"
    }
    val (pillBgTarget, pillFgTarget) = when {
        lossPercent >= 10f -> scheme.errorContainer to scheme.onErrorContainer
        lossPercent >= 2f -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        else -> Color.Transparent to scheme.secondary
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
                    if (probe != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${probe.serverName}: ${probe.received}/${probe.sent}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            probe.avgPingMs?.let { avg ->
                                Text(
                                    tr("$avg мс", "$avg ms"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                if (measured) {
                    Surface(shape = CircleShape, color = pillBg, contentColor = pillFg) {
                        Text(
                            lossText,
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showLive) {
                val stats = live ?: return@AnimatedVisibility
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricChip(
                        label = tr("Потеряно", "Dropped"),
                        value = stats.tunDropped.toString(),
                        modifier = Modifier.weight(1f),
                    )
                    MetricChip(
                        label = tr("Ошибки", "Errors"),
                        value = stats.totalErrors.toString(),
                        modifier = Modifier.weight(1f),
                    )
                    MetricChip(
                        label = tr("Соединения", "Active"),
                        value = (stats.tcpActive + stats.udpActive).toString(),
                        modifier = Modifier.weight(1f),
                    )
                }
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
                    Text(tr("Проверка…", "Testing…"))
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
