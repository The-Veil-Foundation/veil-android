package dev.local.veil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.local.veil.core.Subscription
import dev.local.veil.platform.VpnStatus
import kotlinx.coroutines.delay

internal const val MANUAL_SOURCE_KEY = "manual"

@Composable
fun SubscriptionsScreen(
    state: VeilState,
    status: VpnStatus,
    modifier: Modifier = Modifier,
    opened: String? = null,
    onOpen: (String?) -> Unit = {},
    onBackFromDetail: () -> Unit = { onOpen(null) },
    onAdd: () -> Unit = {},
    onOpenReceive: () -> Unit = {},
) {
    val home = "sources-home"
    PredictiveNavigation(
        page = opened ?: home,
        previous = if (opened != null) home else null,
        onBack = onBackFromDetail,
        modifier = modifier.fillMaxSize(),
    ) { key ->
        if (key == home) {
            SourcesList(
                state = state,
                modifier = Modifier.fillMaxSize(),
                onOpen = onOpen,
                onAdd = onAdd,
                onOpenReceive = onOpenReceive,
            )
        } else {
            SourceDetail(
                state = state,
                status = status,
                subscription = state.subscriptions.firstOrNull { it.url == key },
                modifier = Modifier.fillMaxSize(),
                onBack = onBackFromDetail,
                showHeader = false,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SourcesList(
    state: VeilState,
    modifier: Modifier,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onOpenReceive: () -> Unit,
) {
    val subscriptions = state.orderedSubscriptions
    val manualCount = state.servers.count { it.source == null }

    if (subscriptions.isEmpty() && manualCount == 0) {
        EmptyServers(state = state, onAdd = onAdd, onOpenReceive = onOpenReceive, modifier = modifier, tv = state.isTv)
        return
    }

    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val reduced = LocalReduceMotion.current || LocalTvMode.current

    var draggingUrl by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dragOrder by remember { mutableStateOf<List<String>>(emptyList()) }

    val subByUrl = remember(subscriptions) { subscriptions.associateBy { it.url } }
    val latestSubscriptions by rememberUpdatedState(subscriptions)
    val latestSubByUrl by rememberUpdatedState(subByUrl)

    val displayedSubscriptions = remember(subscriptions, draggingUrl, dragOrder) {
        if (draggingUrl != null && dragOrder.isNotEmpty()) {
            dragOrder.mapNotNull { subByUrl[it] }
        } else {
            subscriptions
        }
    }

    LaunchedEffect(draggingUrl) {
        val activeUrl = draggingUrl ?: return@LaunchedEffect
        val thresholdPx = 110f
        while (draggingUrl == activeUrl) {
            val layout = listState.layoutInfo
            val info = layout.visibleItemsInfo.firstOrNull { it.key == activeUrl }
            if (info != null) {
                val top = info.offset + dragOffsetY
                val bottom = top + info.size
                val viewportTop = layout.viewportStartOffset.toFloat()
                val viewportBottom = layout.viewportEndOffset.toFloat()
                val scrollStep = when {
                    top < viewportTop + thresholdPx -> -((viewportTop + thresholdPx - top) / thresholdPx * 18f)
                    bottom > viewportBottom - thresholdPx -> ((bottom - (viewportBottom - thresholdPx)) / thresholdPx * 18f)
                    else -> 0f
                }
                if (scrollStep != 0f) {
                    val consumed = listState.scrollBy(scrollStep)
                    if (consumed != 0f) {
                        dragOffsetY += consumed
                    }
                }
            }
            delay(16)
        }
    }

    data class Entry(val key: String, val subscription: Subscription?)
    val entries = displayedSubscriptions.map { Entry(it.url, it) } +
        if (manualCount > 0) listOf(Entry(MANUAL_SOURCE_KEY, null)) else emptyList()

    val pinnedIndices = remember(displayedSubscriptions) {
        displayedSubscriptions.indices.filter { displayedSubscriptions[it].pinned }
    }
    val unpinnedIndices = remember(displayedSubscriptions) {
        displayedSubscriptions.indices.filterNot { displayedSubscriptions[it].pinned }
    }

    RefreshableBox(
        enabled = !state.isTv && subscriptions.isNotEmpty() && draggingUrl == null,
        isRefreshing = state.busy,
        onRefresh = { state.refreshAll() },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "sources-summary") {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SourceTotal(subscriptions.size, tr("Подписки", "Subscriptions"), Modifier.weight(1f), true)
                    SourceTotal(state.servers.size, tr("Серверы", "Servers"), Modifier.weight(1f), false)
                }
                if (subscriptions.isNotEmpty()) {
                    ExpressiveActionButton(
                        onClick = { state.refreshAll() },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                    ) {
                        if (state.busy) ExpressiveLoader(diameter = 22.dp)
                        else AppIcon(AppIcons.Refresh, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.size(10.dp))
                        Text(tr("Обновить все", "Refresh all"), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            itemsIndexed(entries, key = { _, it -> it.key }) { index, entry ->
                val sub = entry.subscription
                val isDragging = draggingUrl == entry.key
                val bucket = if (sub != null) {
                    if (sub.pinned) pinnedIndices else unpinnedIndices
                } else emptyList()
                val posInBucket = if (sub != null) bucket.indexOf(index) else -1
                val canMoveUp = posInBucket > 0
                val canMoveDown = posInBucket >= 0 && posInBucket < bucket.lastIndex
                val canDrag = sub != null && bucket.size > 1 && !state.isTv

                val count = if (sub != null) state.servers.count { it.source == sub.url } else manualCount
                val groupCount = if (sub != null) state.settings.groups.count { it.source == sub.url } else 0
                val baseSubtitle = tr("Серверов: $count", if (count == 1) "1 server" else "$count servers")
                val subtitle = buildString {
                    append(baseSubtitle)
                    if (sub != null && sub.lastFormat.isNotBlank()) {
                        append(" · ").append(sub.lastFormat)
                    }
                    if (groupCount > 0) {
                        append(" · ").append(tr("групп: $groupCount", if (groupCount == 1) "1 group" else "$groupCount groups"))
                    }
                }

                val dragScale by animateFloatAsState(
                    targetValue = if (isDragging) 1.02f else 1f,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "drag-scale",
                )
                val dragElevation by animateDpAsState(
                    targetValue = if (isDragging) 8.dp else 0.dp,
                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "drag-elevation",
                )

                val itemModifier = Modifier
                    .then(if (isDragging || reduced) Modifier else Modifier.animateItem())
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer {
                        if (isDragging) {
                            translationY = dragOffsetY
                        }
                        scaleX = dragScale
                        scaleY = dragScale
                    }
                    .then(
                        if (!canDrag) Modifier else Modifier.pointerInput(entry.key) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dragOrder = latestSubscriptions.map { it.url }
                                    dragOffsetY = 0f
                                    draggingUrl = entry.key
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    val order = dragOrder
                                    val currentPos = order.indexOf(entry.key)
                                    if (currentPos < 0) return@detectDragGesturesAfterLongPress
                                    val visible = listState.layoutInfo.visibleItemsInfo
                                    val currentInfo = visible.firstOrNull { it.key == entry.key }
                                        ?: return@detectDragGesturesAfterLongPress
                                    val currentPinned = latestSubByUrl[entry.key]?.pinned == true
                                    val draggedCenter = currentInfo.offset + currentInfo.size / 2f + dragOffsetY

                                    if (dragAmount.y > 0f && currentPos + 1 < order.size) {
                                        val nextKey = order[currentPos + 1]
                                        if (latestSubByUrl[nextKey]?.pinned == currentPinned) {
                                            val nextInfo = visible.firstOrNull { it.key == nextKey }
                                            if (nextInfo != null && draggedCenter > nextInfo.offset + nextInfo.size / 2f) {
                                                val updated = order.toMutableList()
                                                updated[currentPos] = nextKey
                                                updated[currentPos + 1] = entry.key
                                                dragOrder = updated
                                                dragOffsetY -= (nextInfo.offset - currentInfo.offset)
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    } else if (dragAmount.y < 0f && currentPos - 1 >= 0) {
                                        val prevKey = order[currentPos - 1]
                                        if (latestSubByUrl[prevKey]?.pinned == currentPinned) {
                                            val prevInfo = visible.firstOrNull { it.key == prevKey }
                                            if (prevInfo != null && draggedCenter < prevInfo.offset + prevInfo.size / 2f) {
                                                val updated = order.toMutableList()
                                                updated[currentPos] = prevKey
                                                updated[currentPos - 1] = entry.key
                                                dragOrder = updated
                                                dragOffsetY += (currentInfo.offset - prevInfo.offset)
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val finalOrder = dragOrder
                                    draggingUrl = null
                                    dragOffsetY = 0f
                                    if (finalOrder.isNotEmpty()) {
                                        state.reorderSubscriptions(finalOrder)
                                    }
                                    dragOrder = emptyList()
                                },
                                onDragCancel = {
                                    val finalOrder = dragOrder
                                    draggingUrl = null
                                    dragOffsetY = 0f
                                    if (finalOrder.isNotEmpty()) {
                                        state.reorderSubscriptions(finalOrder)
                                    }
                                    dragOrder = emptyList()
                                },
                            )
                        },
                    )

                SourceRow(
                    subscription = sub,
                    first = isDragging || index == 0,
                    last = isDragging || index == entries.lastIndex,
                    dragging = isDragging,
                    elevation = dragElevation,
                    title = sub?.displayName ?: tr("Вручную", "Manual"),
                    subtitle = subtitle,
                    icon = if (sub == null) AppIcons.Box else AppIcons.Layers,
                    pinned = sub?.pinned == true,
                    hasSkipped = sub?.skipped?.isNotEmpty() == true,
                    canMoveUp = canMoveUp,
                    canMoveDown = canMoveDown,
                    onMoveUp = { if (sub != null) state.moveSubscription(sub.url, -1) },
                    onMoveDown = { if (sub != null) state.moveSubscription(sub.url, 1) },
                    onClick = { if (draggingUrl == null) onOpen(entry.key) },
                    modifier = itemModifier,
                )
            }
        }
    }
}

@Composable
private fun SourceTotal(count: Int, title: String, modifier: Modifier, leading: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        color = if (leading) scheme.primaryContainer else scheme.secondaryContainer,
        shape = if (leading) RoundedCornerShape(32.dp, 10.dp, 10.dp, 12.dp)
            else RoundedCornerShape(10.dp, 32.dp, 12.dp, 10.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(count.toString(), modifier = Modifier.weight(1f), style = MaterialTheme.typography.displaySmall)
                AppIcon(if (leading) AppIcons.Layers else AppIcons.Server, modifier = Modifier.size(26.dp))
            }
            Text(title, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SourceRow(
    subscription: Subscription?,
    first: Boolean,
    last: Boolean,
    dragging: Boolean,
    elevation: androidx.compose.ui.unit.Dp,
    title: String,
    subtitle: String,
    icon: ImageVector,
    pinned: Boolean,
    hasSkipped: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val top = if (first) 24.dp else 6.dp
    val bottom = if (last) 24.dp else 6.dp
    val bg by animateColorAsState(
        targetValue = if (dragging) scheme.surfaceContainerHigh else scheme.surfaceContainerLow,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "source-row-bg",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
        color = bg,
        shadowElevation = elevation,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 10.dp, top = 16.dp, bottom = 16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AccentIcon(icon, if (pinned) Accent.TERTIARY else Accent.PRIMARY, 48.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (pinned) {
                            AppIcon(AppIcons.Pin, modifier = Modifier.size(14.dp), tint = scheme.primary)
                        }
                        if (hasSkipped) {
                            AppIcon(AppIcons.Danger, modifier = Modifier.size(15.dp), tint = scheme.tertiary)
                        }
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (canMoveUp || canMoveDown) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onMoveUp,
                            enabled = canMoveUp,
                            modifier = Modifier.size(34.dp),
                        ) {
                            AppIcon(
                                AppIcons.Up,
                                contentDescription = tr("Выше", "Move up"),
                                modifier = Modifier.size(18.dp),
                                tint = scheme.onSurfaceVariant.copy(alpha = if (canMoveUp) 1f else 0.28f),
                            )
                        }
                        IconButton(
                            onClick = onMoveDown,
                            enabled = canMoveDown,
                            modifier = Modifier.size(34.dp),
                        ) {
                            AppIcon(
                                AppIcons.Down,
                                contentDescription = tr("Ниже", "Move down"),
                                modifier = Modifier.size(18.dp),
                                tint = scheme.onSurfaceVariant.copy(alpha = if (canMoveDown) 1f else 0.28f),
                            )
                        }
                    }
                }
                AppIcon(
                    AppIcons.ChevronRight,
                    modifier = Modifier.padding(end = 4.dp).size(20.dp),
                    tint = scheme.onSurfaceVariant,
                )
            }
            if (subscription != null) {
                val now = remember(subscription.lastFetched) { currentTimeMillis() }
                SubscriptionUsage(subscription, now, Modifier.padding(top = 12.dp, end = 6.dp))
            }
        }
    }
}
