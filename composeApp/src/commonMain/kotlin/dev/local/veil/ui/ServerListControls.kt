package dev.local.veil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.AppLanguage
import dev.local.veil.core.ListGrouping
import dev.local.veil.core.NodeFacets
import dev.local.veil.core.PingMode
import dev.local.veil.core.ProxyConfig

private val ControlHeight = 44.dp

@Composable
internal fun ServerListControls(
    state: VeilState,
    targets: List<ProxyConfig>,
    byPing: Boolean,
    aliveOnly: Boolean,
    favoritesOnly: Boolean,
    showFavoritesToggle: Boolean,
    onFavoritesOnly: (Boolean) -> Unit,
    grouping: ListGrouping,
    onGrouping: (ListGrouping) -> Unit,
    countries: Set<String>,
    availableCountries: List<String>,
    onCountry: (String) -> Unit,
    tags: Set<String>,
    availableTags: List<String>,
    onTag: (String) -> Unit,
    onSort: (Boolean) -> Unit,
    onAliveOnly: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    showSelectButton: Boolean = false,
    onStartSelect: () -> Unit = {},
) {
    var showFilters by remember { mutableStateOf(false) }
    val narrowingCount = (if (aliveOnly) 1 else 0) + countries.size + tags.size
    val active = byPing || grouping != ListGrouping.SUBSCRIPTION || narrowingCount > 0
    val colors = MaterialTheme.colorScheme
    val russian = LocalLanguage.current == AppLanguage.RU

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showFavoritesToggle) {
                ConnectedChoices(
                    count = 2,
                    selected = if (favoritesOnly) 1 else 0,
                    onSelect = { onFavoritesOnly(it == 1) },
                    modifier = Modifier.weight(1f).height(ControlHeight),
                ) { index ->
                    if (index == 1) {
                        AppIcon(
                            if (favoritesOnly) AppIcons.Favorite else AppIcons.NotFavorite,
                            contentDescription = tr("Избранное", "Favorites"),
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Text(tr("Все", "All"), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Surface(
                onClick = { showFilters = true },
                shape = CircleShape,
                color = if (active) colors.secondaryContainer else colors.surfaceContainerHigh,
                contentColor = if (active) colors.onSecondaryContainer else colors.onSurface,
                modifier = (if (showFavoritesToggle) Modifier else Modifier.weight(1f)).height(ControlHeight).tvFocusRing(CircleShape),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(AppIcons.Tuning, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (narrowingCount > 0) tr("Фильтры · $narrowingCount", "Filters · $narrowingCount")
                        else tr("Вид и фильтры", "View & filters"),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (showSelectButton) {
                Surface(
                    onClick = onStartSelect,
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh,
                    contentColor = colors.onSurface,
                    modifier = Modifier.size(ControlHeight).tvFocusRing(CircleShape),
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        AppIcon(
                            AppIcons.Check,
                            contentDescription = tr("Выбрать несколько", "Select multiple"),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            ServerPingControl(state, targets)
        }

        if (narrowingCount > 0) {
            ActiveFiltersStrip(
                aliveOnly = aliveOnly,
                countries = countries,
                tags = tags,
                russian = russian,
                onToggleAlive = { onAliveOnly(false) },
                onToggleCountry = onCountry,
                onToggleTag = onTag,
                onClear = onClearFilters,
            )
        }
    }

    if (showFilters) {
        FiltersSheet(
            state = state,
            byPing = byPing,
            aliveOnly = aliveOnly,
            grouping = grouping,
            countries = countries,
            availableCountries = availableCountries,
            tags = tags,
            availableTags = availableTags,
            russian = russian,
            onSort = onSort,
            onGrouping = onGrouping,
            onAliveOnly = onAliveOnly,
            onCountry = onCountry,
            onTag = onTag,
            onClearFilters = onClearFilters,
            onDismiss = { showFilters = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveFiltersStrip(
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
        if (aliveOnly) {
            FilterChip(
                selected = true,
                onClick = onToggleAlive,
                shape = CircleShape,
                label = { Text(tr("Ответившие", "Alive"), style = MaterialTheme.typography.labelMedium) },
                trailingIcon = { AppIcon(AppIcons.Close, modifier = Modifier.size(14.dp)) },
            )
        }
        countries.sorted().forEach { code ->
            val flag = NodeFacets.flag(code)
            val label = NodeFacets.countryName(code, russian)
            FilterChip(
                selected = true,
                onClick = { onToggleCountry(code) },
                shape = CircleShape,
                label = { Text(if (flag.isNotEmpty()) "$flag $label" else label, style = MaterialTheme.typography.labelMedium) },
                trailingIcon = { AppIcon(AppIcons.Close, modifier = Modifier.size(14.dp)) },
            )
        }
        tags.sorted().forEach { tag ->
            FilterChip(
                selected = true,
                onClick = { onToggleTag(tag) },
                shape = CircleShape,
                label = { Text(tag, style = MaterialTheme.typography.labelMedium) },
                trailingIcon = { AppIcon(AppIcons.Close, modifier = Modifier.size(14.dp)) },
            )
        }
        TextButton(onClick = onClear) {
            Text(tr("Сбросить", "Clear"), style = MaterialTheme.typography.labelMedium, color = colors.primary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FiltersSheet(
    state: VeilState,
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
    val canClear = byPing || aliveOnly || countries.isNotEmpty() || tags.isNotEmpty() || grouping != ListGrouping.SUBSCRIPTION
    val pingModes = remember { PingMode.entries }

    fun dismissSmooth() {
        scope.launch {
            sheetState.hide()
        }.invokeOnCompletion {
            if (!sheetState.isVisible) onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(bottom = 24.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    tr("Вид и фильтры", "View & filters"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (canClear) {
                    TextButton(onClick = {
                        onSort(false)
                        onGrouping(ListGrouping.SUBSCRIPTION)
                        onClearFilters()
                    }) {
                        Text(tr("Сбросить", "Reset"))
                    }
                }
                IconButton(onClick = { dismissSmooth() }) {
                    AppIcon(AppIcons.Close, contentDescription = tr("Закрыть", "Close"), modifier = Modifier.size(20.dp))
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {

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
                        FilterChip(
                            selected = grouping == option,
                            onClick = { onGrouping(option) },
                            shape = CircleShape,
                            label = { Text(listGroupingLabel(option)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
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
                            FilterChip(
                                selected = code in countries,
                                onClick = { onCountry(code) },
                                shape = CircleShape,
                                label = { Text(if (flag.isNotEmpty()) "$flag $name" else name) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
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
                            FilterChip(
                                selected = tag in tags,
                                onClick = { onTag(tag) },
                                shape = CircleShape,
                                label = { Text(tag) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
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

@Composable
private fun ServerPingControl(state: VeilState, targets: List<ProxyConfig>) {
    val pinging = state.ping.pinging
    val hasRealTargets = targets.any { !it.isPlaceholder }
    val enabled = hasRealTargets || pinging
    val colors = MaterialTheme.colorScheme

    Surface(
        onClick = { if (pinging) state.ping.cancelPing() else state.ping.pingTargets(targets) },
        enabled = enabled,
        shape = RoundedCornerShape(if (pinging) 12.dp else 24.dp),
        color = if (pinging) colors.errorContainer else if (enabled) colors.primary else colors.surfaceContainerHigh,
        contentColor = if (pinging) colors.onErrorContainer else if (enabled) colors.onPrimary else colors.onSurfaceVariant,
        modifier = Modifier.height(ControlHeight).tvFocusRing(CircleShape),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pinging) ExpressiveLoader(diameter = 18.dp, color = colors.onErrorContainer)
            else AppIcon(AppIcons.Stopwatch, modifier = Modifier.size(18.dp))
            Text(
                if (pinging) tr("Стоп", "Stop") else tr("Пинг", "Ping"),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
