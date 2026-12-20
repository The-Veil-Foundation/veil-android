package dev.local.veil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.local.veil.core.RoutingRule

@Composable
internal fun RulesPage(state: VeilState, modifier: Modifier, onBack: () -> Unit) {
    val settings = state.settings
    var editing by remember { mutableStateOf<RoutingRule?>(null) }
    var creating by remember { mutableStateOf<RoutingRule?>(null) }
    var templates by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }

    fun save(rules: List<RoutingRule>) = state.saveRouting(settings.routingPreset, rules, settings.blockAds)

    fun move(id: String, delta: Int) {
        val list = settings.customRules.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        val target = index + delta
        if (index < 0 || target !in list.indices) return
        val item = list[index]
        list[index] = list[target]
        list[target] = item
        save(list)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PageHeader(
            title = tr("Правила", "Rules"),
            subtitle = tr("Сверху вниз, побеждает первое совпадение", "Top to bottom, first match wins"),
            onBack = onBack,
        )

        if (settings.customRules.isEmpty()) {
            EmptyHint(
                tr(
                    "Правил пока нет. Добавьте правило, чтобы пустить приложение, домен или сеть через нужный узел.",
                    "No rules yet. Add one to send an application, a domain or a network through a particular server.",
                ),
            )
        } else {
            SegmentedGroup(
                rows = settings.customRules.mapIndexed { index, rule ->
                    {
                        RuleRow(
                            rule = rule,
                            summary = ruleSummary(rule, state),
                            canMoveUp = index > 0,
                            canMoveDown = index < settings.customRules.lastIndex,
                            onClick = { editing = rule },
                            onMove = { delta -> move(rule.id, delta) },
                            onToggle = { enabled ->
                                save(settings.customRules.map { if (it.id == rule.id) it.copy(enabled = enabled) else it })
                            },
                        )
                    }
                },
            )
        }
        Text(
            tr(
                "Правило срабатывает, когда совпали все заполненные поля. Домены: example.com, domain:example.com, keyword:google, geosite:netflix. IP: 1.2.3.0/24, geoip:cn.",
                "A rule matches when every filled-in field matches. Domains: example.com, domain:example.com, keyword:google, geosite:netflix. IPs: 1.2.3.0/24, geoip:cn.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        Spacer(Modifier.height(8.dp))
        AddButton(text = tr("Добавить правило", "Add rule")) { creating = RoutingRule() }
        Spacer(Modifier.height(4.dp))
        SegmentedGroup(
            rows = buildList<@Composable () -> Unit> {
                add {
                    SegmentAction(
                        title = tr("Из шаблона", "From template"),
                        subtitle = tr("Готовые наборы правил", "Ready-made rule sets"),
                        icon = AppIcons.Box,
                        onClick = { templates = true },
                    )
                }
                if (state.coreAvailable) {
                    add {
                        SegmentAction(
                            title = tr("Импорт из Happ / JSON", "Import from Happ / JSON"),
                            subtitle = tr("Вставить ссылку happ://routing или JSON", "Paste a happ://routing link or JSON"),
                            icon = AppIcons.Download,
                            onClick = { importing = true },
                        )
                    }
                }
            },
        )
        Spacer(Modifier.height(20.dp))
    }

    if (importing) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { importing = false },
            title = { Text(tr("Импорт правил", "Import rules"), fontWeight = FontWeight.SemiBold) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(tr("Ссылка happ://routing/... или JSON", "happ://routing/... link or JSON")) },
                    minLines = 3,
                    maxLines = 6,
                )
            },
            confirmButton = {
                TextButton(enabled = input.isNotBlank(), onClick = {
                    state.tools.importHappRules(input) { importing = false }
                }) { Text(tr("Импортировать", "Import")) }
            },
            dismissButton = {
                TextButton(onClick = { importing = false }) { Text(tr("Отмена", "Cancel")) }
            },
        )
    }

    if (templates) {
        AlertDialog(
            onDismissRequest = { templates = false },
            title = { Text(tr("Шаблоны", "Templates"), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ruleTemplates.forEach { template ->
                        TextButton(onClick = {
                            templates = false
                            creating = template.rule()
                        }) { Text(template.title()) }
                    }
                    if (state.coreAvailable) {
                        TextButton(onClick = {
                            templates = false
                            state.tools.importSmartRules()
                        }) { Text(tr("Умные правила ядра (RU)", "Core smart rules (RU)")) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { templates = false }) { Text(tr("Отмена", "Cancel")) } },
        )
    }

    val open = creating ?: editing
    if (open != null) {
        val isNew = creating != null
        RuleDialog(
            state = state,
            initial = open,
            isNew = isNew,
            onDismiss = { creating = null; editing = null },
            onSave = { saved ->
                val index = settings.customRules.indexOfFirst { it.id == saved.id }
                val next = settings.customRules.toMutableList()
                if (index >= 0) next[index] = saved else next += saved
                save(next)
                creating = null
                editing = null
            },
            onDelete = {
                save(settings.customRules.filterNot { it.id == open.id })
                creating = null
                editing = null
            },
        )
    }
}

@Composable
private fun RuleRow(
    rule: RoutingRule,
    summary: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onMove: (Int) -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            onClick = onClick,
            color = androidx.compose.ui.graphics.Color.Transparent,
            modifier = Modifier.weight(1f),
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                Text(
                    rule.name.ifBlank { tr("Без имени", "Untitled") },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        androidx.compose.material3.IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
            AppIcon(AppIcons.ChevronUp, modifier = Modifier.size(20.dp))
        }
        androidx.compose.material3.IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
            AppIcon(AppIcons.ChevronDown, modifier = Modifier.size(20.dp))
        }
        androidx.compose.material3.Switch(checked = rule.enabled, onCheckedChange = onToggle)
    }
}

private fun ruleSummary(rule: RoutingRule, state: VeilState): String {
    val matcher = buildList {
        if (rule.processNames.isNotEmpty()) {
            add(rule.processNames.take(2).joinToString(", ") { pkg ->
                state.apps.firstOrNull { it.packageName == pkg }?.label ?: pkg.substringAfterLast('.')
            })
        }
        if (rule.domains.isNotEmpty()) add(rule.domains.take(2).joinToString(", "))
        if (rule.ips.isNotEmpty()) add(rule.ips.take(2).joinToString(", "))
        if (rule.port.isNotBlank()) add(tr("порт ${rule.port}", "port ${rule.port}"))
        if (rule.network.isNotBlank()) add(rule.network)
        if (rule.protocols.isNotEmpty()) add(rule.protocols.joinToString(", "))
        if (rule.ruleSets.isNotEmpty()) add(rule.ruleSets.joinToString(", "))
    }.joinToString(" · ").ifEmpty { tr("нет условий", "no conditions") }
    val target = ruleTargetLabel(rule.target, state.servers, state.settings.groups)
    val invert = if (rule.invert) tr("НЕ ", "NOT ") else ""
    return "→ $target · $invert$matcher"
}
