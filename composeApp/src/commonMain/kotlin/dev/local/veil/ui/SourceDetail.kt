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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.GroupKind
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.Subscription
import dev.local.veil.core.SubscriptionRequestProfile

@Composable
internal fun SourceDetailHeaderActions(
    state: VeilState,
    subscription: Subscription?,
) {
    val source = subscription?.url
    val nodes = state.servers.filter { it.source == source }
    val pingableNodes = remember(nodes) { nodes.filterNot { it.isPlaceholder } }
    val sourcePinging = pingableNodes.any { it.id in state.ping.pingingIds }
    val refreshing = subscription != null && state.isSubscriptionRefreshing(subscription.url)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(end = 8.dp),
    ) {
        if (pingableNodes.isNotEmpty()) {
            FilledTonalIconButton(
                onClick = { if (sourcePinging) state.ping.cancelPing() else state.ping.pingSource(source) },
                enabled = sourcePinging || !state.ping.pinging,
                modifier = Modifier.size(40.dp),
            ) {
                if (sourcePinging) {
                    ExpressiveLoader(diameter = 18.dp)
                } else {
                    AppIcon(
                        AppIcons.Stopwatch,
                        contentDescription = tr("Проверить пинг", "Test ping"),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        if (subscription != null) {
            FilledTonalIconButton(
                onClick = { state.refreshSubscription(subscription) },
                enabled = !refreshing,
                modifier = Modifier.size(40.dp),
            ) {
                if (refreshing) {
                    ExpressiveLoader(diameter = 18.dp)
                } else {
                    AppIcon(
                        AppIcons.Refresh,
                        contentDescription = tr("Обновить сейчас", "Refresh now"),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SourceDetail(
    state: VeilState,
    subscription: Subscription?,
    modifier: Modifier,
    onBack: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var confirmRemove by remember { mutableStateOf(false) }
    var inspectingServer by remember { mutableStateOf<ProxyConfig?>(null) }
    var sheetServer by remember { mutableStateOf<ProxyConfig?>(null) }
    val source = subscription?.url
    val nodes = state.servers.filter { it.source == source }
    val declaredGroups = remember(state.settings.groups, source) {
        if (source == null) emptyList() else state.settings.groups.filter { it.source == source }
    }
    var customAgentDraft by remember(subscription?.url, subscription?.userAgent) {
        mutableStateOf(subscription?.userAgent.orEmpty())
    }

    val detailRows = buildList<@Composable () -> Unit> {
        if (subscription != null) {
            add { SegmentInfo(tr("Адрес", "Address"), maskUrl(subscription.url)) }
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
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (detailRows.isNotEmpty()) {
            item(key = "info-title") { SourceSectionLabel(tr("Сведения", "Details")) }
            item(key = "info") { SegmentedGroup(rows = detailRows) }
        }

        if (subscription != null && subscription.description.isNotBlank()) {
            item(key = "announce") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Text(
                        subscription.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }

        if (subscription != null && subscription.skipped.isNotEmpty()) {
            item(key = "skipped") { SkippedCard(subscription.skipped) }
        }

        if (declaredGroups.isNotEmpty()) {
            item(key = "panel-groups-title") { SourceSectionLabel(tr("Группы подписки", "Subscription groups")) }
            item(key = "panel-groups") {
                SegmentedGroup(
                    rows = declaredGroups.map { group ->
                        {
                            val kindText = if (group.kind == GroupKind.URLTEST) {
                                tr("Самый быстрый", "Fastest")
                            } else {
                                tr("Вручную", "Manual")
                            }
                            val memberCount = group.members(state.servers, state.settings.annotations).size
                            SegmentInfo(group.name, "$kindText ($memberCount)")
                        }
                    },
                )
            }
        }

        if (subscription != null) {
            item(key = "controls-title") { SourceSectionLabel(tr("Параметры источника", "Source settings")) }
            item(key = "controls") {
                SegmentedGroup(
                    rows = buildList<@Composable () -> Unit> {
                        if (nodes.isNotEmpty()) {
                            add {
                                SegmentAction(
                                    title = tr("Создать автогруппу", "Create fastest group"),
                                    icon = AppIcons.Bolt,
                                    onClick = { state.createAutoGroupForSource(subscription, nodes) },
                                )
                            }
                        }
                        add {
                            SegmentSwitch(
                                title = tr("Автообновление", "Auto-update"),
                                checked = subscription.autoUpdate,
                                onCheckedChange = { enabled ->
                                    state.updateSubscription(subscription.url) { it.copy(autoUpdate = enabled) }
                                },
                                icon = AppIcons.Refresh,
                            )
                        }
                        add {
                            SegmentChoice(
                                title = tr("Отправлять ID устройства (HWID)", "Send device ID (HWID)"),
                                options = listOf(
                                    SegmentOption(tr("По умолч.", "Default"), subscription.sendHwid == null) {
                                        state.updateSubscription(subscription.url) { it.copy(sendHwid = null) }
                                    },
                                    SegmentOption(tr("Вкл", "On"), subscription.sendHwid == true) {
                                        state.updateSubscription(subscription.url) { it.copy(sendHwid = true) }
                                    },
                                    SegmentOption(tr("Выкл", "Off"), subscription.sendHwid == false) {
                                        state.updateSubscription(subscription.url) { it.copy(sendHwid = false) }
                                    },
                                ),
                                icon = AppIcons.Shield,
                            )
                        }
                        add {
                            val currentProfile = subscription.requestAs
                            Column {
                                SegmentChoice(
                                    title = tr("Формат запроса", "Request format"),
                                    options = listOf(
                                        SegmentOption(tr("Авто", "Auto"), currentProfile == SubscriptionRequestProfile.AUTOMATIC) {
                                            val updated = subscription.copy(
                                                requestAs = SubscriptionRequestProfile.AUTOMATIC,
                                                userAgent = "",
                                            )
                                            state.updateSubscription(subscription.url) { updated }
                                            state.refreshSubscription(updated)
                                        },
                                        SegmentOption("Xray", currentProfile == SubscriptionRequestProfile.XRAY_JSON) {
                                            val updated = subscription.copy(requestAs = SubscriptionRequestProfile.XRAY_JSON)
                                            state.updateSubscription(subscription.url) { updated }
                                            state.refreshSubscription(updated)
                                        },
                                        SegmentOption("sing-box", currentProfile == SubscriptionRequestProfile.SINGBOX) {
                                            val updated = subscription.copy(requestAs = SubscriptionRequestProfile.SINGBOX)
                                            state.updateSubscription(subscription.url) { updated }
                                            state.refreshSubscription(updated)
                                        },
                                        SegmentOption(tr("Свой", "Custom"), currentProfile == SubscriptionRequestProfile.CUSTOM) {
                                            state.updateSubscription(subscription.url) {
                                                it.copy(requestAs = SubscriptionRequestProfile.CUSTOM)
                                            }
                                        },
                                    ),
                                    icon = AppIcons.Tuning,
                                )
                                if (currentProfile == SubscriptionRequestProfile.CUSTOM) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = customAgentDraft,
                                            onValueChange = { customAgentDraft = it },
                                            placeholder = { Text("User-Agent") },
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                            singleLine = true,
                                            colors = veilFieldColors(),
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier.weight(1f),
                                        )
                                        FilledTonalButton(
                                            onClick = {
                                                val clean = customAgentDraft.trim()
                                                val updated = subscription.copy(
                                                    requestAs = SubscriptionRequestProfile.CUSTOM,
                                                    userAgent = clean,
                                                )
                                                state.updateSubscription(subscription.url) { updated }
                                                state.refreshSubscription(updated)
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                        ) {
                                            Text(tr("Применить", "Apply"))
                                        }
                                    }
                                }
                            }
                        }
                        add {
                            SegmentAction(
                                title = if (subscription.pinned) tr("Открепить", "Unpin") else tr("Закрепить", "Pin"),
                                icon = AppIcons.Pin,
                                onClick = { state.updateSubscription(subscription.url) { it.copy(pinned = !it.pinned) } },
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
        } else if (nodes.isNotEmpty()) {
            item(key = "manual-actions") {
                SourceSectionLabel(tr("Действия", "Actions"))
                SegmentedGroup(
                    rows = listOf {
                        SegmentAction(
                            title = tr("Создать автогруппу", "Create fastest group"),
                            icon = AppIcons.Bolt,
                            onClick = { state.createAutoGroupForSource(null, nodes) },
                        )
                    },
                )
            }
        }

        item(key = "servers-title") { SourceSectionLabel(tr("Серверы (${nodes.size})", "Servers (${nodes.size})")) }
        if (nodes.isEmpty()) {
            item(key = "no-nodes") {
                Text(
                    tr("В этом источнике нет серверов.", "This source has no servers."),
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
                                onInspect = { inspectingServer = node },
                                onMore = { sheetServer = node },
                            )
                        }
                    },
                )
            }
        }

        if (subscription != null || nodes.isNotEmpty()) {
            item(key = "delete") {
                FilledTonalButton(
                    onClick = { confirmRemove = true },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(52.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    AppIcon(AppIcons.Trash, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        if (subscription != null) tr("Удалить подписку", "Delete subscription") else tr("Удалить все вручную", "Delete all manual"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    inspectingServer?.let { server ->
        NodeEditorDialog(
            state = state,
            server = server,
            editable = subscription == null,
            onDismiss = { inspectingServer = null },
        )
    }

    sheetServer?.let { server ->
        ServerActionsSheet(state = state, server = server, onDismiss = { sheetServer = null })
    }

    if (confirmRemove && (subscription != null || nodes.isNotEmpty())) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = {
                Text(
                    if (subscription != null) tr("Удалить подписку?", "Delete subscription?")
                    else tr("Удалить все вручную?", "Delete all manual?"),
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    tr(
                        "Будет удалено: ${formatServerCount(nodes.size)}. Это нельзя отменить.",
                        "${formatServerCount(nodes.size)} will be deleted. This cannot be undone.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    if (subscription != null) {
                        state.removeSubscription(subscription)
                    } else {
                        state.removeServers(nodes.map { it.id }.toSet())
                    }
                    onBack()
                }) { Text(tr("Удалить", "Delete"), color = MaterialTheme.colorScheme.error) }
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
                    tr("Часть записей пропущена", "Some entries were skipped"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            skipped.groupingBy { it }.eachCount().entries.forEach { (label, count) ->
                Text(
                    "$label × $count",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }
}

@Composable
private fun SourceNodeRow(
    node: ProxyConfig,
    name: String,
    hidden: Boolean,
    onInspect: () -> Unit,
    onMore: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(onClick = onInspect, color = Color.Transparent) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
                .alpha(if (hidden) 0.55f else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!node.isUsable) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = scheme.errorContainer,
                        ) {
                            Text(
                                node.proto.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    } else {
                        Text(
                            node.proto.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Text(
                        node.endpoint,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
            if (hidden) {
                AppIcon(
                    AppIcons.EyeOff,
                    contentDescription = tr("Скрыт", "Hidden"),
                    modifier = Modifier.size(16.dp),
                    tint = scheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onMore) {
                AppIcon(
                    AppIcons.More,
                    contentDescription = tr("Действия", "Actions"),
                    modifier = Modifier.size(18.dp),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SourceSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 6.dp),
    )
}

private fun maskUrl(url: String): String {
    val tail = url.takeLast(4)
    return "${url.substringAfter("://").substringBefore('/')}/…$tail"
}
