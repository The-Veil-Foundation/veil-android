package dev.local.veil.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.local.veil.core.AppLog
import dev.local.veil.core.LogFilter
import dev.local.veil.core.LogLine
import dev.local.veil.core.LogSeverity
import dev.local.veil.core.SecretRedactor
import dev.local.veil.platform.LogProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class LogSource { ALL, TUNNEL, APP, CHECKS }

@Composable
fun LogsScreen(
    provider: LogProvider,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onBulletin: (String) -> Unit = {},
) {
    var source by remember { mutableStateOf(LogSource.ALL) }
    var raw by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var minimum by remember { mutableStateOf<LogSeverity?>(null) }
    var copied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    suspend fun read(from: LogSource): String =
        when (from) {
            LogSource.ALL -> buildString {
                val tunnel = provider.read().trim()
                val app = AppLog.read().trim()
                val checks = provider.readChecks().trim()
                if (app.isNotEmpty()) append(app)
                if (tunnel.isNotEmpty()) {
                    if (isNotEmpty()) append('\n')
                    append(tunnel)
                }
                if (checks.isNotEmpty()) {
                    if (isNotEmpty()) append('\n')
                    append(checks)
                }
            }
            LogSource.TUNNEL -> provider.read()
            LogSource.APP -> AppLog.read()
            LogSource.CHECKS -> provider.readChecks()
        }

    LaunchedEffect(source) {
        raw = null
        var previous: String? = null
        while (true) {
            val next = read(source)
            if (next != previous) {
                raw = withContext(Dispatchers.Default) {
                    SecretRedactor.redact(LogFilter.withoutAnsi(next))
                }
                previous = next
            }
            delay(500)
        }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1200)
            copied = false
        }
    }

    val all = remember(raw) { LogFilter.parse(raw.orEmpty()) }
    val shown = remember(all, query, minimum) { LogFilter.apply(all, query, minimum) }
    val filtering = query.isNotBlank() || minimum != null

    val atEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount == 0 || last >= info.totalItemsCount - 2
        }
    }
    var followed by remember { mutableStateOf(0) }
    LaunchedEffect(shown.size, source) {
        if (shown.isNotEmpty() && (atEnd || followed == 0)) {
            listState.scrollToItem(shown.lastIndex)
            followed++
        }
    }

    val scheme = MaterialTheme.colorScheme

    Column(
        modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Unified terminal-style pane matching macOS LogPaneContent.
        Surface(
            color = scheme.surfaceContainerLow,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 12.dp),
        ) {
            Column(Modifier.fillMaxSize()) {
                // Header toolbar: title + count badge + copy/clear actions.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(scheme.surfaceContainer)
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppIcon(
                        AppIcons.Note,
                        modifier = Modifier.size(18.dp),
                        tint = scheme.onSurfaceVariant,
                    )
                    Text(
                        tr("Логи", "Logs"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (filtering) "${shown.size}/${all.size}" else "${all.size}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .background(scheme.surfaceContainerHigh, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        enabled = shown.isNotEmpty(),
                        onClick = {
                            clipboard.setText(AnnotatedString(shown.joinToString("\n") { it.text }))
                            copied = true
                            onBulletin(tr("Лог скопирован", "Log copied"))
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        AppIcon(
                            if (copied) AppIcons.Check else AppIcons.Copy,
                            contentDescription = tr("Копировать", "Copy"),
                            tint = if (copied) scheme.primary else scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        enabled = all.isNotEmpty(),
                        onClick = {
                            when (source) {
                                LogSource.ALL -> {
                                    AppLog.clear()
                                    provider.clear()
                                    provider.clearChecks()
                                }
                                LogSource.APP -> AppLog.clear()
                                LogSource.TUNNEL -> provider.clear()
                                LogSource.CHECKS -> provider.clearChecks()
                            }
                            val requested = source
                            scope.launch {
                                val text = read(requested)
                                val cleaned = withContext(Dispatchers.Default) {
                                    SecretRedactor.redact(LogFilter.withoutAnsi(text))
                                }
                                if (source == requested) raw = cleaned
                            }
                            onBulletin(tr("Лог очищен", "Log cleared"))
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        AppIcon(
                            AppIcons.Trash,
                            contentDescription = tr("Очистить", "Clear"),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Filter & severity row.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(scheme.surfaceContainer)
                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SearchPill(
                        query = query,
                        onQueryChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LevelChip(tr("Все", "All"), minimum == null) { minimum = null }
                        LevelChip("Debug", minimum == LogSeverity.DEBUG) { minimum = LogSeverity.DEBUG }
                        LevelChip("Info", minimum == LogSeverity.INFO) { minimum = LogSeverity.INFO }
                        LevelChip("Warning", minimum == LogSeverity.WARNING) { minimum = LogSeverity.WARNING }
                        LevelChip("Error", minimum == LogSeverity.ERROR) { minimum = LogSeverity.ERROR }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SourceChip(tr("Всё", "All sources"), source == LogSource.ALL) {
                            source = LogSource.ALL
                            followed = 0
                        }
                        SourceChip(tr("Туннель", "Tunnel"), source == LogSource.TUNNEL) {
                            source = LogSource.TUNNEL
                            followed = 0
                        }
                        SourceChip(tr("Приложение", "App"), source == LogSource.APP) {
                            source = LogSource.APP
                            followed = 0
                        }
                        SourceChip(tr("Проверки", "Checks"), source == LogSource.CHECKS) {
                            source = LogSource.CHECKS
                            followed = 0
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = scheme.outlineVariant.copy(alpha = 0.5f),
                )

                // Monospaced scrollable log output with tail follow FAB.
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when {
                        raw == null -> Placeholder(tr("Читаю лог…", "Reading the log…"))
                        all.isEmpty() -> Placeholder(
                            when (source) {
                                LogSource.ALL -> tr("Логов пока нет. Они появятся при подключении и работе приложения.", "No logs yet. They appear once the tunnel connects or the app logs events.")
                                LogSource.APP -> tr("Событий приложения пока нет.", "No app events yet.")
                                LogSource.TUNNEL -> tr("Логов пока нет. Они появятся, когда туннель подключится.", "No logs yet. They appear once the tunnel connects.")
                                LogSource.CHECKS -> tr("Логов пока нет. Их пишет ядро при замере пинга и проверке узлов.", "No logs yet. The core that pings and checks servers writes them.")
                            },
                        )
                        shown.isEmpty() -> Placeholder(tr("Под этот фильтр ничего не подходит.", "Nothing matches this filter."))
                        else -> SelectionContainer {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 8.dp),
                            ) {
                                items(shown, key = { it.index }) { line -> LogRow(line) }
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = shown.isNotEmpty() && !atEnd,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                scope.launch {
                                    if (shown.isNotEmpty()) listState.animateScrollToItem(shown.lastIndex)
                                }
                            },
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                            shape = CircleShape,
                        ) {
                            AppIcon(
                                AppIcons.Down,
                                contentDescription = tr("В конец", "Jump to bottom"),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LevelChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = scheme.primaryContainer,
            selectedLabelColor = scheme.onPrimaryContainer,
        ),
    )
}

@Composable
private fun SourceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = scheme.secondaryContainer,
            selectedLabelColor = scheme.onSecondaryContainer,
        ),
    )
}

@Composable
private fun Placeholder(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LogRow(line: LogLine) {
    val scheme = MaterialTheme.colorScheme
    val accent = when (line.severity) {
        LogSeverity.ERROR, LogSeverity.FATAL -> scheme.error
        LogSeverity.WARNING -> scheme.tertiary
        else -> Color.Transparent
    }
    val color = when (line.severity) {
        LogSeverity.ERROR, LogSeverity.FATAL -> scheme.error
        LogSeverity.WARNING -> scheme.onSurface
        LogSeverity.DEBUG -> scheme.onSurfaceVariant
        else -> scheme.onSurface
    }
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp)) {
        Spacer(
            Modifier
                .padding(vertical = 3.dp)
                .width(3.dp)
                .height(14.dp)
                .background(accent, CircleShape),
        )
        Text(
            line.text,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            ),
            fontWeight = if (line.severity == LogSeverity.ERROR || line.severity == LogSeverity.FATAL) FontWeight.SemiBold else FontWeight.Normal,
            color = color,
            modifier = Modifier.padding(start = 8.dp, top = 1.dp, bottom = 1.dp),
        )
    }
}
