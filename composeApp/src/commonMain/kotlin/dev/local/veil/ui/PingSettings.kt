package dev.local.veil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.local.veil.core.DEFAULT_PING_URL
import dev.local.veil.core.PingMode
import dev.local.veil.core.normalizePingUrl

@Composable
internal fun PingSettings(state: VeilState) {
    val mode = state.settings.pingMode
    val focus = LocalFocusManager.current
    var choosingMode by remember { mutableStateOf(false) }
    var showModeInfo by remember { mutableStateOf(false) }
    val modeLabel = tr("Режим пинга", "Ping mode")
    SettingsGroup(title = tr("Пинг", "Ping"), icon = AppIcons.Stopwatch, rows = listOf({
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(modeLabel, style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = { showModeInfo = true }) {
                        AppIcon(
                            AppIcons.Info,
                            contentDescription = tr("О режимах пинга", "About ping modes"),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Box {
                    TextButton(onClick = {
                        focus.clearFocus()
                        choosingMode = true
                    }) {
                        Text(mode.label)
                        AppIcon(AppIcons.ChevronDown, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = choosingMode, onDismissRequest = { choosingMode = false }) {
                        PingMode.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                leadingIcon = {
                                    Box(Modifier.size(20.dp)) {
                                        if (mode == option) AppIcon(AppIcons.Check, modifier = Modifier.size(20.dp))
                                    }
                                },
                                onClick = {
                                    choosingMode = false
                                    state.choosePingMode(option)
                                },
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                pingModeDetail(mode),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            if (mode.usesProxy) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PingUrlInput(state.settings.pingUrl, state::setPingUrl)
            }
        }
    }))
    if (showModeInfo) {
        AlertDialog(
            onDismissRequest = { showModeInfo = false },
            title = { Text(modeLabel) },
            text = {
                Text(tr(
                    "TCP и ICMP измеряют время до самого сервера. Proxy HEAD и Proxy GET проверяют, как быстро приходит ответ на запрос через этот сервер.",
                    "TCP and ICMP measure the time to reach the server. Proxy HEAD and Proxy GET measure the response time for a request through it.",
                ))
            },
            confirmButton = {
                TextButton(onClick = { showModeInfo = false }) { Text(tr("Понятно", "OK")) }
            },
        )
    }
}

@Composable
private fun PingUrlInput(stored: String, onCommit: (String) -> Unit) {
    val label = tr("URL для проверки", "Test URL")
    val focus = LocalFocusManager.current
    var text by remember(stored) { mutableStateOf(stored.ifBlank { DEFAULT_PING_URL }) }
    var hadFocus by remember { mutableStateOf(false) }
    var invalid by remember(stored) { mutableStateOf(false) }
    val style = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.End,
    )

    fun commit() {
        val normalized = normalizePingUrl(text)
        invalid = normalized == null
        if (normalized != null) {
            text = normalized.ifBlank { DEFAULT_PING_URL }
            onCommit(normalized)
        }
    }

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        BasicTextField(
            value = text,
            onValueChange = {
                text = it
                invalid = false
            },
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.weight(1f)
                .semantics { contentDescription = label }
                .onFocusChanged {
                    if (hadFocus && !it.isFocused) commit()
                    hadFocus = it.isFocused
                },
            decorationBox = { field ->
                Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.CenterEnd) {
                    field()
                }
            },
        )
    }
    if (invalid) {
        Text(
            tr("Введите корректный HTTPS-адрес", "Enter a valid HTTPS URL"),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = 12.dp),
        )
    }
}

private fun pingModeDetail(mode: PingMode): String = when (mode) {
    PingMode.TCP -> tr("Время подключения к порту сервера", "Time to open a connection to the server")
    PingMode.ICMP -> tr("Время ответа на ICMP-запрос", "Round trip of an ICMP echo to the server")
    PingMode.PROXY_HEAD -> tr("Время HEAD-запроса через сервер", "Time for a HEAD request through the server")
    PingMode.PROXY_GET -> tr("Время GET-запроса через сервер", "Time for a GET request through the server")
}
