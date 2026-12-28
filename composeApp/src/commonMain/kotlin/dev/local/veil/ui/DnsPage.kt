package dev.local.veil.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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

/**
 * DNS editor matching macOS `DNSEditor.swift`:
 * Handle DNS in tunnel (+ warning when off), IPv4 only, FakeIP, and resolver list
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

    val visibleServers = remember(dns.servers) {
        dns.servers.filter { it.kind != DnsServerKind.LOCAL && it.tag != "dns-bootstrap" }
    }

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
        // 1. Resolver general section (matching macOS DNSEditor.generalSection)
        RoutingCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AccentIcon(AppIcons.Global, Accent.PRIMARY, size = 40.dp)
                Text(
                    tr("Резолвер", "Resolver"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { state.saveDns(dns.copy(enabled = !dns.enabled, fakeIpEnabled = effectiveFakeIp)) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    tr("Обрабатывать DNS в туннеле", "Handle DNS in the tunnel"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = dns.enabled,
                    onCheckedChange = { state.saveDns(dns.copy(enabled = it, fakeIpEnabled = effectiveFakeIp)) },
                )
            }

            if (!dns.enabled) {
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
                                "Когда выключено, имена резолвит сеть провайдера — туннель ведёт соединение, но заблокированный или подменённый DNS-домен останется сломанным.",
                                "With this off, names are resolved by your network's own resolver — the tunnel carries the connection, but a domain that resolver blocks or poisons stays broken.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onTertiaryContainer,
                        )
                    }
                }
            }

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

            val ipv4Only = dns.strategy == "ipv4_only"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        state.saveDns(
                            dns.copy(
                                strategy = if (ipv4Only) "prefer_ipv4" else "ipv4_only",
                                fakeIpEnabled = effectiveFakeIp,
                            ),
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    tr("Только IPv4", "IPv4 only"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = ipv4Only,
                    onCheckedChange = {
                        state.saveDns(
                            dns.copy(
                                strategy = if (it) "ipv4_only" else "prefer_ipv4",
                                fakeIpEnabled = effectiveFakeIp,
                            ),
                        )
                    },
                )
            }

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { state.saveDns(dns.copy(fakeIpEnabled = !effectiveFakeIp)) },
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
                            "Отвечает мгновенно из приватного диапазона и сохраняет домен для правил. Ломает программы, которые сами резолвят имена.",
                            "Answers instantly from a private range and keeps the domain visible to rules. Breaks software that resolves names itself.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = effectiveFakeIp,
                    onCheckedChange = { state.saveDns(dns.copy(fakeIpEnabled = it)) },
                )
            }
        }

        // 2. DNS Servers section (matching macOS DNSEditor.serversSection)
        RoutingCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    tr("Резолверы", "Servers"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                CountBadge(visibleServers.size)
                Spacer(Modifier.weight(1f))
                FilledTonalButton(
                    onClick = { creating = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    AppIcon(AppIcons.Add, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Добавить", "Add resolver"), style = MaterialTheme.typography.labelLarge)
                }
            }

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

            visibleServers.forEach { entry ->
                val isBuiltin = entry.tag in BUILTIN_DNS_TAGS
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.surfaceContainerHigh.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editing = entry },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppIcon(AppIcons.Global, tint = scheme.primary, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                entry.tag.ifBlank { tr("Резолвер", "Resolver") },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val detail = buildString {
                                append(dnsKindTitle(entry.kind))
                                if (entry.server.isNotBlank()) {
                                    append(" · ")
                                    append(entry.server)
                                    entry.port?.let { append(":$it") }
                                    if (entry.kind.needsPath && entry.path.isNotBlank()) {
                                        append(entry.path)
                                    }
                                }
                            }
                            Text(
                                detail,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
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
                                modifier = Modifier.size(32.dp),
                            ) {
                                AppIcon(AppIcons.Trash, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = { state.saveDns(DnsSettings()) },
                ) {
                    Text(tr("Сбросить по умолчанию", "Restore defaults"))
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    if (creating || editing != null) {
        val entry = editing ?: DnsServerEntry(
            tag = uniqueTag(),
            kind = DnsServerKind.HTTPS,
            server = "",
            path = "/dns-query",
        )
        DnsServerDialog(
            initial = entry,
            isNew = creating,
            isBuiltin = !creating && entry.tag in BUILTIN_DNS_TAGS,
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
    onDismiss: () -> Unit,
    onSave: (DnsServerEntry) -> Unit,
    onDelete: () -> Unit,
) {
    var tag by remember { mutableStateOf(initial.tag) }
    var kind by remember {
        mutableStateOf(if (initial.kind in SUPPORTED_DNS_KINDS) initial.kind else DnsServerKind.HTTPS)
    }
    var server by remember { mutableStateOf(initial.server) }
    var port by remember { mutableStateOf(initial.port?.toString() ?: "") }
    var path by remember { mutableStateOf(initial.path) }

    EditorDialog(
        title = if (isNew) tr("Добавить резолвер", "Add resolver") else tr("Резолвер", "Resolver"),
        onDismiss = onDismiss,
        onDelete = if (isNew || isBuiltin) null else onDelete,
        icon = AppIcons.Global,
        onSave = {
            onSave(
                initial.copy(
                    tag = if (isBuiltin) initial.tag else tag.trim().ifBlank { "dns" },
                    kind = kind,
                    server = server.trim(),
                    port = port.toIntOrNull(),
                    path = path.trim(),
                ),
            )
        },
    ) {
        OutlinedTextField(
            colors = veilFieldColors(),
            value = tag,
            onValueChange = { tag = it },
            label = { Text(tr("Название", "Name")) },
            enabled = !isBuiltin,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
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
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        if (kind.needsPath) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    colors = veilFieldColors(),
                    value = port,
                    onValueChange = { port = it.filter(Char::isDigit).take(5) },
                    label = { Text(tr("Порт", "Port")) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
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
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.4f),
                )
            }
        } else {
            OutlinedTextField(
                colors = veilFieldColors(),
                value = port,
                onValueChange = { port = it.filter(Char::isDigit).take(5) },
                label = { Text(tr("Порт (необязательно)", "Port (optional)")) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
