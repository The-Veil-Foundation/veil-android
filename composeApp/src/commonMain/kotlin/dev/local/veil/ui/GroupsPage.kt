package dev.local.veil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.local.veil.core.GroupKind
import dev.local.veil.core.ServerGroup

@Composable
internal fun GroupsPage(state: VeilState, modifier: Modifier, onBack: () -> Unit) {
    val settings = state.settings
    var editing by remember { mutableStateOf<ServerGroup?>(null) }
    var creating by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PageHeader(title = tr("Группы", "Groups"), subtitle = tr("Один выход из нескольких узлов", "One route out of several servers"), onBack = onBack)

        if (settings.groups.isEmpty()) {
            EmptyHint(
                tr("Группа объединяет узлы: «ручной выбор» держит выбранный, ", "A group combines servers: “manual selection” keeps the chosen one, ")
                    + tr("«самый быстрый» замеряет и берёт лучший.", "“fastest” measures and picks the best."),
            )
        } else {
            SegmentedGroup(
                rows = settings.groups.map { group ->
                    {
                        SegmentAction(
                            title = group.name.ifBlank { tr("Без имени", "Untitled") },
                            subtitle = "${groupKindTitle(group.kind)} · ${group.members(state.servers).size} " + tr("узлов", "servers"),
                            onClick = { editing = group },
                        )
                    }
                },
            )
        }

        Spacer(Modifier.height(8.dp))
        AddButton(text = tr("Добавить группу", "Add group")) { creating = true }
        Spacer(Modifier.height(20.dp))
    }

    if (creating || editing != null) {
        val group = editing ?: ServerGroup()
        GroupDialog(
            initial = group,
            isNew = creating,
            servers = state.servers,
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
private fun GroupDialog(
    initial: ServerGroup,
    isNew: Boolean,
    servers: List<dev.local.veil.core.ProxyConfig>,
    onDismiss: () -> Unit,
    onSave: (ServerGroup) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var kind by remember { mutableStateOf(initial.kind) }
    var members by remember { mutableStateOf(initial.memberIds.toSet()) }

    EditorDialog(
        title = if (isNew) tr("Новая группа", "New group") else tr("Группа", "Group"),
        onDismiss = onDismiss,
        onDelete = if (isNew) null else onDelete,
        onSave = { onSave(initial.copy(name = name.trim(), kind = kind, memberIds = members.toList())) },
    ) {
        OutlinedTextField(
            colors = veilFieldColors(),
            value = name,
            onValueChange = { name = it },
            label = { Text(tr("Название", "Name")) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        ChipRow(
            title = tr("Тип", "Type"),
            options = GroupKind.entries.map { groupKindTitle(it) to (kind == it) },
        ) { index -> kind = GroupKind.entries[index] }
        Text(tr("Участники", "Members"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        servers.forEach { server ->
            val checked = server.id in members
            SegmentSwitch(
                title = server.name,
                subtitle = server.endpoint,
                checked = checked,
                onCheckedChange = {
                    members = if (it) members + server.id else members - server.id
                },
            )
        }
    }
}
