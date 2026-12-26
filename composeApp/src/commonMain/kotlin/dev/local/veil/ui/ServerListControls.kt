package dev.local.veil.ui

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.local.veil.core.AppLanguage
import dev.local.veil.core.ListGrouping
import dev.local.veil.core.NodeFacets
import dev.local.veil.core.PingMode
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.Subscription

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveFiltersStrip(
    activeSourceLabel: String? = null,
    onClearSource: () -> Unit = {},
    aliveOnly: Boolean,
    countries: Set<String>,
    tags: Set<String>,
    russian: Boolean,
    onToggleAlive: () -> Unit,
    onToggleCountry: (String) -> Unit,
    onToggleTag: (String) -> Unit,
    onClear: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (activeSourceLabel != null) {
            ExpressiveToggleChip(
                selected = true,
                onClick = onClearSource,
                label = activeSourceLabel,
                trailingIcon = AppIcons.Close,
                showCheckmark = false,
            )
        }
        if (aliveOnly) {
            ExpressiveToggleChip(
                selected = true,
                onClick = onToggleAlive,
                label = tr("Ответившие", "Alive"),
                trailingIcon = AppIcons.Close,
                showCheckmark = false,
            )
        }
        countries.sorted().forEach { code ->
            val flag = NodeFacets.flag(code)
            val label = NodeFacets.countryName(code, russian)
            ExpressiveToggleChip(
                selected = true,
                onClick = { onToggleCountry(code) },
                label = if (flag.isNotEmpty()) "$flag $label" else label,
                trailingIcon = AppIcons.Close,
                showCheckmark = false,
            )
        }
        tags.sorted().forEach { tag ->
            ExpressiveToggleChip(
                selected = true,
                onClick = { onToggleTag(tag) },
                label = tag,
                trailingIcon = AppIcons.Close,
                showCheckmark = false,
            )
        }
        TextButton(onClick = onClear) {
            Text(tr("Сбросить", "Clear"), style = MaterialTheme.typography.labelMedium, color = colors.primary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun FiltersSheet(
    state: VeilState,
    subscriptions: List<Subscription> = emptyList(),
    hasManualServers: Boolean = false,
    activeSourceKey: String? = null,
    manualSourceKey: String = "__manual__",
    onSelectSource: (String?) -> Unit = {},
    byPing: Boolean,
    aliveOnly: Boolean,
    grouping: ListGrouping,
    countries: Set<String>,
    availableCountries: List<String>,
    tags: Set<String>,
    availableTags: List<String>,
    russian: Boolean,
    onSort: (Boolean) -> Unit,
    onGrouping: (ListGrouping) -> Unit,
    onAliveOnly: (Boolean) -> Unit,
    onCountry: (String) -> Unit,
    onTag: (String) -> Unit,
    onClearFilters: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val canClear = activeSourceKey != null || byPing || aliveOnly || countries.isNotEmpty() || tags.isNotEmpty() || grouping != ListGrouping.SUBSCRIPTION
    val pingModes = remember { PingMode.entries }

    var closing by remember { mutableStateOf(false) }

    fun dismissSmooth() {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                onDismiss()
            }
        }
    }

    val blockUpwardPull = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = if (available.y < 0f) Offset(0f, available.y) else Offset.Zero

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity = if (available.y < 0f) Velocity(0f, available.y) else Velocity.Zero
        }
    }

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
    ModalBottomSheet(
        onDismissRequest = { if (!closing) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
    ) {
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Column(
            Modifier
                .fillMaxWidth()
                .nestedScroll(blockUpwardPull)
                .verticalScroll(rememberScrollState(), overscrollEffect = null)
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AccentIcon(AppIcons.Tuning, Accent.PRIMARY, 40.dp)
                Text(
                    tr("Вид и фильтры", "View & filters"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (canClear) {
                    TextButton(onClick = {
                        onSelectSource(null)
                        onSort(false)
                        onGrouping(ListGrouping.SUBSCRIPTION)
                        onClearFilters()
                    }) {
                        Text(tr("Сбросить", "Reset"))
                    }
                }
                IconButton(onClick = { dismissSmooth() }, shapes = IconButtonDefaults.shapes()) {
                    AppIcon(AppIcons.Close, contentDescription = tr("Закрыть", "Close"), modifier = Modifier.size(20.dp))
                }
            }

            if (subscriptions.size + (if (hasManualServers) 1 else 0) > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetSectionLabel(tr("Источники", "Sources"))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ExpressiveToggleChip(
                            selected = activeSourceKey == null,
                            onClick = { onSelectSource(null) },
                            label = tr("Все", "All"),
                        )
                        subscriptions.forEach { sub ->
                            ExpressiveToggleChip(
                                selected = activeSourceKey == sub.url,
                                onClick = { onSelectSource(sub.url) },
                                label = sub.displayName,
                            )
                        }
                        if (hasManualServers) {
                            ExpressiveToggleChip(
                                selected = activeSourceKey == manualSourceKey,
                                onClick = { onSelectSource(manualSourceKey) },
                                label = tr("Вручную", "Manual"),
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetSectionLabel(tr("Сортировка", "Sort"))
                ConnectedChoices(
                    count = 2,
                    selected = if (byPing) 1 else 0,
                    onSelect = { onSort(it == 1) },
                    modifier = Modifier.fillMaxWidth(),
                ) { index ->
                    Text(
                        if (index == 0) tr("Источник", "Source order") else tr("По пингу", "By ping"),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetSectionLabel(tr("Группировка", "Group by"))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ListGrouping.entries.forEach { option ->
                        ExpressiveToggleChip(
                            selected = grouping == option,
                            onClick = { onGrouping(option) },
                            label = listGroupingLabel(option),
                        )
                    }
                }
            }

            SegmentedGroup(
                rows = listOf {
                    SegmentSwitch(
                        title = tr("Только ответившие", "Alive only"),
                        subtitle = tr("Скрыть серверы без ответа на пинг", "Hide servers that did not respond to ping"),
                        checked = aliveOnly,
                        onCheckedChange = onAliveOnly,
                        icon = AppIcons.Check,
                    )
                },
            )

            if (availableCountries.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetSectionLabel(tr("Страны", "Countries"))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        availableCountries.forEach { code ->
                            val flag = NodeFacets.flag(code)
                            val name = NodeFacets.countryName(code, russian)
                            ExpressiveToggleChip(
                                selected = code in countries,
                                onClick = { onCountry(code) },
                                label = if (flag.isNotEmpty()) "$flag $name" else name,
                            )
                        }
                    }
                }
            }

            if (availableTags.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetSectionLabel(tr("Теги", "Tags"))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        availableTags.forEach { tag ->
                            ExpressiveToggleChip(
                                selected = tag in tags,
                                onClick = { onTag(tag) },
                                label = tag,
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetSectionLabel(tr("Режим пинга", "Ping mode"))
                ConnectedChoices(
                    count = pingModes.size,
                    selected = pingModes.indexOf(state.settings.pingMode).coerceAtLeast(0),
                    onSelect = { state.ping.choosePingMode(pingModes[it]) },
                    modifier = Modifier.fillMaxWidth(),
                ) { index ->
                    Text(
                        when (pingModes[index]) {
                            PingMode.TCP -> "TCP"
                            PingMode.ICMP -> "ICMP"
                            PingMode.PROXY_HEAD -> "HEAD"
                            PingMode.PROXY_GET -> "GET"
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }
        }
    }
    }
}

@Composable
private fun SheetSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp),
    )
}

internal fun listGroupingLabel(grouping: ListGrouping): String = when (grouping) {
    ListGrouping.SUBSCRIPTION -> tr("Подписка", "Subscription")
    ListGrouping.TAG -> tr("Тег", "Tag")
    ListGrouping.COUNTRY -> tr("Страна", "Country")
    ListGrouping.PROTOCOL -> tr("Протокол", "Protocol")
    ListGrouping.NONE -> tr("Без групп", "None")
}
