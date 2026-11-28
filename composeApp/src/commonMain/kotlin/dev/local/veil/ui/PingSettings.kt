package dev.local.veil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.local.veil.core.DEFAULT_PING_URL
import dev.local.veil.core.PingMode
import dev.local.veil.core.normalizePingUrl

@Composable
internal fun PingSettings(state: VeilState) {
    val mode = state.settings.pingMode
    val focus = LocalFocusManager.current
    var choosingMode by remember { mutableStateOf(false) }
    val modeLabel = tr("Режим пинга", "Ping mode")
    SettingsGroup(title = tr("Пинг", "Ping"), icon = AppIcons.Stopwatch, rows = listOf({
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    modeLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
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
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
            if (mode.usesProxy) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PingUrlInput(state.settings.pingUrl, state::setPingUrl)
            }
        }
    }))
}

@Composable
private fun PingUrlInput(stored: String, onCommit: (String) -> Unit) {
    val label = tr("URL для проверки", "Test URL")
    var text by remember { mutableStateOf(stored.ifBlank { DEFAULT_PING_URL }) }
    var invalid by remember { mutableStateOf(false) }

    SegmentInput(
        value = text,
        onValueChange = { raw ->
            text = raw
            val normalized = normalizePingUrl(raw)
            invalid = normalized == null
            if (normalized != null) onCommit(normalized)
        },
        label = label,
    )
    if (invalid) {
        Text(
            tr("Введите корректный HTTPS-адрес", "Enter a valid HTTPS URL"),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 28.dp, end = 28.dp, bottom = 12.dp),
        )
    }
}

private fun pingModeDetail(mode: PingMode): String = when (mode) {
    PingMode.TCP -> tr("Время подключения к порту сервера", "Time to open a connection to the server")
    PingMode.ICMP -> tr("Время ответа на ICMP-запрос", "Round trip of an ICMP echo to the server")
    PingMode.PROXY_HEAD -> tr("Время HEAD-запроса через сервер", "Time for a HEAD request through the server")
    PingMode.PROXY_GET -> tr("Время GET-запроса через сервер", "Time for a GET request through the server")
}
