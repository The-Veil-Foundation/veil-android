package dev.local.veil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.Subscription
import dev.local.veil.platform.VpnStatus

private const val MANUAL = "manual"

@Composable
fun SubscriptionsScreen(
    state: VeilState,
    status: VpnStatus,
    modifier: Modifier = Modifier,
    onAdd: () -> Unit = {},
    onOpenReceive: () -> Unit = {},
) {
    var opened by remember { mutableStateOf<String?>(null) }

    val home = "sources-home"
    PredictiveNavigation(
        page = opened ?: home,
        previous = if (opened != null) home else null,
        onBack = { opened = null },
        modifier = modifier.fillMaxSize(),
    ) { key ->
        if (key == home) {
            SourcesList(
                state = state,
                modifier = Modifier.fillMaxSize(),
                onOpen = { opened = it },
                onAdd = onAdd,
                onOpenReceive = onOpenReceive,
            )
        } else {
            SourceDetail(
                state = state,
                status = status,
                subscription = state.subscriptions.firstOrNull { it.url == key },
                modifier = Modifier.fillMaxSize(),
                onBack = { opened = null },
            )
        }
    }
}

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

    data class Entry(val key: String, val subscription: Subscription?)
    val entries = subscriptions.map { Entry(it.url, it) } +
        if (manualCount > 0) listOf(Entry(MANUAL, null)) else emptyList()

    RefreshableBox(
        enabled = !state.isTv && subscriptions.isNotEmpty(),
        isRefreshing = state.busy,
        onRefresh = { state.refreshAll() },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item {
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
                SourceRow(
                    subscription = sub,
                    first = index == 0,
                    last = index == entries.lastIndex,
                    title = sub?.displayName ?: tr("Вручную", "Manual"),
                    subtitle = subtitle,
                    icon = if (sub == null) AppIcons.Box else AppIcons.Layers,
                    pinned = sub?.pinned == true,
                    hasSkipped = sub?.skipped?.isNotEmpty() == true,
                    onClick = { onOpen(entry.key) },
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

@Composable
private fun SourceRow(
    subscription: Subscription?,
    first: Boolean,
    last: Boolean,
    title: String,
    subtitle: String,
    icon: ImageVector,
    pinned: Boolean,
    hasSkipped: Boolean,
    onClick: () -> Unit,
) {
    val top = if (first) 24.dp else 6.dp
    val bottom = if (last) 24.dp else 6.dp
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                            AppIcon(AppIcons.Pin, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        if (hasSkipped) {
                            AppIcon(AppIcons.Danger, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AppIcon(AppIcons.ChevronRight, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (subscription != null) {
                val now = remember(subscription.lastFetched) { currentTimeMillis() }
                SubscriptionUsage(subscription, now, Modifier.padding(top = 12.dp))
            }
        }
    }
}
