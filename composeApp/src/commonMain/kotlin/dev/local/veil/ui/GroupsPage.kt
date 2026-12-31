package dev.local.veil.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.AppLanguage
import dev.local.veil.core.GroupKind
import dev.local.veil.core.GroupQuery
import dev.local.veil.core.NodeFacets
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.ServerGroup

private fun formatMemberPreview(names: List<String>, limit: Int): String {
    if (names.isEmpty()) return ""
    val shown = names.take(limit).joinToString(", ")
    val remaining = names.size - limit
    return if (remaining > 0) "$shown +$remaining" else shown
}

/**
 * Server groups editor matching macOS `ServerGroupsEditor.swift`:
 * manual & automatic (GroupQuery) membership, "Fastest" one-tap group,
 * live match preview, and active member picker for Manual selector groups.
 */
@Composable
internal fun GroupsPane(
    state: VeilState,
    scroll: ScrollState = rememberScrollState(),
) {
    val settings = state.settings
    var editing by remember { mutableStateOf<ServerGroup?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deletingGroup by remember { mutableStateOf<ServerGroup?>(null) }

    fun addFastestOfEverything() {
        val group = ServerGroup(
            name = tr("Самый быстрый", "Fastest"),
            kind = GroupKind.URLTEST,
            query = GroupQuery(),
        )
        state.upsertGroup(group)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (settings.groups.isEmpty()) {
            RoutingCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AccentIcon(AppIcons.Structure, Accent.SECONDARY, size = 56.dp)
                    Text(
                        tr("Групп пока нет", "No groups yet"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        tr(
                            "Объедините серверы в одну группу: выбирайте нужный вручную или автоматически по пингу.",
                            "Combine servers into one group: pick a member manually or switch to the fastest automatically.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { creating = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AppIcon(AppIcons.Add, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Добавить группу", "Add group"))
                    }
                    FilledTonalButton(
                        onClick = ::addFastestOfEverything,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AppIcon(AppIcons.Bolt, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Создать «Самый быстрый»", "Create fastest group"))
                    }
                }
            }
        } else {
            settings.groups.forEach { group ->
                val resolved = group.members(state.servers, settings.annotations)
                GroupCard(
                    group = group,
                    resolved = resolved,
                    state = state,
                    onEdit = { editing = group },
                    onDelete = { deletingGroup = group },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { creating = true },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    AppIcon(AppIcons.Add, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Добавить группу", "Add group"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = ::addFastestOfEverything,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    AppIcon(AppIcons.Bolt, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Создать быструю", "Create fastest"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    deletingGroup?.let { group ->
        AlertDialog(
            onDismissRequest = { deletingGroup = null },
            title = { Text(tr("Удалить группу?", "Delete group?"), fontWeight = FontWeight.SemiBold) },
            text = { Text(group.name.ifBlank { tr("Группа", "Group") }) },
            confirmButton = {
                TextButton(onClick = {
                    state.removeGroup(group.id)
                    deletingGroup = null
                }) {
                    Text(tr("Удалить", "Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingGroup = null }) { Text(tr("Отмена", "Cancel")) }
            },
        )
    }

    if (creating || editing != null) {
        val group = editing ?: ServerGroup()
        GroupEditorDialog(
            state = state,
            initial = group,
            isNew = creating,
            onDismiss = { creating = false; editing = null },
            onSave = { saved ->
                state.upsertGroup(saved)
                creating = false
                editing = null
            },
            onDelete = {
                state.removeGroup(group.id)
                creating = false
                editing = null
            },
        )
    }
}

@Composable
private fun GroupCard(
    group: ServerGroup,
    resolved: List<ProxyConfig>,
    state: VeilState,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    RoutingCard(onClick = onEdit) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AccentIcon(
                if (group.kind == GroupKind.URLTEST) AppIcons.Bolt else AppIcons.Structure,
                if (group.kind == GroupKind.URLTEST) Accent.PRIMARY else Accent.SECONDARY,
                size = 40.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    group.name.ifBlank { tr("Группа", "Group") },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tone = if (resolved.isEmpty()) scheme.error else scheme.onSurfaceVariant
                    Text(
                        groupKindTitle(group.kind),
                        style = MaterialTheme.typography.bodySmall,
                        color = tone,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        tr(
                            "${resolved.size} ${ruPlural(resolved.size.toLong(), "сервер", "сервера", "серверов")}",
                            if (resolved.size == 1) "1 server" else "${resolved.size} servers",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = tone,
                        maxLines = 1,
                    )
                    if (group.isAutomatic) {
                        Text(
                            tr("Авто", "Auto"),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.primary,
                            maxLines = 1,
                        )
                    }
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                AppIcon(AppIcons.Trash, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
            AppIcon(AppIcons.ChevronRight, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }

        if (resolved.isNotEmpty()) {
            Text(
                formatMemberPreview(resolved.map { state.displayName(it) }, limit = 5),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupEditorDialog(
    state: VeilState,
    initial: ServerGroup,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ServerGroup) -> Unit,
    onDelete: () -> Unit,
) {
    val servers = state.servers
    val annotations = state.settings.annotations
    val subscriptions = state.orderedSubscriptions
    val isRu = LocalLanguage.current == AppLanguage.RU

    var name by remember { mutableStateOf(initial.name) }
    var kind by remember { mutableStateOf(initial.kind) }
    var automatic by remember { mutableStateOf(initial.query != null) }
    var memberIds by remember { mutableStateOf(initial.memberIds) }
    var selectedId by remember { mutableStateOf(initial.selectedId) }
    var query by remember { mutableStateOf(initial.query ?: GroupQuery()) }
    var search by remember { mutableStateOf("") }
    var showAllActiveMembers by remember { mutableStateOf(false) }

    val draft = initial.copy(
        name = name.trim(),
        kind = kind,
        memberIds = if (automatic) emptyList() else memberIds,
        selectedId = selectedId,
        query = if (automatic) query else null,
    )
    val resolvedMembers = draft.members(servers, annotations)

    val countriesInUse = remember(servers, annotations) {
        servers.mapNotNull { s ->
            val label = annotations[s.id]?.nameOverride?.ifBlank { null } ?: s.name
            NodeFacets.country(label, s.proto)
        }.distinct().sorted()
    }
    val tagsInUse = remember(annotations) {
        annotations.values.flatMap { it.tags }.distinct().sorted()
    }
    val protocolsInUse = remember(servers) {
        servers.map { it.proto }.distinct()
    }

    EditorDialog(
        title = if (isNew) tr("Новая группа", "New group") else tr("Редактировать группу", "Edit group"),
        onDismiss = onDismiss,
        onDelete = if (isNew) null else onDelete,
        saveLabel = if (isNew) tr("Создать группу", "Create group") else tr("Сохранить", "Save"),
        icon = AppIcons.Structure,
        onSave = {
            val validSelected = selectedId?.takeIf { id -> resolvedMembers.any { it.id == id } }
            onSave(draft.copy(selectedId = validSelected))
        },
    ) {
        OutlinedTextField(
            colors = veilFieldColors(),
            value = name,
            onValueChange = { name = it },
            label = { Text(tr("Название", "Name")) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        ChipRow(
            title = tr("Режим", "Mode"),
            options = GroupKind.entries.map { groupKindTitle(it) to (kind == it) },
        ) { index -> kind = GroupKind.entries[index] }

        ChipRow(
            title = tr("Участники", "Members"),
            options = listOf(
                tr("Вручную", "Manual") to !automatic,
                tr("Автоматически", "Automatic") to automatic,
            ),
        ) { index -> automatic = index == 1 }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

        if (automatic) {
            if (subscriptions.isNotEmpty()) {
                ChipRow(
                    title = tr("Источники", "Sources"),
                    options = subscriptions.map { sub ->
                        sub.displayName to (sub.url in query.sourceIds)
                    },
                ) { index ->
                    val url = subscriptions[index].url
                    val next = if (url in query.sourceIds) query.sourceIds - url else query.sourceIds + url
                    query = query.copy(sourceIds = next)
                }
            }

            if (countriesInUse.isNotEmpty()) {
                ChipRow(
                    title = tr("Страна", "Country"),
                    options = countriesInUse.map { code ->
                        "${NodeFacets.flag(code)} ${NodeFacets.countryName(code, isRu)}" to (code in query.countries)
                    },
                ) { index ->
                    val code = countriesInUse[index]
                    val next = if (code in query.countries) query.countries - code else query.countries + code
                    query = query.copy(countries = next)
                }
            }

            if (tagsInUse.isNotEmpty()) {
                ChipRow(
                    title = tr("Теги", "Tags"),
                    options = tagsInUse.map { tag -> tag to (tag in query.tags) },
                ) { index ->
                    val tag = tagsInUse[index]
                    val next = if (tag in query.tags) query.tags - tag else query.tags + tag
                    query = query.copy(tags = next)
                }
            }

            if (protocolsInUse.isNotEmpty()) {
                ChipRow(
                    title = tr("Протокол", "Protocol"),
                    options = protocolsInUse.map { proto -> proto.displayName to (proto in query.protocols) },
                ) { index ->
                    val proto = protocolsInUse[index]
                    val next = if (proto in query.protocols) query.protocols - proto else query.protocols + proto
                    query = query.copy(protocols = next)
                }
            }

            OutlinedTextField(
                colors = veilFieldColors(),
                value = query.nameContains,
                onValueChange = { query = query.copy(nameContains = it) },
                label = { Text(tr("Имя содержит", "Name contains")) },
                placeholder = { Text(tr("Любое", "Any")) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .toggleable(
                        value = !query.excludeHidden,
                        role = Role.Switch,
                        onValueChange = { query = query.copy(excludeHidden = !it) },
                    )
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    tr("Включая скрытые серверы", "Include hidden servers"),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = !query.excludeHidden, onCheckedChange = null)
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        tr(
                            "Подходит серверов: ${resolvedMembers.size}",
                            if (resolvedMembers.size == 1) "1 matching server" else "${resolvedMembers.size} matching servers",
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (resolvedMembers.isEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                    if (resolvedMembers.isNotEmpty()) {
                        Text(
                            formatMemberPreview(resolvedMembers.map { state.displayName(it) }, limit = 6),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            if (servers.isEmpty()) {
                Text(
                    tr("Сначала добавьте сервер.", "Add a server first."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        colors = veilFieldColors(),
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text(tr("Поиск серверов…", "Search servers…")) },
                        leadingIcon = { AppIcon(AppIcons.Search, modifier = Modifier.size(18.dp)) },
                        trailingIcon = if (search.isNotEmpty()) {
                            {
                                IconButton(onClick = { search = "" }) {
                                    AppIcon(AppIcons.Close, modifier = Modifier.size(16.dp))
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            memberIds = if (memberIds.size == servers.size) emptyList() else servers.map { it.id }
                        },
                    ) {
                        Text(if (memberIds.size == servers.size) tr("Сбросить", "Clear") else tr("Все", "All"))
                    }
                }
                val filtered = servers.filter { s ->
                    search.isBlank() || state.displayName(s).contains(search, ignoreCase = true) ||
                        s.address.contains(search, ignoreCase = true)
                }
                Column(
                    modifier = Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState(), overscrollEffect = null),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    filtered.forEach { server ->
                        val checked = server.id in memberIds
                        val scheme = MaterialTheme.colorScheme
                        Surface(
                            onClick = {
                                memberIds = if (checked) memberIds - server.id else memberIds + server.id
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (checked) scheme.primaryContainer else scheme.surfaceContainerLow,
                            contentColor = if (checked) scheme.onPrimaryContainer else scheme.onSurface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        state.displayName(server),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        server.endpoint,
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
        }

        if (kind == GroupKind.SELECTOR && resolvedMembers.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            val cap = 8
            val shownMembers = if (showAllActiveMembers || resolvedMembers.size <= cap) {
                resolvedMembers
            } else {
                val base = resolvedMembers.take(cap)
                val active = resolvedMembers.firstOrNull { it.id == selectedId }
                if (active != null && active !in base) base + active else base
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    tr("Активный участник", "Active member"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExpressiveToggleChip(
                        selected = selectedId == null || resolvedMembers.none { it.id == selectedId },
                        onClick = { selectedId = null },
                        label = tr("Первый участник", "First member"),
                    )
                    shownMembers.forEach { server ->
                        ExpressiveToggleChip(
                            selected = selectedId == server.id,
                            onClick = { selectedId = server.id },
                            label = state.displayName(server),
                        )
                    }
                    if (!showAllActiveMembers && resolvedMembers.size > shownMembers.size) {
                        ExpressiveToggleChip(
                            selected = false,
                            onClick = { showAllActiveMembers = true },
                            label = tr("Показать ещё (${resolvedMembers.size - shownMembers.size})", "Show more (${resolvedMembers.size - shownMembers.size})"),
                        )
                    }
                }
            }
        }
    }
}
