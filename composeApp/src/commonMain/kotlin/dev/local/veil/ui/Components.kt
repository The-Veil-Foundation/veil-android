package dev.local.veil.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ProxyConfig
import dev.local.veil.platform.VpnPhase
import dev.local.veil.platform.VpnStatus

@Composable
fun VeilMark(
    size: androidx.compose.ui.unit.Dp = 36.dp,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.primaryContainer,
    foreground: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    Canvas(modifier.size(size)) {
        drawCircle(color = background, radius = this.size.minDimension / 2f)
        val s = this.size.minDimension / 192f
        val offset = (this.size.minDimension - 132.5f * s) / 2f
        translate(left = offset, top = offset) {
            scale(
                scale = s,
                pivot = androidx.compose.ui.geometry.Offset.Zero,
            ) {
                drawPath(leftShieldPath(), foreground)
                drawPath(rightShieldPath(), foreground)
            }
        }
    }
}

private fun leftShieldPath(): androidx.compose.ui.graphics.Path =
    androidx.compose.ui.graphics.Path().apply {
        moveTo(71.55f, 14.575f)
        lineTo(21.2f, 31.8f)
        lineTo(21.2f, 64.925f)
        cubicTo(21.2f, 88.775f, 34.45f, 106f, 53f, 116.6f)
        lineTo(60.95f, 98.05f)
        cubicTo(47.7f, 90.1f, 39.75f, 79.5f, 39.75f, 63.6f)
        lineTo(39.75f, 45.05f)
        lineTo(64.925f, 35.775f)
        lineTo(71.55f, 14.575f)
        close()
    }

private fun rightShieldPath(): androidx.compose.ui.graphics.Path =
    androidx.compose.ui.graphics.Path().apply {
        moveTo(86.125f, 19.875f)
        lineTo(111.3f, 29.15f)
        lineTo(111.3f, 63.6f)
        cubicTo(111.3f, 87.45f, 98.05f, 106f, 70.225f, 120.575f)
        lineTo(78.175f, 94.075f)
        cubicTo(87.45f, 84.8f, 92.75f, 74.2f, 92.75f, 62.275f)
        lineTo(92.75f, 43.725f)
        lineTo(79.5f, 38.425f)
        lineTo(86.125f, 19.875f)
        close()
    }

@Composable
internal fun rememberConnectedSeconds(
    connected: Boolean,
    connectedSince: Long,
    nowOverride: Long,
    active: Boolean,
): Int {
    if (nowOverride > 0L) {
        return if (connectedSince > 0L) ((nowOverride - connectedSince) / 1000).coerceAtLeast(0).toInt() else 0
    }
    if (!connected || connectedSince <= 0L || LocalTvMode.current) return 0
    val reduceMotion = LocalReduceMotion.current
    var seconds by androidx.compose.runtime.remember(connectedSince) {
        androidx.compose.runtime.mutableStateOf(((currentTimeMillis() - connectedSince) / 1000).coerceAtLeast(0).toInt())
    }
    androidx.compose.runtime.LaunchedEffect(connectedSince, active, reduceMotion) {
        if (!active) return@LaunchedEffect
        while (true) {
            seconds = ((currentTimeMillis() - connectedSince) / 1000).coerceAtLeast(0).toInt()
            kotlinx.coroutines.delay(if (reduceMotion) 2000L else 1000L)
        }
    }
    return seconds
}

internal fun phaseLabel(status: VpnStatus, checking: Boolean): String = when {
    checking -> tr("Проверяем…", "Checking…")
    status.reconnecting -> tr("Переподключение (${status.reconnectAttempt})…", "Reconnecting (${status.reconnectAttempt})…")
    status.isConnected && status.noNetwork -> tr("Нет сети", "No network")
    status.isConnected && status.serverFailing -> tr("Сервер не отвечает", "Server unreachable")
    status.isConnected -> tr("Защищено", "Protected")
    status.isPaused && status.waitingForVpn -> tr("Ожидание другого VPN", "Waiting for other VPN")
    status.isPaused -> tr("Пауза", "Paused")
    status.phase == VpnPhase.CONNECTING -> tr("Подключаем…", "Connecting…")
    status.phase == VpnPhase.ERROR -> tr("Ошибка", "Error")
    else -> tr("Не защищено", "Unprotected")
}

