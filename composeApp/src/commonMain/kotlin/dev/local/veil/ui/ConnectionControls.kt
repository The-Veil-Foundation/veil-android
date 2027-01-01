package dev.local.veil.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ConnectionStyle
import dev.local.veil.core.ProxyConfig
import dev.local.veil.platform.VpnPhase
import dev.local.veil.platform.VpnStatus

internal fun connectionStyleLabel(style: ConnectionStyle): String = when (style) {
    ConnectionStyle.CARD -> tr("Карточка", "Card")
    ConnectionStyle.COMPACT -> tr("Компакт", "Compact")
    ConnectionStyle.BOTTOM_BAR -> tr("Снизу", "Bottom")
    ConnectionStyle.FLOATING -> tr("Кнопка", "Floating")
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickPingChip(
    pingMs: Int?,
    measured: Boolean,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDarkBackdrop: Boolean = false,
    elevated: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, 0.92f)

    val (targetBg, targetFg) = when {
        onDarkBackdrop -> when {
            loading -> Color(0x8C0B1020) to Color.White
            measured && pingMs == null -> scheme.errorContainer to scheme.onErrorContainer
            measured && pingMs != null && pingMs >= 300 -> scheme.tertiaryContainer to scheme.onTertiaryContainer
            else -> Color(0x8C0B1020) to Color.White
        }
        loading -> scheme.surfaceContainerHighest to scheme.primary
        measured && pingMs == null -> scheme.errorContainer to scheme.onErrorContainer
        measured && pingMs != null && pingMs >= 300 -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        measured && pingMs != null && pingMs < 120 -> scheme.secondaryContainer to scheme.onSecondaryContainer
        else -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
    }
    val bg by animateColorAsState(targetBg, MaterialTheme.motionScheme.fastEffectsSpec(), label = "qping-bg")
    val fg by animateColorAsState(targetFg, MaterialTheme.motionScheme.fastEffectsSpec(), label = "qping-fg")

    Surface(
        onClick = onClick,
        enabled = !loading,
        interactionSource = interaction,
        shape = CircleShape,
        color = bg,
        contentColor = fg,
        shadowElevation = if (elevated) 3.dp else 0.dp,
        modifier = modifier
            .defaultMinSize(minWidth = 34.dp, minHeight = 34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        AnimatedContent(
            targetState = Triple(loading, measured, pingMs),
            transitionSpec = {
                if (reduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), initialScale = 0.88f)) togetherWith
                        (fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = 0.88f))
                }
            },
            contentAlignment = Alignment.Center,
            label = "qping-content",
        ) { (isLoading, isMeasured, ms) ->
            when {
                isLoading -> Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ExpressiveLoader(diameter = 15.dp, color = fg)
                }
                !isMeasured -> Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        AppIcons.Stopwatch,
                        contentDescription = tr("Проверить пинг", "Test ping"),
                        tint = fg,
                        modifier = Modifier.size(16.dp),
                    )
                }
                ms == null -> Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        maxLines = 1,
                    )
                }
                else -> Box(
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tr("$ms мс", "$ms ms"),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = fg,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CompactConnectionCard(
    status: VpnStatus,
    server: ProxyConfig?,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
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
    val title = current?.name ?: status.serverName.ifBlank { tr("Сервер не выбран", "No server selected") }
    val seconds = rememberConnectedSeconds(connected, status.connectedSince, now, active)
    val badgeShape = rememberMorphShape(
        active = connected && !degraded,
        from = MaterialShapePresets.Circle,
        to = MaterialShapePresets.Cookie,
        turn = 0.25f,
    )

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(badgeShape)
                    .background(
                        when {
                            error -> scheme.errorContainer
                            connected -> scheme.secondaryContainer
                            working -> scheme.tertiaryContainer
                            else -> scheme.surfaceContainerHighest
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    when {
                        error -> AppIcons.Danger
                        connected -> AppIcons.ShieldCheck
                        status.isPaused -> AppIcons.Pause
                        working -> AppIcons.Clock
                        else -> AppIcons.ShieldOff
                    },
                    tint = when {
                        error -> scheme.onErrorContainer
                        connected -> scheme.onSecondaryContainer
                        working -> scheme.onTertiaryContainer
                        else -> scheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                ConnectionSubtitleRow(
                    status = status,
                    connected = connected,
                    working = working,
                    error = error,
                    checking = checkingServer != null,
                    seconds = seconds,
                )
            }

            if (onQuickPing != null && current != null) {
                QuickPingChip(
                    pingMs = quickPingMs,
                    measured = quickPingMeasured,
                    loading = quickPinging,
                    onClick = onQuickPing,
                )
            }

            ExpressivePowerButton(
                connected = connected,
                working = working,
                paused = status.isPaused,
                error = error,
                cancellable = status.reconnecting,
                contentDescription = toggleLabel(status),
                size = 54.dp,
                iconSize = 24.dp,
                onClick = onToggle,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BottomConnectionBar(
    status: VpnStatus,
    server: ProxyConfig?,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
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
    val title = current?.name ?: status.serverName.ifBlank { tr("Сервер не выбран", "No server selected") }
    val seconds = rememberConnectedSeconds(connected, status.connectedSince, now, active)
    val dotColor by animateColorAsState(
        targetValue = when {
            error -> scheme.error
            connected -> scheme.primary
            working -> scheme.tertiary
            else -> scheme.outline
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "bottom-dot",
    )

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerHigh,
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ConnectionSubtitleRow(
                    status = status,
                    connected = connected,
                    working = working,
                    error = error,
                    checking = checkingServer != null,
                    seconds = seconds,
                )
            }

            if (onQuickPing != null && current != null) {
                QuickPingChip(
                    pingMs = quickPingMs,
                    measured = quickPingMeasured,
                    loading = quickPinging,
                    onClick = onQuickPing,
                )
            }

            ExpressivePowerButton(
                connected = connected,
                working = working,
                paused = status.isPaused,
                error = error,
                cancellable = status.reconnecting,
                contentDescription = toggleLabel(status),
                size = 52.dp,
                iconSize = 24.dp,
                onClick = onToggle,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FloatingConnectionControl(
    status: VpnStatus,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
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
    val showStatusPill = connected || working || status.isPaused || error
    val seconds = rememberConnectedSeconds(connected, status.connectedSince, now, active)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnimatedVisibility(
            visible = showStatusPill,
            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                slideInHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 3 },
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                slideOutHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 3 },
        ) {
            Surface(
                shape = CircleShape,
                color = scheme.surfaceContainerHigh,
                shadowElevation = 3.dp,
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppIcon(
                        when {
                            error -> AppIcons.Danger
                            connected -> AppIcons.ShieldCheck
                            status.isPaused -> AppIcons.Pause
                            else -> AppIcons.Clock
                        },
                        tint = when {
                            error -> scheme.error
                            connected -> scheme.primary
                            else -> scheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp),
                    )
                    if (connected && !degraded && !LocalTvMode.current) {
                        Text(
                            text = formatDuration(seconds),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            maxLines = 1,
                        )
                        SpeedStat(
                            icon = AppIcons.Down,
                            speed = status.downlinkSpeed,
                            tint = scheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = phaseLabel(status, checkingServer != null),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (error) scheme.error else scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = onQuickPing != null && (connected || quickPinging),
            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                slideInHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 3 },
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                slideOutHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 3 },
        ) {
            if (onQuickPing != null) {
                QuickPingChip(
                    pingMs = quickPingMs,
                    measured = quickPingMeasured,
                    loading = quickPinging,
                    onClick = onQuickPing,
                    elevated = true,
                )
            }
        }

        ExpressivePowerButton(
            connected = connected,
            working = working,
            paused = status.isPaused,
            error = error,
            cancellable = status.reconnecting,
            contentDescription = toggleLabel(status),
            size = 64.dp,
            iconSize = 28.dp,
            shadowElevation = 6.dp,
            onClick = onToggle,
        )
    }
}

@Composable
private fun ConnectionSubtitleRow(
    status: VpnStatus,
    connected: Boolean,
    working: Boolean,
    error: Boolean,
    checking: Boolean,
    seconds: Int,
) {
    val scheme = MaterialTheme.colorScheme
    if (connected && !error && !LocalTvMode.current) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = formatDuration(seconds),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = scheme.primary,
                maxLines = 1,
            )
            SpeedStat(
                icon = AppIcons.Down,
                speed = status.downlinkSpeed,
                tint = scheme.onSurfaceVariant,
            )
            SpeedStat(
                icon = AppIcons.Up,
                speed = status.uplinkSpeed,
                tint = scheme.onSurfaceVariant,
            )
        }
    } else {
        Text(
            text = phaseLabel(status, checking),
            style = MaterialTheme.typography.labelMedium,
            color = when {
                error -> scheme.error
                connected -> scheme.primary
                working -> scheme.tertiary
                else -> scheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SpeedStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    speed: Long,
    tint: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        AppIcon(icon, tint = tint, modifier = Modifier.size(13.dp))
        Text(
            text = formatSpeed(speed.coerceAtLeast(0)),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = tint,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressivePowerButton(
    connected: Boolean,
    working: Boolean,
    paused: Boolean,
    error: Boolean,
    cancellable: Boolean,
    contentDescription: String,
    size: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
    shadowElevation: Dp = 0.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, 0.90f)

    val corner by animateDpAsState(
        targetValue = when {
            working -> size * 0.34f
            connected -> size * 0.31f
            else -> size / 2f
        },
        animationSpec = if (reduced) snap() else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "power-btn-corner",
    )
    val bg by animateColorAsState(
        targetValue = when {
            error -> scheme.error
            connected -> scheme.secondary
            else -> scheme.primary
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "power-btn-bg",
    )
    val fg by animateColorAsState(
        targetValue = when {
            error -> scheme.onError
            connected -> scheme.onSecondary
            else -> scheme.onPrimary
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "power-btn-fg",
    )
    val buttonShape = RoundedCornerShape(corner)

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        enabled = !working || cancellable,
        shape = buttonShape,
        color = bg,
        contentColor = fg,
        shadowElevation = shadowElevation,
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .tvFocusRing(buttonShape),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (working) {
                ExpressiveLoader(diameter = iconSize, color = fg)
            } else {
                AppIcon(
                    icon = if (paused) AppIcons.Play else AppIcons.Power,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}
