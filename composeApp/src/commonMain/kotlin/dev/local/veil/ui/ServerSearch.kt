package dev.local.veil.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun EmptyServers(onAdd: () -> Unit, onOpenReceive: () -> Unit, modifier: Modifier, tv: Boolean = false) {

    val primary = remember { androidx.compose.ui.focus.FocusRequester() }
    if (tv) {
        androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { primary.requestFocus() } }
    }
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.widthIn(max = 460.dp).padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.fillMaxWidth().height(if (tv) 120.dp else 184.dp)
                    .clip(MaterialTheme.shapes.extraLarge).valley(scheme.primaryContainer, scheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(94.dp).bloom(scheme.surface), contentAlignment = Alignment.Center) {
                    VeilMark(72.dp, background = scheme.primary, foreground = scheme.onPrimary)
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                tr("Серверов пока нет", "No servers yet"),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (tv) {
                    tr(
                        "Отсканируйте QR телефоном с Veil — подписки приедут сюда. Или введите ссылку пультом.",
                        "Scan the QR with Veil on your phone and the subscriptions arrive here. Or type a link with the remote.",
                    )
                } else {
                    tr(
                        "Добавьте ссылку на подписку или отдельный узел — они появятся здесь.",
                        "Add a subscription link or a single server and it will show up here.",
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = if (tv) onOpenReceive else onAdd,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(56.dp).tvFocusRing(CircleShape).focusRequester(primary),
            ) {
                AppIcon(if (tv) AppIcons.Qr else AppIcons.Add, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    if (tv) tr("Принять с телефона", "Receive from phone") else tr("Добавить подписку", "Add subscription"),
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = if (tv) onAdd else onOpenReceive, modifier = Modifier.fillMaxWidth().height(48.dp).tvFocusRing(CircleShape)) {
                AppIcon(if (tv) AppIcons.Add else AppIcons.Qr, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (tv) tr("Ввести ссылку", "Enter a link") else tr("Принять с другого устройства", "Receive from another device"))
            }
        }
    }
}

@Composable
internal fun SearchPill(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier, autoFocus: Boolean = false) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    if (autoFocus) {
        androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIcon(
                AppIcons.Search,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f).focusRequester(focus),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            tr("Поиск серверов…", "Search servers…"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    inner()
                },
            )
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(48.dp),
                ) {
                    AppIcon(
                        AppIcons.Close,
                        contentDescription = tr("Очистить", "Clear"),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
