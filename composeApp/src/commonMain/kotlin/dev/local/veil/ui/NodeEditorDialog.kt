package dev.local.veil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.local.veil.core.NodeRepresentation
import dev.local.veil.core.ProxyConfig
import kotlinx.coroutines.launch

private fun kindTitle(kind: NodeRepresentation.Kind): String = when (kind) {
    NodeRepresentation.Kind.WIREGUARD -> tr("Конфиг WireGuard", "WireGuard config")
    NodeRepresentation.Kind.JSON -> "JSON"
    NodeRepresentation.Kind.LINK -> tr("Ссылка", "Share link")
}

@Composable
internal fun NodeEditorDialog(
    state: VeilState,
    server: ProxyConfig,
    editable: Boolean,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val kinds = remember(server) { NodeRepresentation.kinds(server) }
    var kind by remember(server) { mutableStateOf(kinds.first()) }
    var text by remember(server) { mutableStateOf(NodeRepresentation.text(kinds.first(), server)) }
    var message by remember { mutableStateOf<String?>(null) }
    var bad by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }

    fun parsed(): ProxyConfig? = try {
        NodeRepresentation.parse(kind, text, server)
    } catch (e: NodeRepresentation.Failure) {
        message = tr(e.ru, e.en); bad = true; null
    } catch (e: Exception) {
        message = e.message ?: e.toString(); bad = true; null
    }

    suspend fun check(): ProxyConfig? {
        val node = parsed() ?: return null
        checking = true
        val outcome = state.checkNode(node)
        checking = false
        return when (outcome) {
            VeilState.NodeCheck.Ok -> {
                message = tr("Конфигурация корректна.", "Configuration is valid."); bad = false; node
            }
            is VeilState.NodeCheck.Failed -> {
                message = outcome.message; bad = true; null
            }

            VeilState.NodeCheck.Unavailable -> {
                message = tr("Проверка недоступна.", "Validation unavailable."); bad = false; node
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        state.displayName(server),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        modifier = Modifier.tvFocusRing(CircleShape),
                        onClick = {
                            clipboard.setText(AnnotatedString(text))
                            state.showBulletin(tr("Скопировано", "Copied"), BulletinKind.SUCCESS)
                        },
                    ) {
                        AppIcon(AppIcons.Copy, contentDescription = tr("Копировать", "Copy"), modifier = Modifier.size(20.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    kinds.forEach { option ->
                        ExpressiveToggleChip(
                            selected = kind == option,
                            onClick = {
                                kind = option
                                text = NodeRepresentation.text(option, server)
                                message = null
                            },
                            label = kindTitle(option),
                            modifier = Modifier.tvFocusRing(RoundedCornerShape(12.dp)),
                        )
                    }
                }
                if (editable) {
                    OutlinedTextField(
                        colors = veilFieldColors(),
                        value = text,
                        onValueChange = { text = it },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(min = 120.dp, max = 360.dp),
                    )
                } else {
                    val textScroll = rememberScrollState()
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(min = 120.dp, max = 360.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                text,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tvKeyScroll(textScroll)
                                    .verticalScroll(textScroll)
                                    .padding(16.dp),
                            )
                        }
                    }
                }
                message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!editable) {
                        TextButton(
                            modifier = Modifier.tvFocusRing(CircleShape),
                            onClick = {
                                state.duplicateToManual(server)
                                onDismiss()
                            },
                        ) { Text(tr("В «Вручную»", "Duplicate to Manual"), maxLines = 1) }
                    }
                    Spacer(Modifier.weight(1f))
                    if (checking) ExpressiveLoader(diameter = 20.dp)
                    if (editable) {
                        TextButton(
                            modifier = Modifier.tvFocusRing(CircleShape),
                            enabled = !checking,
                            onClick = { scope.launch { check() } },
                        ) {
                            Text(tr("Проверить", "Check"), maxLines = 1)
                        }
                        TextButton(modifier = Modifier.tvFocusRing(CircleShape), onClick = onDismiss) {
                            Text(tr("Закрыть", "Close"), maxLines = 1)
                        }
                        Button(
                            modifier = Modifier.tvFocusRing(CircleShape),
                            enabled = !checking,
                            onClick = {
                                scope.launch {
                                    val node = check() ?: return@launch
                                    state.replaceServer(node)
                                    onDismiss()
                                }
                            },
                        ) { Text(tr("Сохранить", "Save"), maxLines = 1) }
                    } else {
                        TextButton(modifier = Modifier.tvFocusRing(CircleShape), onClick = onDismiss) {
                            Text(tr("Закрыть", "Close"), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TextDialog(
    title: String,
    initial: String,
    placeholder: String,
    hint: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    colors = veilFieldColors(),
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hint.isNotBlank()) {
                    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(value) }) { Text(tr("Сохранить", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) } },
    )
}
