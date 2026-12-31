package dev.local.veil.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.DnsServerEntry
import dev.local.veil.core.DnsServerKind
import dev.local.veil.core.DnsSettings

private val BUILTIN_DNS_TAGS = setOf("dns-remote", "dns-local", "dns-bootstrap", "dns-fakeip")

private val SUPPORTED_DNS_KINDS = listOf(
    DnsServerKind.HTTPS,
    DnsServerKind.H3,
    DnsServerKind.TLS,
    DnsServerKind.QUIC,
    DnsServerKind.UDP,
    DnsServerKind.TCP,
)

private fun dnsDisplayName(entry: DnsServerEntry): String = when (entry.tag) {
    "dns-remote" -> tr("Основной DNS", "Default DNS")
    "dns-local" -> tr("Локальный DNS", "Local DNS")
    "dns-fakeip" -> "FakeIP"
    else -> entry.tag.ifBlank { tr("DNS-сервер", "DNS server") }
}

private fun dnsEndpointText(entry: DnsServerEntry): String = buildString {
    if (entry.server.isBlank()) return@buildString
    append(entry.server)
    entry.port?.let { append(":$it") }
    if (entry.kind.needsPath && entry.path.isNotBlank()) {
        append(entry.path)
    }
}

/**
 * DNS editor matching macOS `DNSEditor.swift`:
 * Handle DNS in tunnel (+ warning when off), IPv4 only, FakeIP, and DNS server list
 * (DoH, DoH3, DoT, DoQ, UDP, TCP).
 */
