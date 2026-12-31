package dev.local.veil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ServiceAccess
import dev.local.veil.core.SpeedtestPhase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

@Composable
internal fun CoreToolsDialogs(state: VeilState) {
    val tools = state.tools

    tools.speedtestServer?.let { server ->
        val progress = tools.speedtestProgress
        val report = tools.speedtestReport
        val error = tools.speedtestError
        AlertDialog(
            onDismissRequest = { tools.dismissSpeedtest() },
            title = { Text(tr("Тест скорости", "Speedtest"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.displayName(server), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (tools.speedtestRunning) {
                        val phaseText = when (progress?.phase) {
                            SpeedtestPhase.PING -> tr("Пинг…", "Measuring ping…")
                            SpeedtestPhase.DOWNLOAD -> tr("Загрузка: ${formatMbps(progress.value)}", "Download: ${formatMbps(progress.value)}")
                            SpeedtestPhase.UPLOAD -> tr("Отдача: ${formatMbps(progress.value)}", "Upload: ${formatMbps(progress.value)}")
                            else -> tr("Поиск ближайшего сервера…", "Finding nearest server…")
                        }
                        Text(phaseText, style = MaterialTheme.typography.bodyMedium)
                        val frac = progress?.fraction?.toFloat()?.coerceIn(0f, 1f)
                        if (frac != null && frac > 0f) {
                            ExpressiveWavyProgress(progress = { frac }, modifier = Modifier.fillMaxWidth())
                        } else {
                            ExpressiveWavyProgress(modifier = Modifier.fillMaxWidth())
                        }
                        progress?.server?.takeIf { it.name.isNotBlank() }?.let { srv ->
                            Text(
                                "${srv.sponsor} (${srv.name}, ${srv.country})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else if (report != null) {
                        Text(
                            "${report.server.sponsor} (${report.server.name}, ${report.server.country})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            tr(
                                "Пинг: ${formatOneDecimal(report.pingMs)} мс (джиттер ${formatOneDecimal(report.jitterMs)} мс)",
                                "Ping: ${formatOneDecimal(report.pingMs)} ms (jitter ${formatOneDecimal(report.jitterMs)} ms)",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            tr("Загрузка: ${formatMbps(report.downloadBps)}", "Download: ${formatMbps(report.downloadBps)}"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            tr("Отдача: ${formatMbps(report.uploadBps)}", "Upload: ${formatMbps(report.uploadBps)}"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    } else if (error != null) {
                        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                if (tools.speedtestRunning) {
                    TextButton(onClick = { tools.cancelSpeedtest() }) { Text(tr("Остановить", "Stop")) }
                } else {
                    TextButton(onClick = { tools.startSpeedtest(server) }) {
                        Text(if (report != null) tr("Запустить снова", "Run again") else tr("Повторить", "Retry"))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { tools.dismissSpeedtest() }) { Text(tr("Закрыть", "Close")) }
            },
        )
    }

    tools.servicesServer?.let { server ->
        AlertDialog(
            onDismissRequest = { tools.dismissServices() },
            title = { Text(tr("Доступность сервисов", "Service availability"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.displayName(server), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (tools.servicesLoading) {
                        Text(tr("Проверяем ChatGPT, Claude и Gemini…", "Checking ChatGPT, Claude and Gemini…"), style = MaterialTheme.typography.bodyMedium)
                        ExpressiveWavyProgress(modifier = Modifier.fillMaxWidth())
                    } else {
                        val map = tools.servicesResult.orEmpty()
                        if (map.isEmpty()) {
                            Text(tr("Не удалось получить ответ от сервера", "Could not get a response from the server"), style = MaterialTheme.typography.bodyMedium)
                        } else {
                            map.entries.forEach { (service, access) ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(service.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    val (label, color) = when (access) {
                                        ServiceAccess.OPEN -> tr("Доступен", "Open") to MaterialTheme.colorScheme.primary
                                        ServiceAccess.BLOCKED -> tr("Заблокирован", "Blocked") to MaterialTheme.colorScheme.error
                                        ServiceAccess.UNKNOWN -> tr("Недоступен", "Unavailable") to MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                                    }
                                    Text(label, style = MaterialTheme.typography.bodyMedium, color = color, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (!tools.servicesLoading) {
                    TextButton(onClick = { tools.checkServices(server) }) {
                        Text(if (tools.servicesResult.orEmpty().isNotEmpty()) tr("Проверить снова", "Check again") else tr("Повторить", "Retry"))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { tools.dismissServices() }) { Text(tr("Закрыть", "Close")) }
            },
        )
    }

    tools.routingInspection?.let { raw ->
        val pretty = remember(raw) {
            runCatching {
                val json = Json { prettyPrint = true }
                json.encodeToString(JsonElement.serializer(), Json.parseToJsonElement(raw))
            }.getOrDefault(raw)
        }
        AlertDialog(
            onDismissRequest = { tools.dismissRoutingInspection() },
            title = { Text(tr("Маршрутизация ядра", "Core routing"), fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(pretty, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = {
                TextButton(onClick = { tools.dismissRoutingInspection() }) { Text(tr("Закрыть", "Close")) }
            },
        )
    }

    if (tools.resolveDialogOpen) {
        var host by remember { mutableStateOf("cloudflare.com") }
        AlertDialog(
            onDismissRequest = { tools.dismissResolveDialog() },
            title = { Text(tr("DNS через туннель", "Tunnel DNS lookup"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text(tr("Домен", "Hostname")) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = veilFieldColors(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (tools.resolveBusy) {
                        ExpressiveWavyProgress(modifier = Modifier.fillMaxWidth())
                    }
                    tools.resolveIp?.let { ip ->
                        Text(ip, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                    }
                    tools.resolveError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = host.isNotBlank() && !tools.resolveBusy, onClick = { tools.resolveHost(host) }) {
                    Text(tr("Проверить", "Resolve"))
                }
            },
            dismissButton = {
                TextButton(onClick = { tools.dismissResolveDialog() }) { Text(tr("Закрыть", "Close")) }
            },
        )
    }
}

private fun formatMbps(bps: Double): String {
    val mbps = (bps * 8.0) / 1_000_000.0
    return "${formatOneDecimal(mbps)} " + tr("Мбит/с", "Mbit/s")
}

private fun formatOneDecimal(value: Double): String {
    val scaled = kotlin.math.round(value * 10.0).toLong()
    val whole = scaled / 10L
    val frac = kotlin.math.abs(scaled % 10L)
    val separator = if (AppLocale.language == dev.local.veil.core.AppLanguage.EN) "." else ","
    return "$whole$separator$frac"
}
