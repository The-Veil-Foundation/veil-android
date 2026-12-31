package dev.local.veil.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.local.veil.core.DEFAULT_PING_URL
import dev.local.veil.core.PingMode
import dev.local.veil.core.ServerSortOrder
import dev.local.veil.core.normalizePingUrl

@Composable
internal fun PingSettings(state: VeilState) {
    val mode = state.settings.pingMode
    val sortOrder = state.settings.serverSortOrder
    val rows = buildList<@Composable () -> Unit> {
        add {
            SegmentChoice(
                title = tr("Сортировка серверов", "Server sorting"),
                options = listOf(
                    SegmentOption(tr("Источник", "Source"), sortOrder == ServerSortOrder.SOURCE) {
                        state.saveSettings(state.settings.copy(serverSortOrder = ServerSortOrder.SOURCE))
                    },
                    SegmentOption(tr("По пингу", "By ping"), sortOrder == ServerSortOrder.PING) {
                        state.saveSettings(state.settings.copy(serverSortOrder = ServerSortOrder.PING))
                    },
                ),
                icon = AppIcons.Sort,
            )
        }
        add {
            SegmentChoice(
                title = tr("Режим пинга", "Ping mode"),
                options = PingMode.entries.map { option ->
                    SegmentOption(option.label, option == mode) { state.ping.choosePingMode(option) }
                },
                icon = AppIcons.Stopwatch,
            )
        }
        if (mode.usesProxy) {
            add {
                SegmentSwitch(
                    title = tr("Мерить по прогретому соединению", "Measure on warm connection"),
                    subtitle = tr(
                        "Запрос уходит дважды, в счёт идёт второй, уже без рукопожатия. Выключено: один запрос со всем прогревом, как при первом открытии сайта.",
                        "Sends two requests and measures the second without handshake. Off: a single request including connection setup.",
                    ),
                    checked = state.settings.pingWarm,
                    onCheckedChange = state.ping::setPingWarm,
                    icon = AppIcons.Bolt,
                )
            }
            add {
                PingUrlInput(state.settings.pingUrl, state.ping::setPingUrl)
            }
        }
    }

    SettingsGroup(
        title = tr("Пинг", "Ping"),
        icon = AppIcons.Stopwatch,
        rows = rows,
    )
}

@Composable
private fun PingUrlInput(stored: String, onCommit: (String) -> Unit) {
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
        label = tr("URL для проверки", "Test URL"),
        icon = AppIcons.Link,
        textStyle = MaterialTheme.typography.bodyMedium,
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
