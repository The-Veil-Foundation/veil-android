package dev.local.veil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
    val isManual: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun GroupHeader(
    group: ServerListGroup,
    expanded: Boolean,
    pinging: Boolean,
    pingEnabled: Boolean,
    onToggle: () -> Unit,
    onPing: () -> Unit,
    onCancelPing: () -> Unit = {},
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    val chevron by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduced) androidx.compose.animation.core.snap()
            else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "chevron",
    )
    val subscription = group.subscription
    val scheme = MaterialTheme.colorScheme
    var showAll by remember(subscription?.url) { mutableStateOf(false) }
    val cardNow = remember(subscription?.lastFetched) { currentTimeMillis() }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = pressScale(interaction, 0.985f)
    val haptics = LocalHapticFeedback.current
    val bottom by animateDpAsState(
        targetValue = if (expanded) 8.dp else 28.dp,
        animationSpec = if (reduced) androidx.compose.animation.core.snap()
            else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "card-bottom",
    )
    val cardColor by animateColorAsState(
        targetValue = if (pressed) scheme.surfaceContainerHigh else scheme.surfaceContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "group-bg",
    )
    val cardShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = bottom, bottomEnd = bottom)
    Surface(
        shape = cardShape,
        color = cardColor,
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onToggle,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMore()
                },
            ),
    ) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = if (subscription != null) 14.dp else 6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccentIcon(AppIcons.Layers, Accent.SECONDARY, 42.dp)
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(
                        group.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatServerCount(group.servers.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (group.servers.count { !it.isPlaceholder } > 1) {
                    IconButton(
                        onClick = if (pinging) onCancelPing else onPing,
                        enabled = pinging || pingEnabled,
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        if (pinging) {
                            ExpressiveLoader(diameter = 18.dp)
                        } else {
                            AppIcon(AppIcons.Stopwatch, contentDescription = tr("Пинг группы", "Ping group"), modifier = Modifier.size(20.dp))
                        }
                    }
                }

                if (group.subscription != null || group.isManual) {
                    IconButton(onClick = onMore, shapes = IconButtonDefaults.shapes()) {
                        AppIcon(AppIcons.More, contentDescription = tr("Действия", "Actions"), modifier = Modifier.size(20.dp))
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        AppIcons.ChevronDown,
                        contentDescription = if (expanded) tr("Свернуть", "Collapse") else tr("Развернуть", "Expand"),
                        modifier = Modifier.size(20.dp).rotate(chevron),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }

            if (subscription != null) {
                if (subscription.description.isNotBlank()) {
                    ExpandableSubscriptionDescription(
                        description = subscription.description,
                        collapsedMaxLines = 1,
                        expanded = showAll,
                        onToggle = { showAll = !showAll },
                        modifier = Modifier.padding(end = 12.dp, top = 2.dp, bottom = 8.dp),
                    )
                }

                SubscriptionUsage(subscription, cardNow, Modifier.padding(end = 12.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpandableSubscriptionDescription(
    description: String,
    collapsedMaxLines: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    var canExpand by remember(description) { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bodyColor by animateColorAsState(
        targetValue = if (pressed) scheme.onSurfaceVariant.copy(alpha = 0.72f) else scheme.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "desc-body-fg",
    )
    val toggleColor by animateColorAsState(
        targetValue = if (pressed) scheme.primary.copy(alpha = 0.6f) else scheme.primary,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "desc-toggle-fg",
    )
    val clickable = canExpand || expanded
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (clickable && !reduced) {
                    Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec())
                } else {
                    Modifier
                },
            )
            .then(
                if (clickable) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = if (LocalTvMode.current) LocalIndication.current else null,
                        onClick = onToggle,
                    )
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = bodyColor,
            maxLines = if (expanded) Int.MAX_VALUE else collapsedMaxLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded) canExpand = result.hasVisualOverflow
            },
        )
        if (clickable) {
            Text(
                text = if (expanded) tr("Свернуть", "Show less") else tr("Показать полностью", "Show more"),
                style = MaterialTheme.typography.labelSmall,
                color = toggleColor,
            )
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
                else tr("${formatBytes(used)} (безлимит)", "${formatBytes(used)} (unlimited)"),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
                color = if (fraction >= .9f) scheme.error else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (sub.expireAt > 0) Text(
                formatRemaining(sub.expireAt, now),
                color = if (sub.expireAt - now / 1000 < 3 * 86400) scheme.error else scheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ServerRow(
    thumbnail: ImageBitmap?,
    countryFlag: String = "",
    first: Boolean,
    last: Boolean,
    server: ProxyConfig,
    selected: Boolean,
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
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = pressScale(interaction, .98f)
    val highlighted = if (selectionMode) checked else selected
    val reduced = LocalReduceMotion.current || LocalTvMode.current

    val corner by animateDpAsState(
        targetValue = if (pressed) 16.dp else if (highlighted) 28.dp else 26.dp,
        animationSpec = if (reduced) androidx.compose.animation.core.snap()
            else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "row-corner",
    )
    val rowColor by animateColorAsState(
        targetValue = if (highlighted) scheme.primaryContainer else scheme.surfaceContainerLow,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "row-bg",
    )
    val rowContent by animateColorAsState(
        targetValue = if (highlighted) scheme.onPrimaryContainer else scheme.onSurface,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "row-fg",
    )
    val haptics = LocalHapticFeedback.current
    val topRadius = if (first || pressed || highlighted) corner else 6.dp
    val bottomRadius = if (last || pressed || highlighted) corner else 6.dp
    val rowShape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )
    val avatarShape = rememberMorphShape(
        active = selected,
        from = MaterialShapePresets.SoftSquare,
        to = MaterialShapePresets.Cookie,
        turn = .25f,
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
            Modifier.heightIn(min = 72.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (selectionMode) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = null,
                    )
                }
            } else Surface(
                shape = avatarShape,
                color = when {
                    selected -> scheme.primary
                    countryFlag.isNotEmpty() && thumbnail == null && !server.isPlaceholder -> scheme.secondaryContainer
                    else -> scheme.surfaceContainerHigh
                },
                contentColor = when {
                    selected -> scheme.onPrimary
                    countryFlag.isNotEmpty() && thumbnail == null && !server.isPlaceholder -> scheme.onSecondaryContainer
                    else -> scheme.onSurfaceVariant
                },
            ) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    when {
                        selected -> AppIcon(
                            AppIcons.Check,
                            contentDescription = tr("Выбран", "Selected"),
                            modifier = Modifier.size(22.dp),
                        )
                        thumbnail != null && !server.isPlaceholder -> Image(
                            thumbnail,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.CenterEnd,
                        )
                        countryFlag.isNotEmpty() && !server.isPlaceholder -> Text(
                            text = countryFlag,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        else -> AppIcon(
                            if (server.isPlaceholder) AppIcons.Info else AppIcons.Global,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (server.isPlaceholder) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!server.isPlaceholder) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = server.proto.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (highlighted) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (server.balanced > 1) {
                            Surface(
                                shape = CircleShape,
                                color = if (highlighted) scheme.primary.copy(alpha = 0.16f) else scheme.surfaceContainerHigh,
                                contentColor = if (highlighted) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            ) {
                                Text(
                                    text = tr("авто (${server.balanced})", "auto (${server.balanced})"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (!server.isPlaceholder) {
                PingPill(ms = ping, measured = measured, pinging = pinging)
            }
        }
    }
}
