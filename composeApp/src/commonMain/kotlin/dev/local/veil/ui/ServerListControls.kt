package dev.local.veil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ProxyConfig

private val ControlHeight = 48.dp

@Composable
internal fun ServerListControls(
    state: VeilState,
    targets: List<ProxyConfig>,
    byPing: Boolean,
    aliveOnly: Boolean,
    favoritesOnly: Boolean,
    onFavoritesOnly: (Boolean) -> Unit,
    tags: Set<String>,
    availableTags: List<String>,
    onSort: (Boolean) -> Unit,
    onAliveOnly: (Boolean) -> Unit,
    onTag: (String) -> Unit,
    onClearFilters: () -> Unit,
) {
    var showFilters by remember { mutableStateOf(false) }
    val filtered = aliveOnly || tags.isNotEmpty()
    val active = byPing || filtered
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConnectedChoices(
            count = 2,
            selected = if (favoritesOnly) 1 else 0,
            onSelect = { onFavoritesOnly(it == 1) },
            modifier = Modifier.weight(1f),
        ) { index ->
            val favorite = index == 1
            if (favorite) {
                AppIcon(if (favoritesOnly) AppIcons.Favorite else AppIcons.NotFavorite,
                    contentDescription = tr("Избранное", "Favorites"), modifier = Modifier.size(20.dp))
            } else {
                Text(tr("Все", "All"), style = MaterialTheme.typography.labelLarge)
            }
        }
        Box {
            FilledTonalIconButton(
                onClick = { showFilters = true },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (active) colors.secondaryContainer else colors.surfaceContainerHigh,
                    contentColor = if (active) colors.onSecondaryContainer else colors.onSurfaceVariant,
                ),
                modifier = Modifier.size(ControlHeight).tvFocusRing(CircleShape).semantics {
                    if (active) stateDescription = tr("Активны", "Active")
                },
            ) {
                AppIcon(AppIcons.Tuning, contentDescription = tr("Фильтры и сортировка", "Filters and sorting"))
            }
            DropdownMenu(
                expanded = showFilters,
                onDismissRequest = { showFilters = false },
                modifier = Modifier.heightIn(max = 380.dp),
            ) {
                MenuHeading(tr("Сортировка", "Sort by"))
                MenuChoice(tr("Порядок источника", "Source order"), !byPing, onClick = {
                    showFilters = false
                    onSort(false)
                })
                MenuChoice(tr("По задержке", "Latency"), byPing, onClick = {
                    showFilters = false
                    onSort(true)
                })
                HorizontalDivider()
                MenuChoice(tr("Только ответившие", "Responding only"), aliveOnly) { onAliveOnly(!aliveOnly) }
                if (availableTags.isNotEmpty()) {
                    MenuHeading(tr("Теги", "Tags"))
                    availableTags.forEach { tag -> MenuChoice(tag, tag in tags) { onTag(tag) } }
                }
                if (filtered || favoritesOnly) {
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text(tr("Сбросить фильтры", "Clear filters")) }, onClick = onClearFilters)
                }
            }
        }
        ServerPingControl(state, targets)
    }
}

@Composable
private fun ServerPingControl(state: VeilState, targets: List<ProxyConfig>) {
    val pinging = state.ping.pinging
    val enabled = targets.isNotEmpty() || pinging
    val colors = MaterialTheme.colorScheme

    Surface(
        onClick = { if (pinging) state.ping.cancelPing() else state.ping.pingTargets(targets) },
        enabled = enabled,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(if (pinging) 12.dp else 24.dp),
        color = if (pinging) colors.errorContainer else if (enabled) colors.primary else colors.surfaceContainerHigh,
        contentColor = if (pinging) colors.onErrorContainer else if (enabled) colors.onPrimary else colors.onSurfaceVariant,
        modifier = Modifier.height(ControlHeight).tvFocusRing(CircleShape),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pinging) ExpressiveLoader(diameter = 20.dp, color = colors.onErrorContainer)
            else AppIcon(AppIcons.Stopwatch, modifier = Modifier.size(20.dp))
            Text(
                if (pinging) tr("Стоп", "Stop") else tr("Пинг", "Ping"),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun MenuHeading(title: String) {
    Text(
        title,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun MenuChoice(title: String, checked: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(title) },
        leadingIcon = {
            Box(Modifier.size(20.dp)) {
                if (checked) AppIcon(AppIcons.Check, modifier = Modifier.size(20.dp))
            }
        },
        modifier = Modifier.semantics { selected = checked },
        onClick = onClick,
    )
}
