package dev.local.veil.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
private fun LogSeverity?.filterLabel(): String = when (this) {
    null -> tr("Любой уровень", "Any level")
    LogSeverity.DEBUG -> tr("Отладка", "Debug")
    LogSeverity.INFO -> tr("Инфо", "Info")
    LogSeverity.WARNING -> tr("Предупреждения", "Warnings")
    LogSeverity.ERROR, LogSeverity.FATAL -> tr("Ошибки", "Errors")
}

@Composable
fun LogsScreen(
    provider: LogProvider,
    modifier: Modifier = Modifier,
    onBulletin: (String) -> Unit = {},
) {
    var source by remember { mutableStateOf(LogSource.ALL) }
    var raw by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var minimum by remember { mutableStateOf<LogSeverity?>(null) }
    var showLevelMenu by remember { mutableStateOf(false) }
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
        Surface(
            color = scheme.surfaceContainerLow,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 12.dp),
        ) {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(scheme.surfaceContainer)
                        .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SearchPill(
                            query = query,
                            onQueryChange = { query = it },
                            placeholder = tr("Поиск по логам…", "Search logs…"),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            enabled = shown.isNotEmpty(),
                            onClick = {
                                clipboard.setText(AnnotatedString(shown.joinToString("\n") { it.text }))
                                copied = true
                                onBulletin(tr("Лог скопирован", "Log copied"))
                            },
                            modifier = Modifier.size(40.dp),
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
                            modifier = Modifier.size(40.dp),
                        ) {
                            AppIcon(
                                AppIcons.Trash,
                                contentDescription = tr("Очистить", "Clear"),
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ExpressiveToggleChip(
                                selected = source == LogSource.ALL,
                                onClick = { source = LogSource.ALL; followed = 0 },
                                label = tr("Все", "All"),
                            )
                            ExpressiveToggleChip(
                                selected = source == LogSource.TUNNEL,
                                onClick = { source = LogSource.TUNNEL; followed = 0 },
                                label = tr("Туннель", "Tunnel"),
                            )
                            ExpressiveToggleChip(
                                selected = source == LogSource.APP,
                                onClick = { source = LogSource.APP; followed = 0 },
                                label = tr("Приложение", "App"),
                            )
                            ExpressiveToggleChip(
                                selected = source == LogSource.CHECKS,
                                onClick = { source = LogSource.CHECKS; followed = 0 },
                                label = tr("Проверки", "Checks"),
                            )
                        }
                        Box {
                            ExpressiveToggleChip(
                                selected = minimum != null,
                                onClick = { showLevelMenu = true },
                                label = minimum?.filterLabel() ?: tr("Уровень", "Level"),
                                leadingIcon = AppIcons.Filter,
                                trailingIcon = AppIcons.ChevronDown,
                            )
                            DropdownMenu(
                                expanded = showLevelMenu,
                                onDismissRequest = { showLevelMenu = false },
                                shape = RoundedCornerShape(18.dp),
                                containerColor = scheme.surfaceContainerHigh,
                            ) {
                                listOf<LogSeverity?>(
                                    null,
                                    LogSeverity.DEBUG,
                                    LogSeverity.INFO,
                                    LogSeverity.WARNING,
                                    LogSeverity.ERROR,
                                ).forEach { level ->
                                    val selected = minimum == level
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                level.filterLabel(),
                                                fontWeight = FontWeight.Medium,
                                                color = if (selected) scheme.primary else scheme.onSurface,
                                            )
                                        },
                                        leadingIcon = {
                                            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                                                if (selected) {
                                                    AppIcon(
                                                        AppIcons.Check,
                                                        tint = scheme.primary,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            minimum = level
                                            showLevelMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (filtering && raw != null) {
                        Text(
                            text = "${shown.size}/${all.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = scheme.outlineVariant.copy(alpha = 0.5f),
                )

                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when {
                        raw == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ExpressiveLoader(diameter = 32.dp)
                        }
                        all.isEmpty() -> Placeholder(
                            when (source) {
                                LogSource.ALL -> tr("Логов пока нет. Они появятся при подключении и работе приложения.", "No logs yet. They appear once the tunnel connects or the app logs events.")
                                LogSource.APP -> tr("Событий приложения пока нет.", "No app events yet.")
                                LogSource.TUNNEL -> tr("Логов пока нет. Они появятся, когда туннель подключится.", "No logs yet. They appear once the tunnel connects.")
                                LogSource.CHECKS -> tr("Логов проверок пока нет. Они появятся после пинга или проверки сервера.", "No check logs yet. Run a ping or server check to see them.")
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
    val color = when (line.severity) {
        LogSeverity.ERROR, LogSeverity.FATAL -> scheme.error
        LogSeverity.WARNING -> scheme.tertiary
        LogSeverity.DEBUG -> scheme.onSurfaceVariant
        else -> scheme.onSurface
    }
    val weight = when (line.severity) {
        LogSeverity.ERROR, LogSeverity.FATAL -> FontWeight.SemiBold
        LogSeverity.WARNING -> FontWeight.Medium
        else -> FontWeight.Normal
    }
    Text(
        line.text,
        style = MaterialTheme.typography.bodySmall.copy(
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        ),
        fontWeight = weight,
        color = color,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 1.dp),
    )
}
