package dev.local.veil.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ConnectionStyle
import dev.local.veil.core.ListGrouping
import dev.local.veil.core.NodeFacets
import dev.local.veil.core.PingMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveFiltersStrip(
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
            ExpressiveToggleChip(
                selected = true,
                onClick = onToggleAlive,
                label = tr("Ответившие", "Alive"),
                trailingIcon = AppIcons.Close,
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
            )
        }
        tags.sorted().forEach { tag ->
            ExpressiveToggleChip(
                selected = true,
                onClick = { onToggleTag(tag) },
                label = tag,
                trailingIcon = AppIcons.Close,
            )
        }
        TextButton(onClick = onClear) {
            Text(tr("Сбросить", "Clear"), style = MaterialTheme.typography.labelMedium, color = colors.primary)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun FiltersSheet(
    state: VeilState,
    byPing: Boolean,
    aliveOnly: Boolean,
    grouping: ListGrouping,
    connectionStyle: ConnectionStyle,
    countries: Set<String>,
    availableCountries: List<String>,
    tags: Set<String>,
    availableTags: List<String>,
    russian: Boolean,
    onSort: (Boolean) -> Unit,
    onGrouping: (ListGrouping) -> Unit,
    onConnectionStyle: (ConnectionStyle) -> Unit,
    onAliveOnly: (Boolean) -> Unit,
    onCountry: (String) -> Unit,
    onTag: (String) -> Unit,
    onClearFilters: () -> Unit,
    onDismiss: () -> Unit,
) {
    val canClear = aliveOnly || countries.isNotEmpty() || tags.isNotEmpty() || grouping != ListGrouping.SUBSCRIPTION
    val pingModes = remember { PingMode.entries }

    VeilBottomSheet(onDismiss = onDismiss) { dismissSmooth ->
        SheetHeader(
            title = tr("Вид и фильтры", "View & filters"),
            icon = AppIcons.Tuning,
            onClose = { dismissSmooth {} },
            trailing = if (canClear) {
                {
                    TextButton(onClick = {
                        onGrouping(ListGrouping.SUBSCRIPTION)
                        onClearFilters()
                    }) {
                        Text(tr("Сбросить", "Clear"))
                    }
                }
            } else null,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState(), overscrollEffect = null),
            verticalArrangement = Arrangement.spacedBy(14.dp),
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!state.isTv) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetSectionLabel(tr("Кнопка подключения", "Connection button"))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ConnectionStyle.entries.forEach { option ->
                            ExpressiveToggleChip(
                                selected = connectionStyle == option,
                                onClick = { onConnectionStyle(option) },
                                label = connectionStyleLabel(option),
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetSectionLabel(tr("Группировка", "Group by"))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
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
                        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                        maxLines = 1,
                    )
                }
                AnimatedVisibility(
                    visible = state.settings.pingMode.usesProxy,
                    enter = expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                    exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                ) {
                    SegmentedGroup(
                        rows = listOf {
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
                        },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
internal fun SheetSectionLabel(text: String) {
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
