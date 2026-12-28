package dev.local.veil.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.CommunityCatalog
import dev.local.veil.core.GeoAssetSource
import dev.local.veil.core.QuickRulePreset
import dev.local.veil.core.RU_INSIDE_LIST
import dev.local.veil.core.RoutingPreset
import dev.local.veil.core.RoutingRule
import dev.local.veil.core.RuleTarget
import dev.local.veil.core.RuleTemplatesCatalog

private enum class RoutingTab { RULES, GROUPS, DNS }

/**
 * Routing screen brought to parity with macOS `RoutingSheet.swift`:
 * 3 top-level panes (Rules, Groups, DNS), with Mode + Rules + Ready-made Lists
 * (featuring "Russia inside") + Rule Database directly accessible on the Rules pane.
 */
@Composable
fun RoutingScreen(
    state: VeilState,
    onOpenSplit: () -> Unit = {},
    modifier: Modifier = Modifier,
    homeScroll: ScrollState = rememberScrollState(),
) {
    var tab by remember { mutableStateOf(RoutingTab.RULES) }
    val groupsScroll = rememberScrollState()
    val dnsScroll = rememberScrollState()

    Column(modifier = modifier.fillMaxSize()) {
        val tabs = RoutingTab.entries
        ConnectedChoices(
            count = tabs.size,
            selected = tabs.indexOf(tab),
            onSelect = { tab = tabs[it] },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        ) { index ->
            val item = tabs[index]
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppIcon(
                    when (item) {
                        RoutingTab.RULES -> AppIcons.Routing
                        RoutingTab.GROUPS -> AppIcons.Structure
                        RoutingTab.DNS -> AppIcons.Global
                    },
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    when (item) {
                        RoutingTab.RULES -> tr("Правила", "Rules")
                        RoutingTab.GROUPS -> tr("Группы", "Groups")
                        RoutingTab.DNS -> "DNS"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }

        val reduced = LocalReduceMotion.current || LocalTvMode.current
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                if (reduced) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    val slideSpec = tween<androidx.compose.ui.unit.IntOffset>(
                        durationMillis = 240,
                        easing = VeilMotion.emphasizedDecelerate,
                    )
                    val enterFade = tween<Float>(
                        durationMillis = 180,
                        delayMillis = 40,
                        easing = VeilMotion.emphasizedDecelerate,
                    )
                    val exitFade = tween<Float>(
                        durationMillis = 75,
                        easing = VeilMotion.emphasizedAccelerate,
                    )
                    (slideInHorizontally(slideSpec) { dir * (it / 10) } + fadeIn(enterFade)) togetherWith
                        (slideOutHorizontally(slideSpec) { -dir * (it / 10) } + fadeOut(exitFade)) using
                        SizeTransform(clip = false)
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "routing-tab",
        ) { current ->
            when (current) {
                RoutingTab.RULES -> RulesPane(state = state, onOpenSplit = onOpenSplit, scroll = homeScroll)
                RoutingTab.GROUPS -> GroupsPane(state = state, scroll = groupsScroll)
                RoutingTab.DNS -> DnsPane(state = state, scroll = dnsScroll)
            }
        }
    }
}

@Composable
private fun RulesPane(
    state: VeilState,
    onOpenSplit: () -> Unit,
    scroll: ScrollState,
) {
    val settings = state.settings
    var editingRule by remember { mutableStateOf<RoutingRule?>(null) }
    var creatingRule by remember { mutableStateOf<RoutingRule?>(null) }
    var showTemplates by remember { mutableStateOf(false) }
    var showImporting by remember { mutableStateOf(false) }
    var showListPicker by remember { mutableStateOf(false) }
    var showChainSheet by remember { mutableStateOf(false) }
    var confirmClearLists by remember { mutableStateOf(false) }
    var showDatabase by remember { mutableStateOf(settings.needsGeoAssets && !state.geoAvailable) }

    LaunchedEffect(Unit) {
        state.community.refreshCommunityDue()
    }

    fun saveRules(rules: List<RoutingRule>) =
        state.saveRouting(settings.routingPreset, rules, settings.blockAds)

    fun moveRule(id: String, delta: Int) {
        val list = settings.customRules.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        val target = index + delta
        if (index < 0 || target !in list.indices) return
        val item = list[index]
        list[index] = list[target]
        list[target] = item
        saveRules(list)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Routing apply error banner, if any
        state.routingError?.let { error ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AppIcon(
                        AppIcons.Danger,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = state::applyRouting) {
                        Text(tr("Повторить", "Retry"), color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }

        // 1. Mode card (all 5 macOS presets + Block ads & trackers)
        ModeCard(
            state = state,
            onPresetSelected = { preset ->
                state.saveRouting(preset, settings.customRules, settings.blockAds)
                if (preset.needsGeoAssets && !state.geoAvailable) showDatabase = true
            },
            onBlockAdsChange = { blockAds ->
                state.saveRouting(settings.routingPreset, settings.customRules, blockAds)
                if (blockAds && !state.geoAvailable) showDatabase = true
            },
        )

        // 2. Multi-hop server chain card (visual device -> entry -> exit route)
        ChainRoutingCard(
            state = state,
            onChooseEntry = { showChainSheet = true },
        )

        // 3. Split tunneling shortcut (all routing controls in one place)
        SplitTunnelRoutingCard(
            state = state,
            onOpenSplit = onOpenSplit,
        )

        // 4. Custom rules card (Quick presets bar + compact rule rows + templates + add rule)
        CustomRulesCard(
            state = state,
            onToggleQuickPreset = { preset -> saveRules(preset.toggle(settings.customRules)) },
            onAddRule = { creatingRule = RoutingRule() },
            onOpenTemplates = { showTemplates = true },
            onEditRule = { editingRule = it },
            onMoveRule = ::moveRule,
            onToggleRule = { rule, enabled ->
                saveRules(settings.customRules.map { if (it.id == rule.id) it.copy(enabled = enabled) else it })
            },
            onDeleteRule = { rule ->
                saveRules(settings.customRules.filterNot { it.id == rule.id })
            },
        )

        // 3. Ready-made lists card (prominent "Россия внутри" + full macOS 13-list catalog)
        CommunityListsCard(
            state = state,
            onOpenPicker = { showListPicker = true },
            onRequestClearCache = { confirmClearLists = true },
        )

        // 4. Collapsible Geo Database card (source picker + custom URLs + download/update)
        GeoDatabaseCard(
            state = state,
            expanded = showDatabase,
            onToggleExpand = { showDatabase = !showDatabase },
        )

        Spacer(Modifier.height(16.dp))
    }

    if (showChainSheet) {
        ChainEntrySheet(
            state = state,
            onDismiss = { showChainSheet = false },
        )
    }

    // Rule editor dialog
    val openRule = creatingRule ?: editingRule
    if (openRule != null) {
        val isNew = creatingRule != null
        RuleEditorDialog(
            state = state,
            initial = openRule,
            isNew = isNew,
            onDismiss = { creatingRule = null; editingRule = null },
            onSave = { saved ->
                val index = settings.customRules.indexOfFirst { it.id == saved.id }
                val next = settings.customRules.toMutableList()
                if (index >= 0) next[index] = saved else next += saved
                saveRules(next)
                creatingRule = null
                editingRule = null
            },
            onDelete = {
                saveRules(settings.customRules.filterNot { it.id == openRule.id })
                creatingRule = null
                editingRule = null
            },
        )
    }

    // Templates / Import bottom sheet
    if (showTemplates) {
        RuleTemplatesSheet(
            coreAvailable = state.coreAvailable,
            onAddRule = { rule -> saveRules(settings.customRules + rule) },
            onImportSmartRules = { state.tools.importSmartRules() },
            onOpenImport = { showImporting = true },
            onDismiss = { showTemplates = false },
        )
    }

    // Happ / JSON import bottom sheet
    if (showImporting) {
        HappImportSheet(
            onImport = { text, done -> state.tools.importHappRules(text, done) },
            onDismiss = { showImporting = false },
        )
    }

    // Community list catalog picker
    if (showListPicker) {
        CommunityListPickerDialog(
            state = state,
            onDismiss = { showListPicker = false },
        )
    }

    // Confirm clear community list cache
    if (confirmClearLists) {
        AlertDialog(
            onDismissRequest = { confirmClearLists = false },
            title = { Text(tr("Удалить скачанные списки?", "Delete the downloaded lists?"), fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    tr(
                        "Выбранные списки останутся отмеченными и скачаются снова при следующем обновлении.",
                        "The lists you picked stay selected and are fetched again on the next update.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearLists = false
                    state.community.clearCommunityCache()
                }) {
                    Text(tr("Очистить кэш", "Clear cache"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearLists = false }) { Text(tr("Отмена", "Cancel")) }
            },
        )
    }
}

// MARK: - 1. Mode Card

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeCard(
    state: VeilState,
    onPresetSelected: (RoutingPreset) -> Unit,
    onBlockAdsChange: (Boolean) -> Unit,
) {
    val settings = state.settings
    val scheme = MaterialTheme.colorScheme
    RoutingCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AccentIcon(AppIcons.Routing, Accent.PRIMARY, size = 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    tr("Пресет", "Preset"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    routingPresetSubtitle(settings.routingPreset),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RoutingPreset.selectable.forEach { preset ->
                ExpressiveToggleChip(
                    selected = settings.routingPreset == preset,
                    onClick = { onPresetSelected(preset) },
                    label = routingPresetTitle(preset),
                )
            }
        }

        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onBlockAdsChange(!settings.blockAds) }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    tr("Блокировать рекламу и трекеры", "Block ads & trackers"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    tr(
                        "Отбрасывает подключения к известным рекламным и трекинговым доменам до проверки ваших правил.",
                        "Drops connections to known advertising and tracking domains before your own rules are consulted.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = settings.blockAds,
                onCheckedChange = onBlockAdsChange,
            )
        }
    }
}

// MARK: - 2. Custom Rules Card

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomRulesCard(
    state: VeilState,
    onToggleQuickPreset: (QuickRulePreset) -> Unit,
    onAddRule: () -> Unit,
    onOpenTemplates: () -> Unit,
    onEditRule: (RoutingRule) -> Unit,
    onMoveRule: (String, Int) -> Unit,
    onToggleRule: (RoutingRule, Boolean) -> Unit,
    onDeleteRule: (RoutingRule) -> Unit,
) {
    val rules = state.settings.customRules
    val scheme = MaterialTheme.colorScheme

    RoutingCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                tr("Правила", "Rules"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (rules.isNotEmpty()) CountBadge(rules.size)
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = onOpenTemplates,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(tr("Шаблон", "Template"), style = MaterialTheme.typography.labelLarge)
            }
            FilledTonalButton(
                onClick = onAddRule,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                ),
            ) {
                AppIcon(AppIcons.Add, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(tr("Добавить", "Add rule"), style = MaterialTheme.typography.labelLarge)
            }
        }

        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

        // Quick one-tap service presets (matching macOS quickRulePresetsBar)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            QuickRulePreset.all.forEach { preset ->
                val active = preset.isActive(rules)
                Surface(
                    onClick = { onToggleQuickPreset(preset) },
                    shape = CircleShape,
                    color = if (active) scheme.primaryContainer else scheme.surfaceContainerHigh,
                    border = BorderStroke(
                        0.75.dp,
                        if (active) scheme.primary.copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        AppIcon(
                            if (active) AppIcons.Check else AppIcons.Add,
                            tint = if (active) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            tr(preset.labelRu, preset.labelEn),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) scheme.onPrimaryContainer else scheme.onSurface,
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

        if (rules.isEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    tr("Правил пока нет.", "No rules yet."),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    tr(
                        "Добавьте правило, чтобы пустить приложение, домен или сеть через нужный узел.",
                        "Add one to send an application, a domain or a network through a particular server.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rules.forEachIndexed { index, rule ->
                    CompactRuleRow(
                        rule = rule,
                        state = state,
                        canMoveUp = index > 0,
                        canMoveDown = index < rules.lastIndex,
                        onEdit = { onEditRule(rule) },
                        onMove = { delta -> onMoveRule(rule.id, delta) },
                        onToggle = { enabled -> onToggleRule(rule, enabled) },
                        onDelete = { onDeleteRule(rule) },
                    )
                }
            }
            Text(
                tr("Правила — сверху вниз, побеждает первое совпадение", "Rules — top to bottom, first match wins"),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

// MARK: - 3. Community Lists Card (preserving prominent "Россия внутри" ready-made list + macOS catalog)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommunityListsCard(
    state: VeilState,
    onOpenPicker: () -> Unit,
    onRequestClearCache: () -> Unit,
) {
    val settings = state.settings
    val selected = settings.communityLists
    val scheme = MaterialTheme.colorScheme
    val language = LocalLanguage.current
    val busy = state.community.communityBusy.isNotEmpty()
    val ruInside = CommunityCatalog.list(RU_INSIDE_LIST)
    val ruInsideSelected = RU_INSIDE_LIST in selected
    val ruInsideCache = state.community.communityCache[RU_INSIDE_LIST]
    val ruInsideBusy = RU_INSIDE_LIST in state.community.communityBusy

    RoutingCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                tr("Готовые списки", "Lists"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (selected.isNotEmpty()) CountBadge(selected.size)
            Spacer(Modifier.weight(1f))
        if (selected.isNotEmpty()) {
            IconButton(
                onClick = { state.community.refreshCommunity(selected) },
                enabled = !busy,
                modifier = Modifier.size(34.dp),
            ) {
                if (busy) {
                    ExpressiveLoader(diameter = 18.dp)
                } else {
                    AppIcon(AppIcons.Refresh, tr("Обновить сейчас", "Update now"), modifier = Modifier.size(18.dp))
                }
            }
        }
        FilledTonalButton(
            onClick = onOpenPicker,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            AppIcon(AppIcons.Add, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(tr("Список", "Add list"), style = MaterialTheme.typography.labelLarge)
        }
    }

    // Featured ready-made list: "Россия внутри" — calm surface + subtle active border, no layout jump
    if (ruInside != null) {
        Surface(
            onClick = { state.community.toggleCommunityList(ruInside.id) },
            shape = RoundedCornerShape(18.dp),
            color = scheme.surfaceContainerHigh,
            border = if (ruInsideSelected) BorderStroke(1.dp, scheme.primary.copy(alpha = 0.4f)) else null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AccentIcon(
                    AppIcons.Layers,
                    if (ruInsideSelected) Accent.PRIMARY else Accent.SECONDARY,
                    size = 40.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        ruInside.title(language),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Text(
                        when {
                            ruInsideBusy -> tr("Загружается список…", "Downloading list…")
                            ruInsideSelected && ruInsideCache != null ->
                                tr(
                                    "Готовый список · ${ruInsideCache.entryCount} записей",
                                    "Ready-made list · ${ruInsideCache.entryCount} entries",
                                )
                            else -> tr(
                                "Домены РФ (allow-domains) — обновляется сам",
                                "RU domains (allow-domains) — updates automatically",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = ruInsideSelected,
                    onCheckedChange = { state.community.toggleCommunityList(ruInside.id) },
                )
            }
        }
    }

        val otherSelected = selected.filter { it != RU_INSIDE_LIST }
        if (otherSelected.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                otherSelected.forEach { id ->
                    val list = CommunityCatalog.list(id)
                    val cached = state.community.communityCache[id]
                    val downloading = id in state.community.communityBusy
                    Surface(
                        shape = CircleShape,
                        color = scheme.surfaceContainerHigh,
                        border = BorderStroke(0.5.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            when {
                                downloading -> ExpressiveLoader(diameter = 14.dp)
                                cached != null && !cached.isEmpty -> AppIcon(
                                    AppIcons.Check,
                                    tint = Color(0xFF2E9E5B),
                                    modifier = Modifier.size(14.dp),
                                )
                                else -> AppIcon(
                                    AppIcons.Download,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                list?.title(language) ?: id,
                                style = MaterialTheme.typography.labelMedium,
                            )
                            if (cached != null && !cached.isEmpty) {
                                Text(
                                    cached.entryCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { state.community.removeCommunityList(id) },
                                modifier = Modifier.size(22.dp),
                            ) {
                                AppIcon(AppIcons.Close, modifier = Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        } else if (!ruInsideSelected) {
            Text(
                tr(
                    "Выберите список, чтобы направлять целый сервис — Telegram, YouTube, Discord — без ручного ввода доменов.",
                    "Pick one to route a whole service — Telegram, YouTube, Discord — without writing its domains out by hand.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(visible = selected.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        tr("Куда отправлять совпадения", "Matches go to"),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.community.communityCache.isNotEmpty()) {
                        TextButton(
                            onClick = onRequestClearCache,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text(
                                tr("Очистить кэш", "Clear cache"),
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                val targetOptions = listOf(
                    tr("Прокси", "Proxy") to RuleTarget.Proxy,
                    tr("Напрямую", "Direct") to RuleTarget.Direct,
                    tr("Блок", "Block") to RuleTarget.Block,
                )
                val selectedIdx = targetOptions.indexOfFirst { it.second == settings.communityListTarget }
                ConnectedChoices(
                    count = targetOptions.size,
                    selected = selectedIdx,
                    onSelect = { state.community.setCommunityTarget(targetOptions[it].second) },
                ) { index ->
                    Text(
                        targetOptions[index].first,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }

        state.community.communityError?.let { error ->
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
            )
        }
    }
}

// MARK: - 4. Collapsed Geo Database Card (matching macOS databaseDisclosureCard)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeoDatabaseCard(
    state: VeilState,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
) {
    val settings = state.settings
    val scheme = MaterialTheme.colorScheme
    var customGeoip by remember(settings.customGeoipUrl) { mutableStateOf(settings.customGeoipUrl) }
    var customGeosite by remember(settings.customGeositeUrl) { mutableStateOf(settings.customGeositeUrl) }

    RoutingCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIcon(AppIcons.ServerAlt, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    tr("База правил (geosite / geoip)", "Rule database (geosite / geoip)"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    when {
                        state.geoBusy -> tr("Скачиваем…", "Downloading…")
                        state.geoAvailable -> tr("Установлена · ${settings.geoSource.title}", "Installed · ${settings.geoSource.title}")
                        else -> tr("Не загружена", "Not downloaded")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!state.geoAvailable && settings.needsGeoAssets) scheme.error else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppIcon(
                if (expanded) AppIcons.ChevronUp else AppIcons.ChevronDown,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

                Text(
                    tr("Источник базы правил", "Rule database"),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GeoAssetSource.entries.forEach { source ->
                        ExpressiveToggleChip(
                            selected = settings.geoSource == source,
                            onClick = { state.saveGeoSource(source, customGeoip, customGeosite) },
                            label = source.title,
                        )
                    }
                }

                if (settings.geoSource == GeoAssetSource.CUSTOM) {
                    OutlinedTextField(
                        colors = veilFieldColors(),
                        value = customGeoip,
                        onValueChange = {
                            customGeoip = it
                            state.saveGeoSource(GeoAssetSource.CUSTOM, it, customGeosite)
                        },
                        label = { Text("geoip.dat URL") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        colors = veilFieldColors(),
                        value = customGeosite,
                        onValueChange = {
                            customGeosite = it
                            state.saveGeoSource(GeoAssetSource.CUSTOM, customGeoip, it)
                        },
                        label = { Text("geosite.dat URL") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (state.geoBusy) {
                    val progress = state.geoProgress
                    Text(
                        progress?.let { "${it.file} · ${formatBytes(it.bytes)}" } ?: tr("Соединение…", "Connecting…"),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    val total = progress?.total
                    if (progress != null && total != null && total > 0) {
                        ExpressiveWavyProgress(
                            progress = { (progress.bytes.toFloat() / total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        ExpressiveWavyProgress(Modifier.fillMaxWidth())
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AppIcon(
                        if (state.geoAvailable) AppIcons.Check else AppIcons.Danger,
                        tint = if (state.geoAvailable) Color(0xFF2E9E5B) else scheme.tertiary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        if (state.geoAvailable) tr("Базы установлены", "Databases installed")
                        else tr("Базы не загружены", "Not downloaded"),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = state::downloadGeo,
                        enabled = !state.geoBusy,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            when {
                                state.geoError != null -> tr("Повторить", "Retry")
                                state.geoAvailable -> tr("Обновить", "Update")
                                else -> tr("Скачать", "Download")
                            },
                        )
                    }
                }

                state.geoError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = scheme.error)
                }

                Text(
                    tr("Эти файлы нужны для правил geosite:/geoip:.", "geosite:/geoip: rules need these files."),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}
