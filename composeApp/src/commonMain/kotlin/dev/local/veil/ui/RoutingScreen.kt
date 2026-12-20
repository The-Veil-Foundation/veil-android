package dev.local.veil.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.local.veil.core.RoutingPreset

private enum class RoutingPage { HOME, RULES, COMMUNITY, DNS, GROUPS }

@Composable
fun RoutingScreen(
    state: VeilState,
    modifier: Modifier = Modifier,

    homeScroll: ScrollState = rememberScrollState(),
) {
    var page by remember { mutableStateOf(RoutingPage.HOME) }

    PredictiveNavigation(
        page = page,
        previous = if (page != RoutingPage.HOME) RoutingPage.HOME else null,
        onBack = { page = RoutingPage.HOME },
    ) { current ->
        when (current) {
            RoutingPage.HOME -> RoutingHome(state, modifier, homeScroll, onOpen = { page = it })
            RoutingPage.RULES -> RulesPage(state, modifier, onBack = { page = RoutingPage.HOME })
            RoutingPage.COMMUNITY -> CommunityPage(state, modifier, onBack = { page = RoutingPage.HOME })
            RoutingPage.DNS -> DnsPage(state, modifier, onBack = { page = RoutingPage.HOME })
            RoutingPage.GROUPS -> GroupsPage(state, modifier, onBack = { page = RoutingPage.HOME })
        }
    }
}

@Composable
private fun RoutingHome(
    state: VeilState,
    modifier: Modifier,
    scroll: ScrollState,
    onOpen: (RoutingPage) -> Unit,
) {
    val settings = state.settings
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val scheme = MaterialTheme.colorScheme
        val presets = RoutingPreset.selectable
        Surface(
            shape = RoundedCornerShape(32.dp, 32.dp, 12.dp, 12.dp),
            color = scheme.primaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("Режим", "Mode"), style = MaterialTheme.typography.labelLarge)
                    Text(routingPresetTitle(settings.routingPreset), style = MaterialTheme.typography.headlineSmall)
                    Text(routingPresetSubtitle(settings.routingPreset), style = MaterialTheme.typography.bodyMedium)
                }
                AccentIcon(AppIcons.Routing, Accent.SECONDARY, 64.dp)
            }
        }
        ConnectedChoices(
            count = presets.size,
            selected = presets.indexOf(settings.routingPreset),
            onSelect = { state.saveRouting(presets[it], settings.customRules, settings.blockAds) },
        ) { index ->
            val preset = presets[index]
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AppIcon(when (preset) {
                    RoutingPreset.GLOBAL -> AppIcons.Global
                    RoutingPreset.BYPASS_LAN -> AppIcons.Wifi
                    else -> AppIcons.Filter
                }, modifier = Modifier.size(22.dp))
                Text(
                    when (preset) {
                        RoutingPreset.GLOBAL -> tr("Всё", "All")
                        RoutingPreset.BYPASS_LAN -> tr("Кроме LAN", "Except LAN")
                        else -> routingPresetTitle(preset)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        SegmentedGroup(
            modifier = Modifier.padding(top = 8.dp),
            rows = listOf(
                {
                    SegmentSwitch(
                        title = tr("Блокировать рекламу", "Block ads"),
                        subtitle = tr("geosite:category-ads-all (нужны geo-базы)", "geosite:category-ads-all (geo databases required)"),
                        checked = settings.blockAds,
                        onCheckedChange = { state.saveRouting(settings.routingPreset, settings.customRules, it) },
                        icon = AppIcons.Block,
                    )
                },
                {
                    SegmentAction(
                        title = tr("Правила", "Rules") + " · ${settings.customRules.size}",
                        subtitle = tr("Домены, адреса, порты и приложения", "Domains, addresses, ports and apps"),
                        icon = AppIcons.Filter,
                        onClick = { onOpen(RoutingPage.RULES) },
                    )
                },
                {
                    SegmentAction(
                        title = tr("Группы серверов", "Server groups") + " · ${settings.groups.size}",
                        subtitle = tr("Ручной выбор или самый быстрый узел", "Manual pick or the fastest server"),
                        icon = AppIcons.Structure,
                        onClick = { onOpen(RoutingPage.GROUPS) },
                    )
                },
            ),
        )

        CommunityFeature(state = state, onOpen = { onOpen(RoutingPage.COMMUNITY) })

        SettingsGroup(
            title = tr("Геобазы", "Geo databases"),
            icon = AppIcons.Global,
            rows = listOf({
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(settings.geoSource.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            state.geoBusy -> tr("Загружаем геобазы…", "Downloading geo databases…")
                            state.geoError != null -> state.geoError!!
                            state.geoAvailable -> tr("Базы установлены", "Databases installed")
                            else -> tr("Базы не загружены", "Databases not downloaded")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (state.geoBusy) {
                        val progress = state.geoProgress
                        Text(progress?.let { "${it.file} · ${formatBytes(it.bytes)}" } ?: tr("Соединение…", "Connecting…"))
                        val total = progress?.total
                        if (progress != null && total != null) {
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { (progress.bytes.toFloat() / total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Text(
                        tr("GeoIP и GeoSite для геоправил veil-core. Изменения применяются к активному VPN автоматически.",
                            "GeoIP and GeoSite for veil-core geo rules. Changes are applied to the active VPN automatically."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = state::downloadGeo, enabled = !state.geoBusy) {
                        Text(when {
                            state.geoError != null -> tr("Повторить", "Retry")
                            state.geoAvailable -> tr("Обновить базы", "Update databases")
                            else -> tr("Скачать базы", "Download databases")
                        })
                    }
                    state.routingError?.let { error ->
                        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = state::applyRouting) { Text(tr("Применить правила снова", "Retry applying rules")) }
                    }
                }
            }),
        )

        SettingsGroup(
            title = "DNS",
            icon = AppIcons.Global,
            rows = listOf(
                {
                    SegmentSwitch(
                        title = tr("Свой DNS", "Custom DNS"),
                        subtitle = if (settings.dnsSettings.enabled) {
                            tr("Серверов: ${settings.dnsSettings.servers.size} · ${settings.dnsSettings.strategy}", "Servers: ${settings.dnsSettings.servers.size} · ${settings.dnsSettings.strategy}")
                        } else {
                            tr("Использовать адрес из настроек туннеля", "Use the address from tunnel settings")
                        },
                        checked = settings.dnsSettings.enabled,
                        onCheckedChange = {
                            state.saveDns(settings.dnsSettings.copy(enabled = it))
                        },
                    )
                },
                {
                    SegmentAction(
                        title = tr("Серверы", "Servers"),
                        subtitle = tr("DoH, DoT, UDP и локальные имена", "DoH, DoT, UDP and local names"),
                        onClick = { onOpen(RoutingPage.DNS) },
                    )
                },
            ),
        )

        Spacer(Modifier.height(20.dp))
    }
}
