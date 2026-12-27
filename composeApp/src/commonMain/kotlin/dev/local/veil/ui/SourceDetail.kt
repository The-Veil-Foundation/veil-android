package dev.local.veil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.Subscription
import dev.local.veil.platform.VpnStatus

@Composable
internal fun SourceDetail(
    state: VeilState,
    status: VpnStatus,
    subscription: Subscription?,
    modifier: Modifier,
    onBack: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var confirmRemove by remember { mutableStateOf(false) }
    var sheetServer by remember { mutableStateOf<ProxyConfig?>(null) }
    val source = subscription?.url
    val nodes = state.servers.filter { it.source == source }
    val title = subscription?.displayName ?: tr("Вручную", "Manual")

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(onClick = onBack, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                AppIcon(AppIcons.ArrowLeft, contentDescription = tr("Назад", "Back"), modifier = Modifier.padding(12.dp))
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (subscription != null) item(key = "actions") {
                SegmentedGroup(
                    rows = buildList<@Composable () -> Unit> {
                        add {
                            SegmentAction(
                                title = if (state.busy) tr("Обновляем…", "Refreshing…") else tr("Обновить сейчас", "Refresh now"),
                                icon = AppIcons.Refresh,
                                enabled = !state.busy,
                                onClick = { state.refreshSubscription(subscription) },
                            )
                        }
                        add {
                            SegmentAction(
                                title = if (subscription.pinned) tr("Открепить", "Unpin") else tr("Закрепить", "Pin"),
                                icon = AppIcons.Pin,
                                onClick = { state.updateSubscription(subscription.url) { it.copy(pinned = !it.pinned) } },
                            )
                        }
                        add {
                            SegmentSwitch(
                                title = tr("Отправлять HWID", "Send device ID (HWID)"),
                                subtitle = tr(
                                    "HWID, модель устройства и версия ОС при обновлении",
                                    "Identifies this device to providers that require it.",
                                ),
                                checked = subscription.sendHwid ?: state.settings.sendHwid,
                                onCheckedChange = { enabled ->
                                    state.updateSubscription(subscription.url) { it.copy(sendHwid = enabled) }
                                },
                                icon = AppIcons.Shield,
                            )
                        }
                        add {
                            SegmentAction(
                                title = tr("Скопировать ссылку подписки", "Copy subscription link"),
                                icon = AppIcons.Copy,
                                onClick = {
                                    clipboard.setText(AnnotatedString(subscription.url))
                                    state.showBulletin(tr("Ссылка скопирована", "Link copied"), BulletinKind.SUCCESS)
                                },
                            )
                        }
                    },
                )
            }

            if (subscription != null && state.subscriptions.size > 1 && !subscription.pinned) {
                item(key = "order-title") { SectionLabel(tr("Порядок", "Order")) }
                item(key = "order") {
                    val index = state.subscriptions.indexOfFirst { it.url == subscription.url }
                    SegmentedGroup(
                        rows = listOf(
                            {
                                SegmentAction(
                                    title = tr("Выше", "Move up"),
                                    icon = AppIcons.Up,
                                    enabled = index > 0,
                                    onClick = { state.moveSubscription(subscription.url, -1) },
                                )
                            },
                            {
                                SegmentAction(
                                    title = tr("Ниже", "Move down"),
                                    icon = AppIcons.Down,
                                    enabled = index >= 0 && index < state.subscriptions.lastIndex,
                                    onClick = { state.moveSubscription(subscription.url, 1) },
                                )
                            },
                        ),
                    )
                }
            }

            item(key = "info-title") { SectionLabel(tr("Сведения", "Details")) }
            item(key = "info") {
                SegmentedGroup(
                    rows = buildList<@Composable () -> Unit> {
                        if (subscription != null) {
                            add { SegmentInfo(tr("Адрес", "Address"), maskUrl(subscription.url)) }
                        }
                        add { SegmentInfo(tr("Серверы", "Servers"), nodes.size.toString()) }
                        if (subscription != null) {
                            if (subscription.lastFormat.isNotBlank()) {
                                add { SegmentInfo(tr("Формат", "Format"), subscription.lastFormat) }
                            }
                            if (subscription.lastFetched > 0) {
                                add { SegmentInfo(tr("Обновлён", "Last updated"), formatAgo(subscription.lastFetched)) }
                            }
                            if (subscription.expireAt > 0) {
                                add { SegmentInfo(tr("Истекает", "Expires"), formatDate(subscription.expireAt)) }
                            }
                            if (subscription.usedBytes > 0 || subscription.totalBytes > 0) {
                                val used = formatBytes(subscription.usedBytes.coerceAtLeast(0))
                                add {
                                    SegmentInfo(
                                        tr("Трафик", "Traffic"),
                                        if (subscription.totalBytes > 0) "$used / ${formatBytes(subscription.totalBytes)}" else used,
                                    )
                                }
                            }
                        }
                    },
                )
            }

            if (subscription != null && subscription.skipped.isNotEmpty()) {
                item(key = "skipped") { SkippedCard(subscription.skipped) }
            }

            if (subscription != null) {
                item(key = "note") {
                    Text(
                        tr(
                            "Серверы подписки принадлежат панели. Имя, теги и закрепление — ваши и переживут обновление; чтобы изменить сам узел, продублируйте его во «Вручную».",
                            "A subscription's servers are the panel's. Rename them, tag them, pin them — that is yours and survives a refresh — but to change what one connects to, duplicate it into Manual.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp),
                    )
                }
            }

            item(key = "servers-title") { SectionLabel(tr("Серверы", "Servers")) }
            if (nodes.isEmpty()) {
                item(key = "no-nodes") {
                    Text(
                        tr("В этом источнике нет серверов.", "This source has no servers in it."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            } else {
                item(key = "nodes") {
                    SegmentedGroup(
                        rows = nodes.map { node ->
                            {
                                SourceNodeRow(
                                    node = node,
                                    name = state.displayName(node),
                                    hidden = state.annotationFor(node.id).hidden,
                                    onClick = { sheetServer = node },
                                )
                            }
                        },
                    )
                }
            }

            if (subscription != null || nodes.isNotEmpty()) {
                item(key = "delete") {
                    androidx.compose.material3.FilledTonalButton(
                        onClick = { confirmRemove = true },
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(52.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        AppIcon(AppIcons.Trash, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            if (subscription != null) tr("Удалить", "Remove") else tr("Удалить все вручную", "Delete all manual"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }

    sheetServer?.let { server ->
        ServerActionsSheet(state = state, status = status, server = server, onDismiss = { sheetServer = null })
    }

    if (confirmRemove && (subscription != null || nodes.isNotEmpty())) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = {
                Text(
                    if (subscription != null) tr("Удалить источник?", "Remove source?")
                    else tr("Удалить все вручную?", "Delete all manual?"),
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = { Text(tr("Серверов уйдёт: ${nodes.size}. Это нельзя отменить.", "${nodes.size} servers will be removed. This cannot be undone.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    if (subscription != null) {
                        state.removeSubscription(subscription)
                    } else {
                        state.removeServers(nodes.map { it.id }.toSet())
                    }
                    onBack()
                }) { Text(tr("Удалить", "Remove"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text(tr("Отмена", "Cancel")) } },
        )
    }
}

@Composable
private fun SkippedCard(skipped: List<String>) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppIcon(AppIcons.Danger, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                Text(
                    tr("Не всё из источника удалось использовать", "Not everything in this source could be used"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            skipped.groupingBy { it }.eachCount().entries.forEach { (label, count) ->
                Text(
                    "· $label × $count",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            Text(
                tr(
                    "Эти записи отброшены при чтении источника. Если сервера нет в списке, причина указана здесь.",
                    "These entries were dropped while reading the source. A server that is missing from the list is listed here with the reason.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun SourceNodeRow(node: ProxyConfig, name: String, hidden: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).alpha(if (hidden) 0.55f else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (node.isUsable) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    node.proto.wire.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (node.isUsable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    node.endpoint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (hidden) {
                AppIcon(AppIcons.EyeOff, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 6.dp),
    )
}

private fun maskUrl(url: String): String {
    val tail = url.takeLast(4)
    return "${url.substringAfter("://").substringBefore('/')}/…$tail"
}
