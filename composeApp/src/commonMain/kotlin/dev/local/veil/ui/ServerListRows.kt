package dev.local.veil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ProxyConfig

internal data class ServerListGroup(
    val key: String,
    val title: String,
    val source: String?,
    val servers: List<ProxyConfig>,
    val subscription: dev.local.veil.core.Subscription? = null,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun GroupHeader(
    group: ServerListGroup,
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
internal fun ServerRow(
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
    selectionMode: Boolean = false,
    checked: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = pressScale(interaction, .98f)
    val highlighted = if (selectionMode) checked else selected

    val corner by animateDpAsState(
        targetValue = if (pressed) 16.dp else if (highlighted) 28.dp else 24.dp,
        animationSpec = if (LocalReduceMotion.current || LocalTvMode.current) androidx.compose.animation.core.snap()
            else spring(dampingRatio = 0.75f, stiffness = 700f),
        label = "row-corner",
    )
    val rowColor by animateColorAsState(
        if (highlighted) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = spring(dampingRatio = 1f, stiffness = 1600f),
        label = "row-bg",
    )
    val rowContent by animateColorAsState(
        if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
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
                    if (selectionMode) {
                        onClick()
                    } else {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                },
            ),
    ) {
        Row(
            Modifier.heightIn(min = 72.dp).padding(start = 14.dp, end = if (selectionMode) 14.dp else 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selectionMode) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = null,
                    )
                }
            } else Surface(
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
                    color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!narrow) PingPill(ms = ping, measured = measured, pinging = pinging)
            if (!selectionMode) Row(verticalAlignment = Alignment.CenterVertically) {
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
