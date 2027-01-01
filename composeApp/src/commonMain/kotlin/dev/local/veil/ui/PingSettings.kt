package dev.local.veil.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.local.veil.core.DEFAULT_PING_URL
import dev.local.veil.core.PING_CONCURRENCY_OPTIONS
import dev.local.veil.core.PING_TIMEOUT_OPTIONS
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
                        "Считать второй запрос без рукопожатия",
                        "Time the second request, skipping handshake",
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
        add {
            SegmentChoice(
                title = tr("Таймаут пинга", "Ping timeout"),
                subtitle = tr("Сколько ждать ответ каждого сервера", "Maximum wait time per server"),
                options = PING_TIMEOUT_OPTIONS.map { sec ->
                    SegmentOption(
                        label = if (sec == 0) tr("Авто", "Auto") else tr("$sec с", "${sec}s"),
                        selected = state.settings.pingTimeoutSeconds == sec,
                    ) { state.ping.setPingTimeoutSeconds(sec) }
                },
                icon = AppIcons.Clock,
                segmented = true,
            )
        }
        add {
            SegmentChoice(
                title = tr("Параллельные проверки", "Concurrent tests"),
                subtitle = tr("Сколько серверов проверять одновременно", "Servers tested at the same time"),
                options = PING_CONCURRENCY_OPTIONS.map { count ->
                    SegmentOption(
                        label = count.toString(),
                        selected = state.settings.pingConcurrency == count,
                    ) { state.ping.setPingConcurrency(count) }
                },
                icon = AppIcons.Bolt,
                segmented = true,
            )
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
        monospace = true,
        isError = invalid,
        errorText = tr("Введите корректный HTTPS-адрес", "Enter a valid HTTPS URL"),
    )
}
