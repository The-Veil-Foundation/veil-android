package dev.local.veil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.local.veil.core.SOURCE_FILTER_ALL
import dev.local.veil.core.Subscription

internal data class SourceTabItem(
    val key: String,
    val label: String,
    val count: Int,
    val subscription: Subscription? = null,
    val isManual: Boolean = false,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SourceTabsBar(
    tabs: List<SourceTabItem>,
    activeKey: String,
    onSelect: (String) -> Unit,
    onLongPressTab: (SourceTabItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.size <= 2) return
    val scheme = MaterialTheme.colorScheme
    val rowState = rememberLazyListState()
    val showPickerMenu = tabs.size >= 4
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(activeKey, tabs.size) {
        val index = tabs.indexOfFirst { it.key == activeKey }
        if (index >= 0) {
            val visible = rowState.layoutInfo.visibleItemsInfo.any { it.index == index }
            if (!visible) rowState.animateScrollToItem(index)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LazyRow(
            state = rowState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = if (showPickerMenu) 8.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(tabs, key = { it.key }) { item ->
                SourceTabChip(
                    item = item,
                    selected = item.key == activeKey,
                    onClick = { onSelect(item.key) },
                    onLongClick = if (item.subscription != null || item.isManual) {
                        { onLongPressTab(item) }
                    } else null,
                )
            }
        }

        if (showPickerMenu) {
            Box(Modifier.padding(end = 12.dp)) {
                FilledTonalIconButton(
                    onClick = { menuExpanded = true },
                    shapes = IconButtonDefaults.shapes(
                        shape = CircleShape,
                        pressedShape = RoundedCornerShape(12.dp),
                    ),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = scheme.surfaceContainerHigh,
                        contentColor = scheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.size(38.dp),
                ) {
                    AppIcon(
                        AppIcons.ChevronDown,
                        contentDescription = tr("Выбрать источник", "Choose source"),
                        modifier = Modifier.size(20.dp),
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    offset = DpOffset(0.dp, 6.dp),
                    shape = RoundedCornerShape(24.dp),
                    containerColor = scheme.surfaceContainerHigh,
                    tonalElevation = 0.dp,
                    shadowElevation = 8.dp,
                ) {
                    val orderedMenuItems = remember(tabs) {
                        val allItem = tabs.firstOrNull { it.key == SOURCE_FILTER_ALL }
                        val rest = tabs.filterNot { it.key == SOURCE_FILTER_ALL }
                        listOfNotNull(allItem) + rest
                    }
                    Column(
                        modifier = Modifier
                            .widthIn(min = 210.dp, max = 280.dp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        orderedMenuItems.forEachIndexed { index, item ->
                            val isSelected = item.key == activeKey
                            val top = if (index == 0) 18.dp else 6.dp
                            val bottom = if (index == orderedMenuItems.lastIndex) 18.dp else 6.dp
                            Surface(
                                onClick = {
                                    menuExpanded = false
                                    onSelect(item.key)
                                },
                                shape = RoundedCornerShape(
                                    topStart = top,
                                    topEnd = top,
                                    bottomStart = bottom,
                                    bottomEnd = bottom,
                                ),
                                color = if (isSelected) scheme.primaryContainer else scheme.surfaceContainerHighest,
                                contentColor = if (isSelected) scheme.onPrimaryContainer else scheme.onSurface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = item.count.toString(),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                    )
                                    Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                                        if (isSelected) {
                                            AppIcon(AppIcons.Check, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SourceTabChip(
    item: SourceTabItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, 0.96f)
    val haptics = LocalHapticFeedback.current

    val corner by animateDpAsState(
        targetValue = if (selected) 13.dp else 19.dp,
        animationSpec = if (reduced) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "source-tab-corner",
    )
    val bg by animateColorAsState(
        targetValue = if (selected) scheme.primaryContainer else scheme.surfaceContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "source-tab-bg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "source-tab-fg",
    )
    val shape = RoundedCornerShape(corner)

    Surface(
        shape = shape,
        color = bg,
        contentColor = fg,
        modifier = Modifier
            .height(38.dp)
            .widthIn(max = 172.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .semantics {
                this.selected = selected
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick,
                onLongClick = onLongClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
            ),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SingleSourceBar(
    group: ServerListGroup,
    pinging: Boolean,
    pingEnabled: Boolean,
    pingProgress: Pair<Int, Int>,
    onPing: () -> Unit,
    onCancelPing: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val subscription = group.subscription
    val cardNow = remember(subscription?.lastFetched) { currentTimeMillis() }
    val hasMeta = subscription != null && (
        subscription.description.isNotBlank() ||
            subscription.totalBytes > 0 ||
            subscription.usedBytes > 0L ||
            subscription.expireAt > 0
        )
    var showAllDesc by remember(subscription?.url) { mutableStateOf(false) }
    val pingableCount = remember(group.servers) { group.servers.count { !it.isPlaceholder } }

    @Composable
    fun actionsRow(rowModifier: Modifier = Modifier) {
        Row(
            modifier = rowModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = formatServerCount(group.servers.size),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (pinging && pingProgress.second > 0) {
                Text(
                    text = "${pingProgress.first}/${pingProgress.second}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = scheme.primary,
                    modifier = Modifier.padding(end = 2.dp),
                )
            }
            if (pingableCount > 0) {
                IconButton(
                    onClick = if (pinging) onCancelPing else onPing,
                    enabled = pinging || pingEnabled,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(40.dp),
                ) {
                    if (pinging) {
                        ExpressiveLoader(diameter = 18.dp)
                    } else {
                        AppIcon(
                            AppIcons.Stopwatch,
                            contentDescription = tr("Пинг группы", "Ping group"),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            if (subscription != null || group.isManual) {
                IconButton(
                    onClick = onMore,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(40.dp),
                ) {
                    AppIcon(
                        AppIcons.More,
                        contentDescription = tr("Действия", "Actions"),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    if (hasMeta) {
        val sub = subscription!!
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainer,
            modifier = modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (sub.description.isNotBlank()) {
                    var canExpand by remember(sub.description) { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (canExpand || showAllDesc) Modifier.clickable { showAllDesc = !showAllDesc } else Modifier,
                            ),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = sub.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = if (showAllDesc) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { result ->
                                if (!showAllDesc) canExpand = result.hasVisualOverflow
                            },
                        )
                        if (canExpand || showAllDesc) {
                            Text(
                                text = if (showAllDesc) tr("Свернуть", "Show less") else tr("Показать полностью", "Show more"),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.primary,
                            )
                        }
                    }
                }
                SubscriptionUsage(sub, cardNow)
                actionsRow()
            }
        }
    } else {
        actionsRow(modifier.padding(horizontal = 4.dp, vertical = 2.dp))
    }
}