internal fun toggleLabel(status: VpnStatus) = when {
    status.reconnecting -> tr("Отменить", "Cancel")
    status.isPaused -> tr("Возобновить", "Resume")
    status.isConnected -> tr("Отключить", "Disconnect")
    else -> tr("Подключить", "Connect")
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StatusCard(
    status: VpnStatus,
    server: ProxyConfig?,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    background: androidx.compose.ui.graphics.ImageBitmap? = null,
    countryFlag: String = "",
    checkingServer: ProxyConfig? = null,
    now: Long = 0L,
    active: Boolean = true,
    quickPingMs: Int? = null,
    quickPingMeasured: Boolean = false,
    quickPinging: Boolean = false,
    onQuickPing: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val working = checkingServer != null || status.isBusy
    val connected = status.isConnected && !working
    val degraded = status.isDegraded && !working
    val error = status.phase == VpnPhase.ERROR || degraded
    val current = checkingServer ?: server
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    val label = phaseLabel(status, checkingServer != null)
    val action = toggleLabel(status)
    val title = current?.name ?: status.serverName.ifBlank { tr("Сервер не выбран", "No server selected") }
    val shape by androidx.compose.animation.core.animateDpAsState(
        if (connected) 8.dp else 36.dp,
        if (reduced) androidx.compose.animation.core.snap() else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "connection corners",
    )
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(36.dp, 36.dp, shape, shape)),
        ) {
            val small = maxWidth < 336.dp
            Crossfade(
                targetState = background,
                modifier = Modifier.matchParentSize(),
                animationSpec = if (reduced) androidx.compose.animation.core.snap() else MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "server landscape",
            ) { image ->
                val art = if (image == null) Modifier.valley(scheme.primaryContainer, scheme.primary)
                    else Modifier.cover(image)
                Box(Modifier.fillMaxSize().then(art).background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        0f to Color(0xBE0B1020), .43f to Color(0x850B1020), 1f to Color(0x100B1020),
                    )
                ))
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = if (small) 162.dp else 184.dp)
                    .padding(start = if (small) 10.dp else 16.dp, end = if (small) 12.dp else 18.dp, top = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.weight(1f)
                        .then(
                            if (connected || working) Modifier
                            else Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onToggle),
                        )
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = when {
                                error -> scheme.errorContainer
                                connected -> scheme.secondaryContainer
                                else -> scheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppIcon(when {
                                    connected && !degraded -> AppIcons.ShieldCheck
                                    status.isPaused -> AppIcons.Pause
                                    working -> AppIcons.Clock
                                    else -> AppIcons.ShieldOff
                                }, modifier = Modifier.size(16.dp))
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (background == null && countryFlag.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CachedMaterialShapes.Cookie9Sided)
                                    .background(scheme.surfaceContainerHigh.copy(alpha = 0.9f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(countryFlag, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                        if (onQuickPing != null && current != null) {
                            QuickPingChip(
                                pingMs = quickPingMs,
                                measured = quickPingMeasured,
                                loading = quickPinging,
                                onDarkBackdrop = true,
                                onClick = onQuickPing,
                            )
                        }
                    }
                    Text(
                        title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = if (small || title.length > 14) MaterialTheme.typography.headlineSmall
                            else MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (connected && !LocalTvMode.current) {
                            val seconds = rememberConnectedSeconds(true, status.connectedSince, now, active)
                            AppIcon(AppIcons.Clock, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(
                                formatDuration(seconds),
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                            status.proxyEndpoint?.let { endpoint ->
                                Text(
                                    endpoint,
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Text(
                                if (working || connected) current?.proto?.displayName.orEmpty() else action,
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!working && !connected) AppIcon(AppIcons.ChevronRight, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                ConnectionSwitch(connected, working, status.isPaused, small, action, onToggle, cancellable = status.reconnecting)
            }
        }
        AnimatedVisibility(
            visible = connected,
            enter = if (reduced) EnterTransition.None else expandVertically(
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
            exit = if (reduced) ExitTransition.None else shrinkVertically(
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ConnectionMetric(true, status.downlinkSpeed)
                ConnectionMetric(false, status.uplinkSpeed)
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectionSwitch(
    connected: Boolean,
    busy: Boolean,
    paused: Boolean,
    small: Boolean,
    action: String,
    onClick: () -> Unit,
    cancellable: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale = pressScale(source, .86f)
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    val baseAngle by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (connected) 30f else 0f,
        animationSpec = if (reduced) androidx.compose.animation.core.snap()
        else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "power turn",
    )
    val orbitAngle = if (!reduced && busy) {
        val spin = rememberInfiniteTransition(label = "power-orbit")
        val value by spin.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing)),
            label = "power-orbit-deg",
        )
        value
    } else 0f

    val innerSize = if (small) 66.dp else 82.dp
    val innerCorner by animateDpAsState(
        targetValue = when {
            busy -> innerSize * 0.34f
            connected -> if (small) 20.dp else 24.dp
            else -> innerSize / 2f
        },
        animationSpec = if (reduced) androidx.compose.animation.core.snap()
        else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "power-corner",
    )
    val haloColor by animateColorAsState(
        targetValue = if (connected) scheme.secondaryContainer else scheme.primaryContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "power-halo",
    )
    val coreColor by animateColorAsState(
        targetValue = if (connected) scheme.secondary else scheme.primary,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "power-core",
    )
    val coreFg by animateColorAsState(
        targetValue = if (connected) scheme.onSecondary else scheme.onPrimary,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "power-fg",
    )
    val buttonShape = RoundedCornerShape(innerCorner)
    Box(
        Modifier.size(if (small) 90.dp else 110.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.matchParentSize()
                .graphicsLayer { rotationZ = baseAngle + orbitAngle }
                .background(haloColor, CachedMaterialShapes.Cookie12Sided),
        )
        Surface(
            onClick = onClick, interactionSource = source, enabled = !busy || cancellable,
            shape = buttonShape,
            color = coreColor,
            contentColor = coreFg,
            modifier = Modifier.size(innerSize).tvFocusRing(buttonShape),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (busy) ExpressiveLoader(diameter = 42.dp, color = coreFg)
                else AppIcon(if (paused) AppIcons.Play else AppIcons.Power,
                    contentDescription = action, modifier = Modifier.size(if (small) 36.dp else 44.dp))
            }
        }
    }
}

@Composable
private fun RowScope.ConnectionMetric(download: Boolean, speed: Long) {
    val scheme = MaterialTheme.colorScheme
    val shape = if (download) RoundedCornerShape(8.dp, 8.dp, 8.dp, 32.dp)
        else RoundedCornerShape(8.dp, 8.dp, 32.dp, 8.dp)
    Surface(
        modifier = Modifier.weight(1f),
        color = if (download) scheme.secondaryContainer else scheme.tertiaryContainer,
        shape = shape,
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                AppIcon(if (download) AppIcons.Down else AppIcons.Up, modifier = Modifier.size(16.dp))
                Text(if (download) tr("Загрузка", "Download") else tr("Отдача", "Upload"),
                    style = MaterialTheme.typography.labelMedium)
            }
            Text(formatSpeed(speed.coerceAtLeast(0)), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CompactStatusBar(
    status: VpnStatus,
    server: ProxyConfig?,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    checkingServer: ProxyConfig? = null,
    now: Long = 0L,
    active: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val busy = checkingServer != null || status.phase == VpnPhase.CONNECTING
    val connected = status.isConnected && !busy
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    val source = remember { MutableInteractionSource() }
    val scale = pressScale(source, 0.86f)
    val angle by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (connected) 30f else 0f,
        animationSpec = if (reduced) androidx.compose.animation.core.snap()
            else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "compact-power-turn",
    )
    val orbitAngle = if (!reduced && busy) {
        val spin = rememberInfiniteTransition(label = "compact-orbit")
        val value by spin.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(3000, easing = LinearEasing)),
            label = "compact-orbit-deg",
        )
        value
    } else 0f
    val innerCorner by animateDpAsState(
        targetValue = when {
            busy -> 12.dp
            connected -> 11.dp
            else -> 18.dp
        },
        animationSpec = if (reduced) androidx.compose.animation.core.snap()
            else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "compact-power-corner",
    )
    val outerColor by animateColorAsState(
        targetValue = when {
            status.phase == VpnPhase.ERROR -> scheme.errorContainer
            connected -> scheme.secondaryContainer
            else -> scheme.primaryContainer
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "compact-outer-color",
    )
    val innerColor by animateColorAsState(
        targetValue = when {
            status.phase == VpnPhase.ERROR -> scheme.error
            connected -> scheme.secondary
            else -> scheme.primary
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "compact-inner-color",
    )
    val innerContent by animateColorAsState(
        targetValue = when {
            status.phase == VpnPhase.ERROR -> scheme.onError
            connected -> scheme.onSecondary
            else -> scheme.onPrimary
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "compact-inner-fg",
    )

    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier
                .size(48.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { rotationZ = angle + orbitAngle }
                    .background(outerColor, CachedMaterialShapes.Cookie12Sided),
            )
            Surface(
                onClick = onToggle,
                interactionSource = source,
                enabled = !busy || status.reconnecting,
                shape = RoundedCornerShape(innerCorner),
                color = innerColor,
                contentColor = innerContent,
                modifier = Modifier.size(35.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (busy) ExpressiveLoader(diameter = 18.dp, color = innerContent)
                    else AppIcon(
                        if (status.isPaused) AppIcons.Play else AppIcons.Power,
                        contentDescription = toggleLabel(status),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                (checkingServer ?: server)?.name ?: status.serverName.ifBlank { "Veil" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val seconds = rememberConnectedSeconds(status.isConnected, status.connectedSince, now, active)
            val degraded = status.isDegraded && !busy
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                status.phase == VpnPhase.ERROR || degraded -> scheme.error
                                connected -> scheme.primary
                                busy -> scheme.tertiary
                                else -> scheme.outline
                            },
                        ),
                )
                val statusTone = when {
                    status.phase == VpnPhase.ERROR || degraded -> scheme.error
                    connected -> scheme.primary
                    else -> scheme.onSurfaceVariant
                }
                Text(
                    phaseLabel(status, checkingServer != null),
                    color = statusTone,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (status.isConnected && !LocalTvMode.current) {
                    Text(
                        formatDuration(seconds),
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PingPill(ms: Int?, measured: Boolean, pinging: Boolean) {
    val scheme = MaterialTheme.colorScheme
    if (!pinging && !measured) return
    val (bgTarget, fgTarget) = when {
        !measured -> Color.Transparent to scheme.onSurfaceVariant
        ms == null -> scheme.errorContainer to scheme.onErrorContainer
        ms >= 300 -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        ms < 120 -> Color.Transparent to scheme.secondary
        else -> Color.Transparent to scheme.onSurfaceVariant
    }

    val bg by animateColorAsState(bgTarget, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "ping-bg")
    val fg by animateColorAsState(fgTarget, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "ping-fg")
    Surface(shape = CircleShape, color = bg, contentColor = fg) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pinging && !measured) {
                ExpressiveLoader(diameter = 14.dp, color = fg)
            } else {
                val pingSlide = MaterialTheme.motionScheme.fastSpatialSpec<androidx.compose.ui.unit.IntOffset>()
                val pingFade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                AnimatedContent(
                    targetState = ms,
                    transitionSpec = {
                        (slideInVertically(pingSlide) { it } + fadeIn(pingFade)) togetherWith
                            (slideOutVertically(pingSlide) { -it } + fadeOut(pingFade))
                    },
                    label = "ping-value",
                ) { value ->
                    Text(
                        text = value?.let { tr("$it мс", "$it ms") } ?: "—",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

fun formatBytes(bytes: Long): String {
    val kb = 1024.0
    val mb = kb * 1024
    val gb = mb * 1024
    val tb = gb * 1024
    fun scaled(value: Double, unit: String): String {

        val text = if (value < 100) {
            val tenths = kotlin.math.round(value * 10).toLong()
            val separator = if (AppLocale.language == dev.local.veil.core.AppLanguage.EN) "." else ","
            if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}$separator${tenths % 10}"
        } else {
            kotlin.math.round(value).toLong().toString()
        }
        return "$text $unit"
    }
    return when {
        bytes < 1024 -> "$bytes " + tr("Б", "B")
        bytes < mb -> scaled(bytes / kb, tr("КБ", "KB"))
        bytes < gb -> scaled(bytes / mb, tr("МБ", "MB"))
        bytes < tb -> scaled(bytes / gb, tr("ГБ", "GB"))
        else -> scaled(bytes / tb, tr("ТБ", "TB"))
    }
}

fun ruPlural(n: Long, one: String, few: String, many: String): String {
    val mod100 = n % 100
    val mod10 = n % 10
    return when {
        mod100 in 11..14 -> many
        mod10 == 1L -> one
        mod10 in 2..4 -> few
        else -> many
    }
}

fun formatServerCount(count: Int): String = tr(
    "$count ${ruPlural(count.toLong(), "сервер", "сервера", "серверов")}",
    if (count == 1) "1 server" else "$count servers",
)

fun formatRemaining(epochSeconds: Long, now: Long = currentTimeMillis()): String {
    val seconds = epochSeconds - now / 1000
    if (seconds <= 0) return tr("истекла", "expired")
    val days = seconds / 86400
    if (days >= 1) return tr("осталось $days ${ruPlural(days, "день", "дня", "дней")}", if (days == 1L) "1 day left" else "$days days left")
    val hours = (seconds / 3600).coerceAtLeast(1)
    return tr("осталось $hours ч", "$hours h left")
}

fun formatSpeed(bytesPerSecond: Long): String {
    if (bytesPerSecond < 1024) return "$bytesPerSecond " + tr("Б/с", "B/s")
    if (bytesPerSecond < 100 * 1024) return "${bytesPerSecond / 1024} " + tr("КБ/с", "KB/s")
    val megabits = bytesPerSecond * 8.0 / 1_000_000.0
    val tenths = (megabits * 10).toInt()
    val separator = if (AppLocale.language == dev.local.veil.core.AppLanguage.EN) "." else ","
    return "${tenths / 10}$separator${tenths % 10} " + tr("Мбит/с", "Mbit/s")
}

fun formatDuration(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return listOf(h, m, s).joinToString(":") { it.toString().padStart(2, '0') }
}

fun formatDate(epochSeconds: Long): String {
    if (epochSeconds <= 0) return "—"
    val z = epochSeconds / 86400 + 719468
    val era = (if (z >= 0) z else z - 146096) / 146097
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val yearBase = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val day = doy - (153 * mp + 2) / 5 + 1
    val month = if (mp < 10) mp + 3 else mp - 9
    val year = if (month <= 2) yearBase + 1 else yearBase
    return "${day.toString().padStart(2, '0')}.${month.toString().padStart(2, '0')}.$year"
}

fun formatAgo(timestamp: Long, now: Long = currentTimeMillis()): String {
    if (timestamp <= 0) return tr("не обновлялась", "never updated")
    val minutes = (now - timestamp) / 60_000
    return when {
        minutes < 1 -> tr("только что", "just now")
        minutes < 60 -> tr("$minutes мин назад", "$minutes min ago")
        minutes < 1440 -> tr("${minutes / 60} ч назад", "${minutes / 60} h ago")
        else -> tr("${minutes / 1440} дн назад", "${minutes / 1440} d ago")
    }
}
