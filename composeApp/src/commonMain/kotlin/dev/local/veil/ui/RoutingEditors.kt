package dev.local.veil.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import dev.local.veil.core.CommunityCatalog
import dev.local.veil.core.CommunityCategory
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.RoutingRule
import dev.local.veil.core.RuleDirection
import dev.local.veil.core.RuleTarget
import dev.local.veil.core.ServerGroup
import dev.local.veil.core.TargetKind

internal fun ruleTargetLabel(target: RuleTarget, servers: List<ProxyConfig>, groups: List<ServerGroup>): String =
    when (target.kind) {
        TargetKind.SERVER -> servers.firstOrNull { it.id == target.id }?.name
            ?: tr("Узел удалён", "Missing server")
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
                add(state.apps.firstOrNull { it.packageName == pkg }?.label ?: pkg.substringAfterLast('.'))
            }
            addAll(rule.domains)
            addAll(rule.ips)
            if (rule.port.isNotBlank()) add(":${rule.port}")
            if (rule.network.isNotBlank()) add(rule.network.uppercase())
            addAll(rule.protocols)
        }
    }
    val hasExplicitName = rule.name.trim().isNotEmpty()
    val title = if (hasExplicitName) rule.name.trim() else matchers.firstOrNull() ?: tr("Правило", "Rule name")
    val visibleChips = if (hasExplicitName) matchers.take(2) else matchers.drop(1).take(2)
    val hiddenCount = (matchers.size - visibleChips.size - if (hasExplicitName) 0 else 1).coerceAtLeast(0)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = if (rule.enabled) 0.7f else 0.35f),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (rule.enabled) 1f else 0.6f)
            .clickable(onClick = onEdit),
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
                                    text = chip,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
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
internal fun RuleTargetPicker(
    title: String,
    target: RuleTarget,
    servers: List<ProxyConfig>,
    groups: List<ServerGroup>,
    onChange: (RuleTarget) -> Unit,
) {
    var pickingServer by remember { mutableStateOf(false) }
    val options = buildList {
        add(tr("Прокси", "Proxy") to RuleTarget.Proxy)
        add(tr("Напрямую", "Direct") to RuleTarget.Direct)
        add(tr("Блок", "Block") to RuleTarget.Block)
        groups.forEach { group ->
            add(group.name.ifBlank { tr("Группа", "Group") } to RuleTarget.group(group.id))
        }
    }
    val serverLabel = if (target.kind == TargetKind.SERVER) {
        "${tr("Узел", "Server")}: ${ruleTargetLabel(target, servers, groups)}"
    } else {
        tr("Узел…", "Server…")
    }
    ChipRow(
        title = title,
        options = options.map { (label, value) -> label to (value == target) } +
            (serverLabel to (target.kind == TargetKind.SERVER)),
    ) { index ->
        if (index < options.size) onChange(options[index].second) else pickingServer = true
    }
    if (pickingServer) {
        ServerPickerDialog(
            servers = servers,
            selectedId = target.id.takeIf { target.kind == TargetKind.SERVER },
            onDismiss = { pickingServer = false },
            onPick = { id ->
                onChange(RuleTarget.server(id))
                pickingServer = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ServerPickerDialog(
    servers: List<ProxyConfig>,
    selectedId: String?,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var closing by remember { mutableStateOf(false) }

    fun dismissSmooth(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                onDismiss()
                after()
            }
        }
    }

    val filtered = remember(servers, query) {
        val needle = query.trim()
        servers.filter { needle.isEmpty() || it.name.contains(needle, ignoreCase = true) || it.endpoint.contains(needle, ignoreCase = true) }
    }
    val blockUpwardPull = rememberNoUpwardPullNestedScroll()
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        ModalBottomSheet(
            onDismissRequest = { if (!closing) onDismiss() },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        ) {
            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .nestedScroll(blockUpwardPull)
                        .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AccentIcon(AppIcons.Server, Accent.PRIMARY, 42.dp)
                        Text(
                            tr("Выбрать узел", "Choose server"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { dismissSmooth() }, shapes = IconButtonDefaults.shapes()) {
                            AppIcon(AppIcons.Close, contentDescription = tr("Закрыть", "Close"), modifier = Modifier.size(20.dp))
                        }
                    }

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
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        itemsIndexed(filtered, key = { _, it -> it.id }) { index, server ->
                            val selected = server.id == selectedId
                            val top = if (index == 0) 20.dp else 6.dp
                            val bottom = if (index == filtered.lastIndex) 20.dp else 6.dp
                            Surface(
                                onClick = { dismissSmooth { onPick(server.id) } },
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
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) scheme.primary else scheme.surfaceContainerHighest,
                                    ) {
                                        Text(
                                            server.proto.wire.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        )
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            server.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            server.endpoint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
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
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppPickerDialog(
    state: VeilState,
    selection: List<String>,
    onDismiss: () -> Unit,
    onDone: (List<String>) -> Unit,
) {
    LaunchedEffect(Unit) { state.loadApps() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var picked by remember { mutableStateOf(selection.toSet()) }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }

    fun dismissSmooth(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                onDismiss()
                after()
            }
        }
    }

    val apps = state.apps
        .filter { showSystem || !it.isSystem || it.packageName in picked }
        .filter {
            query.isBlank() || it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
        .sortedWith(compareByDescending<dev.local.veil.platform.AppEntry> { it.packageName in picked }.thenBy { it.label.lowercase() })

    val blockUpwardPull = rememberNoUpwardPullNestedScroll()
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        ModalBottomSheet(
            onDismissRequest = { if (!closing) onDismiss() },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        ) {
            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .nestedScroll(blockUpwardPull)
                        .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AccentIcon(AppIcons.Devices, Accent.PRIMARY, 42.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                tr("Приложения", "Apps"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (picked.isEmpty()) tr("Выберите приложения для правила", "Choose apps for this rule")
                                else tr("Выбрано: ${picked.size}", "Selected: ${picked.size}"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { dismissSmooth() }, shapes = IconButtonDefaults.shapes()) {
                            AppIcon(AppIcons.Close, contentDescription = tr("Закрыть", "Close"), modifier = Modifier.size(20.dp))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            colors = veilFieldColors(),
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text(tr("Поиск…", "Search…")) },
                            leadingIcon = { AppIcon(AppIcons.Search, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.weight(1f),
                        )
                        ExpressiveToggleChip(
                            selected = showSystem,
                            onClick = { showSystem = !showSystem },
                            label = tr("Системные", "System"),
                        )
                    }

                    if (state.appsLoading) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                            ExpressiveLoader(diameter = 36.dp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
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
                                                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                app.packageName,
                                                style = MaterialTheme.typography.bodySmall,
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
                        onClick = { dismissSmooth { onDone(picked.toList()) } },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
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
    }
}

private val SNIFFED_PROTOCOLS = listOf("http", "tls", "quic", "dns", "bittorrent", "stun", "ssh", "rdp")

/** Rule editor bottom sheet (Material 3 Expressive, matching FiltersSheet & ChainEntrySheet). */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RuleEditorDialog(
    state: VeilState,
    initial: RoutingRule,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (RoutingRule) -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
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
    var pickingApps by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }

    fun dismissSmooth(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                onDismiss()
                after()
            }
        }
    }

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

    val blockUpwardPull = rememberNoUpwardPullNestedScroll()
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        ModalBottomSheet(
            onDismissRequest = { if (!closing) onDismiss() },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        ) {
            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .nestedScroll(blockUpwardPull)
                        .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AccentIcon(AppIcons.Routing, Accent.PRIMARY, 42.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                if (isNew) tr("Новое правило", "Add rule") else tr("Редактировать правило", "Edit rule"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                tr("Срабатывает при совпадении всех заполненных полей", "Matches when every filled-in field matches"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                        IconButton(onClick = { dismissSmooth() }, shapes = IconButtonDefaults.shapes()) {
                            AppIcon(AppIcons.Close, contentDescription = tr("Закрыть", "Close"), modifier = Modifier.size(20.dp))
                        }
                    }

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
                        )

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
                                        showCheckmark = false,
                                    )
                                }
                                ExpressiveToggleChip(
                                    selected = false,
                                    onClick = { pickingApps = true },
                                    label = tr("Выбрать…", "Choose…"),
                                    showCheckmark = false,
                                )
                            }
                            if (apps.isNotEmpty()) {
                                Text(
                                    tr(
                                        "Для правил по приложениям нужен Android 10 или новее.",
                                        "Application rules require Android 10 or later.",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }

                        MultilineField(
                            label = tr("Домены", "Domains"),
                            value = domains,
                            placeholder = "example.com, geosite:netflix",
                        ) { domains = it }

                        MultilineField(
                            label = tr("IP / CIDR", "IPs / CIDR"),
                            value = ips,
                            placeholder = "1.2.3.0/24, geoip:cn",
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
                                    tr("Дополнительно (порт, TCP/UDP, сниффинг)", "More (port, TCP/UDP, sniffed)"),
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
                                    title = tr("Протоколы (сниффинг)", "Protocols (sniffed)"),
                                    options = SNIFFED_PROTOCOLS.map { it to (it in protocols) },
                                ) { index ->
                                    val value = SNIFFED_PROTOCOLS[index]
                                    protocols = if (value in protocols) protocols - value else protocols + value
                                }
                            }
                        }

                        Text(
                            tr(
                                "Домены: example.com, domain:example.com, keyword:google, geosite:netflix. IP: 1.2.3.0/24, geoip:cn.",
                                "Domains: example.com, domain:example.com, keyword:google, geosite:netflix. IPs: 1.2.3.0/24, geoip:cn.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )

                        if (!draft.hasMatcher) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = scheme.tertiaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    tr(
                                        "Правило без условий ничего не матчит и пропускается.",
                                        "A rule with no conditions matches nothing and is skipped.",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isNew) {
                            FilledTonalButton(
                                onClick = { dismissSmooth { onDelete() } },
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = scheme.errorContainer,
                                    contentColor = scheme.onErrorContainer,
                                ),
                                modifier = Modifier.height(48.dp),
                            ) {
                                AppIcon(AppIcons.Trash, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("Удалить", "Delete"))
                            }
                        }
                        Button(
                            onClick = { dismissSmooth { onSave(draft) } },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Text(
                                if (isNew) tr("Добавить правило", "Add rule") else tr("Сохранить", "Save"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }

    if (pickingApps) {
        AppPickerDialog(
            state = state,
            selection = apps,
            onDismiss = { pickingApps = false },
            onDone = { picked ->
                apps = picked
                pickingApps = false
            },
        )
    }
}

/** Categorized community list picker bottom sheet (matching FiltersSheet & ChainEntrySheet). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CommunityListPickerDialog(
    state: VeilState,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val selected = state.settings.communityLists
    val language = LocalLanguage.current
    val allServices = remember { CommunityCatalog.inCategory(CommunityCategory.SERVICE) }
    val hasUnselectedServices = allServices.any { it.id !in selected }

    var query by remember { mutableStateOf("") }
    var closing by remember { mutableStateOf(false) }

    fun dismissSmooth() {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                onDismiss()
            }
        }
    }

    val needle = query.trim().lowercase()
    val blockUpwardPull = rememberNoUpwardPullNestedScroll()
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        ModalBottomSheet(
            onDismissRequest = { if (!closing) onDismiss() },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        ) {
            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .nestedScroll(blockUpwardPull)
                        .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AccentIcon(AppIcons.Layers, Accent.PRIMARY, 42.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                tr("Готовые списки", "Ready-made lists"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                tr(
                                    "Выберите сервисы или регионы для автоматической маршрутизации",
                                    "Pick services or regions for automatic routing",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { dismissSmooth() }, shapes = IconButtonDefaults.shapes()) {
                            AppIcon(AppIcons.Close, contentDescription = tr("Закрыть", "Close"), modifier = Modifier.size(20.dp))
                        }
                    }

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
                        shape = RoundedCornerShape(18.dp),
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
                                val cached = state.community.communityCache[list.id]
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
                                                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                            val meta = when {
                                                downloading -> tr("Загружается…", "Downloading…")
                                                cached != null && !cached.isEmpty -> tr("${cached.entryCount} записей", "${cached.entryCount} entries")
                                                else -> null
                                            }
                                            if (meta != null) {
                                                Text(
                                                    meta,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (checked) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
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
                                Text(tr("Все сервисы", "All services"))
                            }
                        }
                        Button(
                            onClick = { dismissSmooth() },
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
        }
    }
}

/** Templates & import bottom sheet matching FiltersSheet & ChainEntrySheet. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RuleTemplatesSheet(
    coreAvailable: Boolean,
    onAddRule: (RoutingRule) -> Unit,
    onImportSmartRules: () -> Unit,
    onOpenImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var closing by remember { mutableStateOf(false) }

    fun dismissSmooth(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                onDismiss()
                after()
            }
        }
    }

    val templates = remember { dev.local.veil.core.RuleTemplatesCatalog.all }
    val blockUpwardPull = rememberNoUpwardPullNestedScroll()
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        ModalBottomSheet(
            onDismissRequest = { if (!closing) onDismiss() },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        ) {
            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .nestedScroll(blockUpwardPull)
                        .verticalScroll(rememberScrollState(), overscrollEffect = null)
                        .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AccentIcon(AppIcons.Bolt, Accent.PRIMARY, 42.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                tr("Шаблоны правил", "Rule templates"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                tr("Готовые заготовки и импорт из ядра / Happ", "Ready-made templates and core / Happ import"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { dismissSmooth() }, shapes = IconButtonDefaults.shapes()) {
                            AppIcon(AppIcons.Close, contentDescription = tr("Закрыть", "Close"), modifier = Modifier.size(20.dp))
                        }
                    }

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
                                        title = tr("Умные правила ядра (RU)", "Core smart rules (RU)"),
                                        subtitle = tr("Автоматический набор правил для РФ", "Built-in smart routing preset for RU"),
                                        icon = AppIcons.Bolt,
                                        onClick = { dismissSmooth { onImportSmartRules() } },
                                    )
                                },
                                {
                                    SegmentAction(
                                        title = tr("Импорт из Happ / JSON…", "Import from Happ / JSON…"),
                                        subtitle = tr("Вставить ссылку happ://routing или JSON", "Paste a happ://routing link or JSON"),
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
    }
}

/** Happ / JSON routing import bottom sheet. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HappImportSheet(
    onImport: (String, onDone: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var input by remember { mutableStateOf("") }
    var closing by remember { mutableStateOf(false) }

    fun dismissSmooth() {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                onDismiss()
            }
        }
    }

    val blockUpwardPull = rememberNoUpwardPullNestedScroll()
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        ModalBottomSheet(
            onDismissRequest = { if (!closing) onDismiss() },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        ) {
            CompositionLocalProvider(LocalOverscrollFactory provides null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .nestedScroll(blockUpwardPull)
                        .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AccentIcon(AppIcons.Download, Accent.PRIMARY, 42.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                tr("Импорт правил", "Import rules"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                tr("Ссылка happ://routing/... или JSON", "happ://routing/... link or JSON"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { dismissSmooth() }, shapes = IconButtonDefaults.shapes()) {
                            AppIcon(AppIcons.Close, contentDescription = tr("Закрыть", "Close"), modifier = Modifier.size(20.dp))
                        }
                    }

                    OutlinedTextField(
                        colors = veilFieldColors(),
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("happ://routing/…  /  { \"rules\": […] }") },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Button(
                        enabled = input.isNotBlank(),
                        onClick = { onImport(input) { dismissSmooth() } },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text(
                            tr("Импортировать", "Import"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
