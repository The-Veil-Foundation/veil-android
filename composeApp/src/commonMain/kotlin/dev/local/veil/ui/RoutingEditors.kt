package dev.local.veil.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.CommunityCatalog
import dev.local.veil.core.CommunityCategory
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.RoutingRule
import dev.local.veil.core.RuleDirection
import dev.local.veil.core.RuleTarget
import dev.local.veil.core.RuleTemplatesCatalog
import dev.local.veil.core.ServerGroup
import dev.local.veil.core.TargetKind

private data class MatcherChip(val text: String, val mono: Boolean)

private enum class RuleEditorStep { FORM, PICK_SERVER, PICK_APPS }

internal fun ruleTargetLabel(target: RuleTarget, servers: List<ProxyConfig>, groups: List<ServerGroup>): String =
    when (target.kind) {
        TargetKind.SERVER -> servers.firstOrNull { it.id == target.id }?.name
            ?: tr("Сервер удалён", "Missing server")
        TargetKind.GROUP -> groups.firstOrNull { it.id == target.id }?.name?.ifBlank { null }
            ?: if (groups.any { it.id == target.id }) tr("Группа", "Group") else tr("Группа удалена", "Missing group")
        else -> ruleTargetTitle(target)
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompactRuleRow(
    rule: RoutingRule,
    state: VeilState,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMove: (Int) -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val matchers = remember(rule, state.apps) {
        buildList {
            rule.processNames.forEach { pkg ->
                val label = state.apps.firstOrNull { it.packageName == pkg }?.label
                add(MatcherChip(label ?: pkg.substringAfterLast('.'), mono = label == null))
            }
            rule.domains.forEach { add(MatcherChip(it, mono = true)) }
            rule.ips.forEach { add(MatcherChip(it, mono = true)) }
            if (rule.port.isNotBlank()) add(MatcherChip(":${rule.port}", mono = true))
            if (rule.network.isNotBlank()) add(MatcherChip(rule.network.uppercase(), mono = false))
            rule.protocols.forEach { add(MatcherChip(it.uppercase(), mono = false)) }
        }
    }
    val hasExplicitName = rule.name.trim().isNotEmpty()
    val title = if (hasExplicitName) rule.name.trim() else matchers.firstOrNull()?.text ?: tr("Правило", "Rule")
    val visibleChips = if (hasExplicitName) matchers.take(2) else matchers.drop(1).take(2)
    val hiddenCount = (matchers.size - visibleChips.size - if (hasExplicitName) 0 else 1).coerceAtLeast(0)

    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = if (rule.enabled) 0.7f else 0.35f),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (rule.enabled) 1f else 0.6f),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(
                    checked = rule.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                RuleTargetBadge(
                    target = rule.target,
                    servers = state.servers,
                    groups = state.settings.groups,
                )
                AppIcon(AppIcons.ChevronRight, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (visibleChips.isEmpty() && !hasExplicitName && matchers.isEmpty()) {
                        Text(
                            tr("нет условий", "no conditions"),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    } else {
                        visibleChips.forEach { chip ->
                            Surface(
                                shape = CircleShape,
                                color = scheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    text = chip.text,
                                    style = if (chip.mono) {
                                        MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
                                    } else {
                                        MaterialTheme.typography.labelSmall
                                    },
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        if (hiddenCount > 0) {
                            Surface(
                                shape = CircleShape,
                                color = scheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    text = "+$hiddenCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }

                IconButton(onClick = { onMove(-1) }, enabled = canMoveUp, modifier = Modifier.size(30.dp)) {
                    AppIcon(AppIcons.ChevronUp, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onMove(1) }, enabled = canMoveDown, modifier = Modifier.size(30.dp)) {
                    AppIcon(AppIcons.ChevronDown, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    AppIcon(
                        AppIcons.Trash,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleTargetPicker(
    title: String,
    target: RuleTarget,
    servers: List<ProxyConfig>,
    groups: List<ServerGroup>,
    onChange: (RuleTarget) -> Unit,
    onPickServer: () -> Unit,
) {
    val options = buildList {
        add(ruleTargetTitle(RuleTarget.Proxy) to RuleTarget.Proxy)
        add(ruleTargetTitle(RuleTarget.Direct) to RuleTarget.Direct)
        add(ruleTargetTitle(RuleTarget.Block) to RuleTarget.Block)
        groups.forEach { group ->
            add(group.name.ifBlank { tr("Группа", "Group") } to RuleTarget.group(group.id))
        }
    }
    val serverLabel = if (target.kind == TargetKind.SERVER) {
        "${tr("Сервер", "Server")}: ${ruleTargetLabel(target, servers, groups)}"
    } else {
        tr("Сервер…", "Server…")
    }
    ChipRow(
        title = title,
        options = options.map { (label, value) -> label to (value == target) } +
            (serverLabel to (target.kind == TargetKind.SERVER)),
    ) { index ->
        if (index < options.size) onChange(options[index].second) else onPickServer()
    }
}

@Composable
private fun ServerPickerStep(
    servers: List<ProxyConfig>,
    selectedId: String?,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onPick: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    val filtered = remember(servers, query) {
        val needle = query.trim()
        servers.filter {
            needle.isEmpty() ||
                it.name.contains(needle, ignoreCase = true) ||
                it.endpoint.contains(needle, ignoreCase = true)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SheetHeader(
            title = tr("Выбрать сервер", "Choose server"),
            icon = AppIcons.Server,
            onBack = onBack,
            onClose = onClose,
        )

        OutlinedTextField(
            colors = veilFieldColors(),
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(tr("Поиск по имени или адресу…", "Search by name or host…")) },
            leadingIcon = { AppIcon(AppIcons.Search, modifier = Modifier.size(18.dp)) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        AppIcon(AppIcons.Close, modifier = Modifier.size(16.dp))
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        LazyColumn(
            modifier = Modifier.fillMaxWidth().height(380.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(filtered, key = { _, it -> it.id }) { index, server ->
                val selected = server.id == selectedId
                val top = if (index == 0) 20.dp else 6.dp
                val bottom = if (index == filtered.lastIndex) 20.dp else 6.dp
                Surface(
                    onClick = { onPick(server.id) },
                    shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                    color = if (selected) scheme.primaryContainer else scheme.surfaceContainerLow,
                    contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                server.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    server.proto.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                                Text(
                                    server.endpoint,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                        }
                        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                            if (selected) {
                                AppIcon(AppIcons.Check, tint = scheme.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppPickerStep(
    state: VeilState,
    selection: List<String>,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onDone: (List<String>) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var initialized by remember { mutableStateOf(state.apps.isNotEmpty()) }
    LaunchedEffect(Unit) {
        state.loadApps()
        initialized = true
    }

    var picked by remember { mutableStateOf(selection.toSet()) }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }

    val apps = state.apps
        .filter { showSystem || !it.isSystem || it.packageName in picked }
        .filter {
            query.isBlank() ||
                it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
        .sortedWith(
            compareByDescending<dev.local.veil.platform.AppEntry> { it.packageName in picked }
                .thenBy { it.label.lowercase() },
        )
    val loading = state.appsLoading || (!initialized && state.apps.isEmpty())

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SheetHeader(
            title = tr("Приложения", "Apps"),
            subtitle = if (picked.isNotEmpty()) tr("Выбрано: ${picked.size}", "Selected: ${picked.size}") else null,
            icon = AppIcons.Devices,
            onBack = onBack,
            onClose = onClose,
        )

        OutlinedTextField(
            colors = veilFieldColors(),
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(tr("Поиск приложений…", "Search apps…")) },
            leadingIcon = { AppIcon(AppIcons.Search, modifier = Modifier.size(18.dp)) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        AppIcon(AppIcons.Close, modifier = Modifier.size(16.dp))
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExpressiveToggleChip(
                selected = showSystem,
                onClick = { showSystem = !showSystem },
                label = tr("Системные", "System apps"),
            )
        }

        if (loading) {
            Box(Modifier.fillMaxWidth().height(340.dp), contentAlignment = Alignment.Center) {
                ExpressiveLoader(diameter = 36.dp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(340.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                itemsIndexed(apps, key = { _, it -> it.packageName }) { index, app ->
                    val checked = app.packageName in picked
                    val top = if (index == 0) 20.dp else 6.dp
                    val bottom = if (index == apps.lastIndex) 20.dp else 6.dp
                    Surface(
                        onClick = {
                            picked = if (checked) picked - app.packageName else picked + app.packageName
                        },
                        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                        color = if (checked) scheme.primaryContainer else scheme.surfaceContainerLow,
                        contentColor = if (checked) scheme.onPrimaryContainer else scheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (checked) scheme.primary else scheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                AppIcon(
                                    if (checked) AppIcons.Check else AppIcons.Devices,
                                    tint = if (checked) scheme.onPrimary else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    app.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = if (checked) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { onDone(picked.toList()) },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Text(
                if (picked.isEmpty()) tr("Применить", "Apply")
                else tr("Выбрать (${picked.size})", "Select (${picked.size})"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private val DETECTED_PROTOCOLS = listOf("http", "tls", "quic", "dns", "bittorrent", "stun", "ssh", "rdp")

/** Rule editor bottom sheet with in-sheet server/app pickers (never nested modals). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RuleEditorDialog(
    state: VeilState,
    initial: RoutingRule,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (RoutingRule) -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val servers = state.servers
    val groups = state.settings.groups
    var name by remember { mutableStateOf(initial.name) }
    var target by remember { mutableStateOf(initial.target) }
    var direction by remember { mutableStateOf(initial.direction) }
    var domains by remember { mutableStateOf(initial.domains.joinToString("\n")) }
    var ips by remember { mutableStateOf(initial.ips.joinToString("\n")) }
    var apps by remember { mutableStateOf(initial.processNames) }
    var port by remember { mutableStateOf(initial.port) }
    var network by remember { mutableStateOf(initial.network) }
    var protocols by remember { mutableStateOf(initial.protocols) }
    var enabled by remember { mutableStateOf(initial.enabled) }
    var showMore by remember {
        mutableStateOf(
            initial.port.isNotBlank() || initial.network.isNotBlank() ||
                initial.protocols.isNotEmpty() || initial.direction == RuleDirection.SOURCE,
        )
    }
    var step by remember { mutableStateOf(RuleEditorStep.FORM) }

    val draft = initial.copy(
        name = name.trim(),
        target = target,
        direction = direction,
        domains = splitLines(domains),
        ips = splitLines(ips),
        processNames = apps,
        port = port.trim(),
        network = network,
        protocols = protocols,
        ruleSets = emptyList(),
        clashMode = "",
        invert = false,
        enabled = enabled,
    )

    VeilBottomSheet(onDismiss = onDismiss) { dismissSmooth ->
        AnimatedContent(targetState = step, label = "rule-editor-step") { currentStep ->
            when (currentStep) {
                RuleEditorStep.PICK_SERVER -> {
                    ServerPickerStep(
                        servers = servers,
                        selectedId = target.id.takeIf { target.kind == TargetKind.SERVER },
                        onBack = { step = RuleEditorStep.FORM },
                        onClose = { dismissSmooth {} },
                        onPick = { id ->
                            target = RuleTarget.server(id)
                            step = RuleEditorStep.FORM
                        },
                    )
                }

                RuleEditorStep.PICK_APPS -> {
                    AppPickerStep(
                        state = state,
                        selection = apps,
                        onBack = { step = RuleEditorStep.FORM },
                        onClose = { dismissSmooth {} },
                        onDone = { picked ->
                            apps = picked
                            step = RuleEditorStep.FORM
                        },
                    )
                }

                RuleEditorStep.FORM -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SheetHeader(
                            title = if (isNew) tr("Новое правило", "Add rule") else tr("Редактировать правило", "Edit rule"),
                            icon = AppIcons.Routing,
                            onClose = { dismissSmooth {} },
                            trailing = { Switch(checked = enabled, onCheckedChange = { enabled = it }) },
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = 460.dp)
                                .verticalScroll(rememberScrollState(), overscrollEffect = null),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedTextField(
                                colors = veilFieldColors(),
                                value = name,
                                onValueChange = { name = it },
                                label = { Text(tr("Название", "Rule name")) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            RuleTargetPicker(
                                title = tr("Назначение", "Target"),
                                target = target,
                                servers = servers,
                                groups = groups,
                                onChange = { target = it },
                                onPickServer = { step = RuleEditorStep.PICK_SERVER },
                            )

                            if (state.supportsAppRules || apps.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(tr("Приложения", "Apps"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        apps.forEach { pkg ->
                                            val label = state.apps.firstOrNull { it.packageName == pkg }?.label ?: pkg
                                            ExpressiveToggleChip(
                                                selected = true,
                                                onClick = { apps = apps - pkg },
                                                label = label,
                                                trailingIcon = AppIcons.Close,
                                            )
                                        }
                                        if (state.supportsAppRules) {
                                            ExpressiveToggleChip(
                                                selected = false,
                                                onClick = { step = RuleEditorStep.PICK_APPS },
                                                label = tr("Выбрать…", "Choose…"),
                                            )
                                        }
                                    }
                                    if (!state.supportsAppRules && apps.isNotEmpty()) {
                                        Text(
                                            tr(
                                                "Правила по приложениям работают только на Android 10 и новее.",
                                                "App rules require Android 10 or later.",
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.error,
                                        )
                                    }
                                }
                            }

                            MultilineField(
                                label = tr("Домены", "Domains"),
                                value = domains,
                                placeholder = "example.com, geosite:netflix",
                                monospace = true,
                            ) { domains = it }

                            MultilineField(
                                label = tr("IP / CIDR", "IPs / CIDR"),
                                value = ips,
                                placeholder = "1.2.3.0/24, geoip:cn",
                                monospace = true,
                            ) { ips = it }

                            Surface(
                                onClick = { showMore = !showMore },
                                shape = RoundedCornerShape(16.dp),
                                color = scheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        tr("Дополнительно", "Advanced"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    AppIcon(
                                        if (showMore) AppIcons.ChevronUp else AppIcons.ChevronDown,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            AnimatedVisibility(visible = showMore) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        colors = veilFieldColors(),
                                        value = port,
                                        onValueChange = { port = it },
                                        label = { Text(tr("Порт", "Port")) },
                                        placeholder = { Text("443, 1000-2000") },
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    ChipRow(
                                        title = tr("Сеть", "Network"),
                                        options = listOf(
                                            tr("Любая", "Any") to network.isBlank(),
                                            "TCP" to (network == "tcp"),
                                            "UDP" to (network == "udp"),
                                        ),
                                    ) { index ->
                                        network = when (index) {
                                            1 -> "tcp"
                                            2 -> "udp"
                                            else -> ""
                                        }
                                    }
                                    ChipRow(
                                        title = tr("Направление порта", "Port direction"),
                                        options = listOf(
                                            tr("Назначение", "Destination") to (direction == RuleDirection.DESTINATION),
                                            tr("Источник", "Source") to (direction == RuleDirection.SOURCE),
                                        ),
                                    ) { index ->
                                        direction = if (index == 0) RuleDirection.DESTINATION else RuleDirection.SOURCE
                                    }
                                    if (direction == RuleDirection.SOURCE && draft.ips.isNotEmpty()) {
                                        Text(
                                            tr(
                                                "Направление источника применяется только к портам, не к IP-адресам.",
                                                "Source direction only applies to ports, not IP addresses.",
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.error,
                                        )
                                    }
                                    ChipRow(
                                        title = tr("Определённые протоколы", "Detected protocols"),
                                        options = DETECTED_PROTOCOLS.map { it.uppercase() to (it in protocols) },
                                    ) { index ->
                                        val value = DETECTED_PROTOCOLS[index]
                                        protocols = if (value in protocols) protocols - value else protocols + value
                                    }
                                }
                            }
                        }

                        SheetEditorFooter(
                            saveLabel = if (isNew) tr("Добавить правило", "Add rule") else tr("Сохранить", "Save"),
                            saveEnabled = draft.hasMatcher,
                            onSave = { dismissSmooth { onSave(draft) } },
                            onDelete = if (isNew) null else { { dismissSmooth(onDelete) } },
                        )
                    }
                }
            }
        }
    }
}

/** Categorized community list picker bottom sheet. */
@Composable
internal fun CommunityListPickerDialog(
    state: VeilState,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val selected = state.settings.communityLists
    val language = LocalLanguage.current
    val allServices = remember { CommunityCatalog.inCategory(CommunityCategory.SERVICE) }
    val hasUnselectedServices = allServices.any { it.id !in selected }

    var query by remember { mutableStateOf("") }
    val needle = query.trim().lowercase()

    VeilBottomSheet(onDismiss = onDismiss) { dismissSmooth ->
        SheetHeader(
            title = tr("Готовые списки", "Ready-made lists"),
            icon = AppIcons.Layers,
            onClose = { dismissSmooth {} },
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(tr("Поиск списков…", "Search lists…")) },
            singleLine = true,
            leadingIcon = { AppIcon(AppIcons.Search, modifier = Modifier.size(18.dp)) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        AppIcon(AppIcons.Close, modifier = Modifier.size(16.dp))
                    }
                }
            } else null,
            colors = veilFieldColors(),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            CommunityCategory.entries.forEach { category ->
                val lists = CommunityCatalog.inCategory(category).filter { list ->
                    needle.isEmpty() ||
                        list.title(language).lowercase().contains(needle) ||
                        list.id.lowercase().contains(needle)
                }
                if (lists.isEmpty()) return@forEach

                item(key = "cat:${category.name}") {
                    Text(
                        when (category) {
                            CommunityCategory.REGION -> tr("Регионы", "Regions")
                            CommunityCategory.SERVICE -> tr("Сервисы", "Services")
                            CommunityCategory.CONTENT -> tr("Категории", "Categories")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp),
                    )
                }

                itemsIndexed(lists, key = { _, it -> it.id }) { index, list ->
                    val checked = list.id in selected
                    val downloading = list.id in state.community.communityBusy
                    val top = if (index == 0) 20.dp else 6.dp
                    val bottom = if (index == lists.lastIndex) 20.dp else 6.dp

                    Surface(
                        onClick = { state.community.toggleCommunityList(list.id) },
                        shape = RoundedCornerShape(
                            topStart = top,
                            topEnd = top,
                            bottomStart = bottom,
                            bottomEnd = bottom,
                        ),
                        color = if (checked) scheme.primaryContainer else scheme.surfaceContainerLow,
                        contentColor = if (checked) scheme.onPrimaryContainer else scheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (checked) scheme.primary else scheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (downloading) {
                                    ExpressiveLoader(
                                        diameter = 16.dp,
                                        color = if (checked) scheme.onPrimary else scheme.primary,
                                    )
                                } else {
                                    AppIcon(
                                        if (checked) AppIcons.Check else AppIcons.Layers,
                                        tint = if (checked) scheme.onPrimary else scheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    list.title(language),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (downloading) {
                                    Text(
                                        tr("Загружается…", "Downloading…"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (checked) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasUnselectedServices) {
                FilledTonalButton(
                    onClick = { state.community.addCommunityLists(allServices.map { it.id }) },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(tr("Добавить сервисы", "Add all services"), maxLines = 1)
                }
            }
            Button(
                onClick = { dismissSmooth {} },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(
                    tr("Готово", "Done"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** Templates & import bottom sheet. */
@Composable
internal fun RuleTemplatesSheet(
    coreAvailable: Boolean,
    onAddRule: (RoutingRule) -> Unit,
    onImportSmartRules: () -> Unit,
    onOpenImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val templates = remember { RuleTemplatesCatalog.all }

    VeilBottomSheet(onDismiss = onDismiss) { dismissSmooth ->
        SheetHeader(
            title = tr("Шаблоны правил", "Rule templates"),
            icon = AppIcons.Bolt,
            onClose = { dismissSmooth {} },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState(), overscrollEffect = null),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SegmentedGroup(
                rows = templates.map { template ->
                    {
                        SegmentAction(
                            title = tr(template.titleRu, template.titleEn),
                            icon = AppIcons.Routing,
                            onClick = { dismissSmooth { onAddRule(template.makeRule()) } },
                        )
                    }
                },
            )

            if (coreAvailable) {
                SegmentedGroup(
                    rows = listOf(
                        {
                            SegmentAction(
                                title = tr("Умные правила (РФ)", "Smart rules (RU)"),
                                icon = AppIcons.Bolt,
                                onClick = { dismissSmooth { onImportSmartRules() } },
                            )
                        },
                        {
                            SegmentAction(
                                title = tr("Импорт из Happ или JSON", "Import from Happ or JSON"),
                                icon = AppIcons.Download,
                                onClick = { dismissSmooth { onOpenImport() } },
                            )
                        },
                    ),
                )
            }
        }
    }
}

/** Happ / JSON routing import bottom sheet. */
@Composable
internal fun HappImportSheet(
    onImport: (String, onDone: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf("") }

    VeilBottomSheet(onDismiss = onDismiss) { dismissSmooth ->
        SheetHeader(
            title = tr("Импорт правил", "Import rules"),
            icon = AppIcons.Download,
            onClose = { dismissSmooth {} },
        )

        OutlinedTextField(
            colors = veilFieldColors(),
            value = input,
            onValueChange = { input = it },
            placeholder = { Text("happ://routing/…  /  { \"rules\": […] }") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            minLines = 3,
            maxLines = 6,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            enabled = input.isNotBlank(),
            onClick = { onImport(input) { dismissSmooth {} } },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Text(
                tr("Импортировать правила", "Import rules"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