@Composable
internal fun DnsPane(
    state: VeilState,
    scroll: ScrollState = rememberScrollState(),
) {
    val dns = state.settings.dnsSettings
    val effectiveFakeIp = state.settings.fakeDns || dns.fakeIpEnabled
    val scheme = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf<DnsServerEntry?>(null) }
    var creating by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    val visibleServers = remember(dns.servers) {
        dns.servers.filter { it.kind != DnsServerKind.LOCAL && it.tag != "dns-bootstrap" }
    }
    val hasCustomChanges = dns != DnsSettings() || effectiveFakeIp != DnsSettings().fakeIpEnabled

    fun uniqueTag(): String {
        var idx = 1
        while (dns.servers.any { it.tag == "dns-$idx" }) idx++
        return "dns-$idx"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RoutingCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AccentIcon(AppIcons.Global, Accent.PRIMARY, size = 40.dp)
                Text(
                    "DNS",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .toggleable(
                        value = dns.enabled,
                        role = Role.Switch,
                        onValueChange = { state.saveDns(dns.copy(enabled = it, fakeIpEnabled = effectiveFakeIp)) },
                    )
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    tr("Обрабатывать DNS в туннеле", "Handle DNS in the tunnel"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = dns.enabled, onCheckedChange = null)
            }

            AnimatedVisibility(visible = !dns.enabled) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.tertiaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        AppIcon(
                            AppIcons.Danger,
                            tint = scheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            tr(
                                "DNS-запросы пойдут через сеть провайдера — заблокированные там домены могут не открыться.",
                                "DNS requests use your network directly, so domains blocked by your ISP may fail to open.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onTertiaryContainer,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = dns.enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

                    val ipv4Only = dns.strategy == "ipv4_only"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .toggleable(
                                value = ipv4Only,
                                role = Role.Switch,
                                onValueChange = {
                                    state.saveDns(
                                        dns.copy(
                                            strategy = if (it) "ipv4_only" else "prefer_ipv4",
                                            fakeIpEnabled = effectiveFakeIp,
                                        ),
                                    )
                                },
                            )
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            tr("Только IPv4", "IPv4 only"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = ipv4Only, onCheckedChange = null)
                    }

                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .toggleable(
                                value = effectiveFakeIp,
                                role = Role.Switch,
                                onValueChange = { state.saveDns(dns.copy(fakeIpEnabled = it)) },
                            )
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "FakeIP",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                tr(
                                    "Виртуальные адреса для быстрых ответов и точных правил по доменам.",
                                    "Virtual addresses for faster lookups and accurate domain rules.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = effectiveFakeIp, onCheckedChange = null)
                    }
                }
            }
        }

        AnimatedVisibility(visible = dns.enabled) {
            RoutingCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        tr("DNS-серверы", "DNS servers"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.weight(1f))
                    FilledTonalButton(
                        onClick = { creating = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        AppIcon(AppIcons.Add, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("Добавить DNS", "Add DNS server"), style = MaterialTheme.typography.labelLarge)
                    }
                }

                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

                visibleServers.forEach { entry ->
                    val isBuiltin = entry.tag in BUILTIN_DNS_TAGS
                    val endpoint = dnsEndpointText(entry)
                    Surface(
                        onClick = { editing = entry },
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.surfaceContainerHigh.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AppIcon(AppIcons.Global, tint = scheme.primary, modifier = Modifier.size(20.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    dnsDisplayName(entry),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        dnsKindTitle(entry.kind),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                    if (endpoint.isNotBlank()) {
                                        Text(
                                            endpoint,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                    }
                                }
                            }
                            if (!isBuiltin) {
                                IconButton(
                                    onClick = {
                                        state.saveDns(
                                            dns.copy(
                                                servers = dns.servers.filterNot { it.id == entry.id },
                                                fakeIpEnabled = effectiveFakeIp,
                                            ),
                                        )
                                    },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    AppIcon(AppIcons.Trash, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                            AppIcon(AppIcons.ChevronRight, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (hasCustomChanges) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { confirmReset = true }) {
                            Text(tr("Сбросить по умолчанию", "Restore defaults"))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(tr("Сбросить настройки DNS?", "Restore default DNS?"), fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    tr(
                        "Пользовательские DNS-серверы будут удалены, а настройки вернутся к значениям по умолчанию.",
                        "Custom DNS servers will be removed and settings restored to defaults.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    state.saveDns(DnsSettings())
                }) {
                    Text(tr("Сбросить", "Restore"), color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(tr("Отмена", "Cancel")) }
            },
        )
    }

    if (creating || editing != null) {
        val entry = editing ?: DnsServerEntry(
            tag = "",
            kind = DnsServerKind.HTTPS,
            server = "",
            path = "/dns-query",
        )
        DnsServerDialog(
            initial = entry,
            isNew = creating,
            isBuiltin = !creating && entry.tag in BUILTIN_DNS_TAGS,
            fallbackTag = uniqueTag(),
            onDismiss = { creating = false; editing = null },
            onSave = { saved ->
                val servers = dns.servers.toMutableList()
                val index = servers.indexOfFirst { it.id == saved.id }
                if (index >= 0) servers[index] = saved else servers += saved
                state.saveDns(dns.copy(servers = servers, fakeIpEnabled = effectiveFakeIp))
                creating = false
                editing = null
            },
            onDelete = {
                state.saveDns(
                    dns.copy(
                        servers = dns.servers.filterNot { it.id == entry.id },
                        fakeIpEnabled = effectiveFakeIp,
                    ),
                )
                creating = false
                editing = null
            },
        )
    }
}

@Composable
private fun DnsServerDialog(
    initial: DnsServerEntry,
    isNew: Boolean,
    isBuiltin: Boolean,
    fallbackTag: String,
    onDismiss: () -> Unit,
    onSave: (DnsServerEntry) -> Unit,
    onDelete: () -> Unit,
) {
    var tag by remember { mutableStateOf(if (isNew) "" else initial.tag) }
    var kind by remember {
        mutableStateOf(if (initial.kind in SUPPORTED_DNS_KINDS) initial.kind else DnsServerKind.HTTPS)
    }
    var server by remember { mutableStateOf(initial.server) }
    var port by remember { mutableStateOf(initial.port?.toString() ?: "") }
    var path by remember { mutableStateOf(initial.path) }

    EditorDialog(
        title = when {
            isNew -> tr("Новый DNS-сервер", "Add DNS server")
            isBuiltin -> dnsDisplayName(initial)
            else -> tr("Редактировать DNS", "Edit DNS server")
        },
        onDismiss = onDismiss,
        onDelete = if (isNew || isBuiltin) null else onDelete,
        saveEnabled = server.isNotBlank(),
        saveLabel = if (isNew) tr("Добавить DNS", "Add DNS server") else tr("Сохранить", "Save"),
        icon = AppIcons.Global,
        onSave = {
            onSave(
                initial.copy(
                    tag = if (isBuiltin) initial.tag else tag.trim().ifBlank { fallbackTag },
                    kind = kind,
                    server = server.trim(),
                    port = port.toIntOrNull(),
                    path = path.trim(),
                ),
            )
        },
    ) {
        if (!isBuiltin) {
            OutlinedTextField(
                colors = veilFieldColors(),
                value = tag,
                onValueChange = { tag = it },
                label = { Text(tr("Название", "Name")) },
                placeholder = { Text("Cloudflare") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        ChipRow(
            title = tr("Протокол", "Protocol"),
            options = SUPPORTED_DNS_KINDS.map { dnsKindTitle(it) to (kind == it) },
        ) { index -> kind = SUPPORTED_DNS_KINDS[index] }

        OutlinedTextField(
            colors = veilFieldColors(),
            value = server,
            onValueChange = { server = it },
            label = { Text(tr("Хост или IP", "Host or IP")) },
            placeholder = { Text("1.1.1.1") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        if (kind.needsPath) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    colors = veilFieldColors(),
                    value = port,
                    onValueChange = { port = it.filter(Char::isDigit).take(5) },
                    label = { Text(tr("Порт (необяз.)", "Port (optional)")) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    colors = veilFieldColors(),
                    value = path,
                    onValueChange = { path = it },
                    label = { Text(tr("Путь", "Path")) },
                    placeholder = { Text("/dns-query") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1.4f),
                )
            }
        } else {
            OutlinedTextField(
                colors = veilFieldColors(),
                value = port,
                onValueChange = { port = it.filter(Char::isDigit).take(5) },
                label = { Text(tr("Порт (необязательно)", "Port (optional)")) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
