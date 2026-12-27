package dev.local.veil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.local.veil.core.DnsRule
import dev.local.veil.core.DnsServerEntry
import dev.local.veil.core.DnsServerKind
import dev.local.veil.core.newId

@Composable
internal fun DnsPage(state: VeilState, modifier: Modifier, onBack: () -> Unit) {
    val dns = state.settings.dnsSettings
    var editing by remember { mutableStateOf<DnsServerEntry?>(null) }
    var creating by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<DnsRule?>(null) }
    var creatingRule by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PageHeader(title = "DNS", subtitle = tr("Резолверы и стратегия", "Resolvers and strategy"), onBack = onBack)

        SettingsGroup(
            title = tr("Поведение", "Behavior"),
            icon = AppIcons.Global,
            rows = listOf(
                {
                    SegmentSwitch(
                        title = tr("Свой DNS", "Custom DNS"),
                        subtitle = tr("Иначе используется адрес из туннеля", "Otherwise the tunnel address is used"),
                        checked = dns.enabled,
                        onCheckedChange = { state.saveDns(dns.copy(enabled = it)) },
                    )
                },
                {
                    SegmentChoice(
                        title = tr("Стратегия", "Strategy"),
                        subtitle = tr("Какое семейство адресов предпочитать", "Which address family to prefer"),
                        options = listOf(
                            "IPv4" to "prefer_ipv4",
                            "IPv6" to "prefer_ipv6",
                            tr("Только IPv4", "IPv4 only") to "ipv4_only",
                            tr("Только IPv6", "IPv6 only") to "ipv6_only",
                        ).map { (label, value) ->
                            SegmentOption(label, dns.strategy == value) {
                                state.saveDns(dns.copy(strategy = value))
                            }
                        },
                    )
                },
                {
                    SegmentChoice(
                        title = tr("Основной сервер", "Primary server"),
                        subtitle = tr("Отвечает, если правило не совпало", "Used when no rule matched"),
                        options = dns.servers
                            .filter { it.tag != "dns-bootstrap" }
                            .map { entry ->
                                SegmentOption(entry.tag, dns.finalTag == entry.tag) {
                                    state.saveDns(dns.copy(finalTag = entry.tag))
                                }
                            },
                    )
                },
            ),
        )

        SettingsGroup(
            title = tr("Серверы", "Servers"),
            icon = AppIcons.Server,
            rows = buildList<@Composable () -> Unit> {
                dns.servers.forEach { entry ->
                    add {
                        SegmentAction(
                            title = entry.tag,
                            subtitle = listOf(dnsKindTitle(entry.kind), entry.server)
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            onClick = { editing = entry },
                        )
                    }
                }
                add {
                    SegmentAction(
                        title = tr("Добавить сервер", "Add server"),
                        icon = AppIcons.Add,
                        onClick = { creating = true },
                    )
                }
            },
        )

        SettingsGroup(
            title = tr("Правила DNS", "DNS rules"),
            icon = AppIcons.Filter,
            rows = buildList<@Composable () -> Unit> {
                dns.rules.forEach { rule ->
                    add {
                        SegmentAction(
                            title = when (rule.name) {
                                "Локальные имена" -> tr("Локальные имена", "Local names")
                                else -> rule.name.ifBlank { rule.domains.firstOrNull() ?: tr("Без имени", "Untitled") }
                            },
                            subtitle = listOf(
                                if (rule.reject) tr("отклонить", "reject") else rule.serverTag,
                                rule.domains.take(2).joinToString(", "),
                                if (rule.enabled) "" else tr("выключено", "off"),
                            ).filter { it.isNotBlank() }.joinToString(" · "),
                            onClick = { editingRule = rule },
                        )
                    }
                }
                add {
                    SegmentAction(
                        title = tr("Добавить DNS-правило", "Add DNS rule"),
                        icon = AppIcons.Add,
                        onClick = { creatingRule = true },
                    )
                }
            },
        )
        Spacer(Modifier.height(20.dp))
    }

    if (creatingRule || editingRule != null) {
        val rule = editingRule ?: DnsRule()
        DnsRuleDialog(
            state = state,
            initial = rule,
            serverTags = dns.servers.map { it.tag }.filter { it != "dns-bootstrap" },
            isNew = creatingRule,
            onDismiss = { creatingRule = false; editingRule = null },
            onSave = { saved ->
                val rules = dns.rules.toMutableList()
                val index = rules.indexOfFirst { it.id == saved.id }
                if (index >= 0) rules[index] = saved else rules += saved
                state.saveDns(dns.copy(rules = rules))
                creatingRule = false
                editingRule = null
            },
            onDelete = {
                state.saveDns(dns.copy(rules = dns.rules.filterNot { it.id == rule.id }))
                creatingRule = false
                editingRule = null
            },
        )
    }

    if (creating || editing != null) {
        val entry = editing ?: DnsServerEntry(tag = "dns-${newId().take(4)}")
        DnsServerDialog(
            initial = entry,
            isNew = creating,
            onDismiss = { creating = false; editing = null },
            onSave = { saved ->
                val servers = dns.servers.toMutableList()
                val index = servers.indexOfFirst { it.id == saved.id }
                if (index >= 0) servers[index] = saved else servers += saved
                state.saveDns(dns.copy(servers = servers))
                creating = false
                editing = null
            },
            onDelete = {
                state.saveDns(dns.copy(servers = dns.servers.filterNot { it.id == entry.id }))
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
    onDismiss: () -> Unit,
    onSave: (DnsServerEntry) -> Unit,
    onDelete: () -> Unit,
) {
    var tag by remember { mutableStateOf(initial.tag) }
    var kind by remember { mutableStateOf(initial.kind) }
    var server by remember { mutableStateOf(initial.server) }
    var port by remember { mutableStateOf(initial.port?.toString() ?: "") }
    var path by remember { mutableStateOf(initial.path) }

    EditorDialog(
        title = if (isNew) tr("Новый DNS", "New DNS") else tr("DNS-сервер", "DNS server"),
        onDismiss = onDismiss,
        onDelete = if (isNew) null else onDelete,
        onSave = {
            onSave(
                initial.copy(
                    tag = tag.trim().ifBlank { "dns" },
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
            label = { Text(tr("Тег", "Tag")) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        ChipRow(
            title = tr("Тип", "Type"),
            options = DnsServerKind.entries.map { dnsKindTitle(it) to (kind == it) },
        ) { index -> kind = DnsServerKind.entries[index] }
        if (kind != DnsServerKind.LOCAL) {
            OutlinedTextField(
                colors = veilFieldColors(),
                value = server,
                onValueChange = { server = it },
                label = { Text(tr("Адрес", "Address")) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            if (kind == DnsServerKind.HTTPS || kind == DnsServerKind.H3) {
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
                        label = { Text(tr("Путь DoH", "DoH path")) },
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
}
