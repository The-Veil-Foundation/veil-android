package dev.local.veil.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.local.veil.core.CommunityCatalog
import dev.local.veil.core.CommunityCategory
import dev.local.veil.core.CommunityList

private fun communityCategoryTitle(category: CommunityCategory): String = when (category) {
    CommunityCategory.REGION -> tr("Регионы", "Regions")
    CommunityCategory.CONTENT -> tr("Категории", "Categories")
    CommunityCategory.SERVICE -> tr("Сервисы", "Services")
}

@Composable
internal fun CommunityPage(state: VeilState, modifier: Modifier, onBack: () -> Unit) {
    val settings = state.settings
    val selected = settings.communityLists
    val busy = state.community.communityBusy.isNotEmpty()
    val language = LocalLanguage.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PageHeader(
            title = tr("Списки", "Lists"),
            subtitle = tr("Готовые домены и подсети", "Ready-made domains and subnets"),
            onBack = onBack,
        )

        SettingsGroup(
            title = tr("Назначение", "Destination"),
            icon = AppIcons.Routing,
            rows = listOf(
                {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        RuleTargetPicker(
                            title = tr("Куда отправлять совпадения", "Where matches go"),
                            target = settings.communityListTarget,
                            servers = state.servers,
                            groups = settings.groups,
                            onChange = { state.community.setCommunityTarget(it) },
                        )
                        Text(
                            tr(
                                "Свои правила проверяются раньше, поэтому список не перекрывает их.",
                                "Your own rules are checked first, so a list never overrides them.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            ),
        )

        CommunityCategory.entries.forEach { category ->
            val lists = CommunityCatalog.inCategory(category)
            if (lists.isEmpty()) return@forEach
            SettingsGroup(
                title = communityCategoryTitle(category),
                icon = when (category) {
                    CommunityCategory.REGION -> AppIcons.Global
                    CommunityCategory.CONTENT -> AppIcons.Filter
                    CommunityCategory.SERVICE -> AppIcons.Cloud
                },
                rows = lists.map { list ->
                    {
                        CommunityRow(
                            list = list,
                            language = language,
                            checked = list.id in selected,
                            cache = state.community.communityCache[list.id],
                            downloading = list.id in state.community.communityBusy,
                            onCheckedChange = { state.community.toggleCommunityList(list.id) },
                        )
                    }
                },
            )
        }

        SettingsGroup(
            title = tr("Обновление", "Refresh"),
            icon = AppIcons.Refresh,
            rows = listOf(
                {
                    val subtitle = when {
                        busy -> tr("Скачиваем…", "Downloading…")
                        selected.isEmpty() -> tr("Сначала выберите список", "Select a list first")
                        else -> tr(
                            "Обновить выбранные списки",
                            "Refresh the selected lists",
                        )
                    }
                    SegmentAction(
                        title = tr("Обновить сейчас", "Update now"),
                        subtitle = subtitle,
                        onClick = { state.community.refreshCommunity() },
                        enabled = selected.isNotEmpty() && !busy,
                    )
                },
                {
                    SegmentAction(
                        title = tr("Очистить кэш", "Clear cache"),
                        subtitle = tr(
                            "Списки останутся выбранными и скачаются снова",
                            "Lists stay selected and will be downloaded again",
                        ),
                        onClick = { state.community.clearCommunityCache() },
                        enabled = state.community.communityCache.isNotEmpty(),
                    )
                },
            ),
        )

        state.community.communityError?.let { error ->
            EmptyHint(error)
        }

        Text(
            tr(
                "Списки из проекта allow-domains: выберите сервис или регион, и Veil сам добавит правило.",
                "Lists from the allow-domains project: pick a service or region and Veil adds the rule for you.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CommunityRow(
    list: CommunityList,
    language: dev.local.veil.core.AppLanguage,
    checked: Boolean,
    cache: CommunityState.CommunityCache?,
    downloading: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val subtitle = when {
        downloading -> tr("Скачиваем…", "Downloading…")
        cache == null -> tr("Не загружен", "Not downloaded")
        else -> tr("${cache.entryCount} записей", "${cache.entryCount} entries")
    }
    SegmentSwitch(
        title = list.title(language),
        subtitle = subtitle,
        checked = checked,
        onCheckedChange = onCheckedChange,
    )
}

private val FEATURED_LISTS = listOf("ru-inside")

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun CommunityFeature(state: VeilState, onOpen: () -> Unit) {
    val settings = state.settings
    val scheme = MaterialTheme.colorScheme
    val selected = settings.communityLists
    val language = AppLocale.language
    val target = ruleTargetLabel(settings.communityListTarget, state.servers, settings.groups)

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .size(44.dp)
                        .background(scheme.primary, androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(AppIcons.Layers, modifier = Modifier.size(24.dp), tint = scheme.onPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("Готовые списки", "Ready-made lists"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSecondaryContainer,
                    )
                    Text(
                        if (selected.isEmpty()) tr("Ничего не включено", "Nothing enabled")
                        else tr("Включено: ${selected.size} · $target", "Enabled: ${selected.size} · $target"),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSecondaryContainer.copy(alpha = 0.8f),
                    )
                }
            }
            Text(
                tr(
                    "Включите список — и российские сайты пойдут напрямую, без ручных правил. Список обновляется сам.",
                    "Turn on the list and Russian sites go direct, no manual rules. The list updates itself.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSecondaryContainer,
            )
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FEATURED_LISTS.mapNotNull { state.community.communityList(it) }.forEach { list ->
                    val on = list.id in selected
                    androidx.compose.material3.FilterChip(
                        selected = on,
                        onClick = { state.community.toggleCommunityList(list.id) },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        leadingIcon = if (on) {
                            { AppIcon(AppIcons.Check, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                            containerColor = scheme.surface.copy(alpha = 0.5f),
                            labelColor = scheme.onSecondaryContainer,
                            selectedContainerColor = scheme.primary,
                            selectedLabelColor = scheme.onPrimary,
                            selectedLeadingIconColor = scheme.onPrimary,
                        ),
                        border = null,
                        label = { Text(list.title(language)) },
                    )
                }
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = onOpen,
                shape = androidx.compose.foundation.shape.CircleShape,
                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.surface.copy(alpha = 0.6f),
                    contentColor = scheme.onSurface,
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text(tr("Все списки и куда направлять", "All lists and where to route"), fontWeight = FontWeight.Bold)
                Spacer(Modifier.size(6.dp))
                AppIcon(AppIcons.ChevronRight, modifier = Modifier.size(18.dp))
            }
        }
    }
}
