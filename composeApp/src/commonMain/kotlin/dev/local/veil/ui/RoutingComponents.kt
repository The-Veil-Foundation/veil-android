package dev.local.veil.ui

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.RuleTarget
import dev.local.veil.core.ServerGroup
import dev.local.veil.core.TargetKind
import kotlinx.coroutines.launch

@Composable
internal fun RoutingCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = modifier.fillMaxWidth(),
            content = body,
        )
    } else {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = modifier.fillMaxWidth(),
            content = body,
        )
    }
}

@Composable
internal fun RuleTargetBadge(
    target: RuleTarget,
    servers: List<ProxyConfig>,
    groups: List<ServerGroup>,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val (tint, bg) = when (target.kind) {
        TargetKind.DIRECT -> scheme.secondary to scheme.secondaryContainer
        TargetKind.BLOCK -> scheme.error to scheme.errorContainer
        TargetKind.PROXY, TargetKind.SERVER, TargetKind.GROUP ->
            scheme.primary to scheme.primaryContainer
    }
    val fg = when (target.kind) {
        TargetKind.DIRECT -> scheme.onSecondaryContainer
        TargetKind.BLOCK -> scheme.onErrorContainer
        TargetKind.PROXY, TargetKind.SERVER, TargetKind.GROUP -> scheme.onPrimaryContainer
    }
    val icon = when (target.kind) {
        TargetKind.DIRECT -> AppIcons.OpenInNew
        TargetKind.BLOCK -> AppIcons.Block
        TargetKind.PROXY -> AppIcons.Bolt
        TargetKind.SERVER -> AppIcons.Server
        TargetKind.GROUP -> AppIcons.Structure
    }
    Surface(
        shape = CircleShape,
        color = bg,
        contentColor = fg,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AppIcon(icon, tint = tint, modifier = Modifier.size(13.dp))
            Text(
                text = ruleTargetLabel(target, servers, groups),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VeilBottomSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(dismissSmooth: (after: () -> Unit) -> Unit) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }

    fun dismissSmooth(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                onDismiss()
                after()
            }
        }
    }

    val blockUpwardPull = rememberNoUpwardPullNestedScroll()
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        ModalBottomSheet(
            onDismissRequest = { if (!closing) onDismiss() },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(blockUpwardPull)
                    .imePadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                content(::dismissSmooth)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SheetHeader(
    title: String,
    icon: ImageVector,
    onClose: () -> Unit,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    accent: Accent = Accent.PRIMARY,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                AppIcon(AppIcons.ArrowLeft, contentDescription = tr("Назад", "Back"), modifier = Modifier.size(20.dp))
            }
        } else {
            AccentIcon(icon, accent, 42.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke(this)
        IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
            AppIcon(AppIcons.Close, contentDescription = tr("Закрыть", "Close"), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun SheetEditorFooter(
    saveLabel: String,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    var confirmingDelete by remember { mutableStateOf(false) }

    if (confirmingDelete && onDelete != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = { confirmingDelete = false },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(tr("Отмена", "Cancel"))
            }
            Button(
                onClick = {
                    confirmingDelete = false
                    onDelete()
                },
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.error,
                    contentColor = scheme.onError,
                ),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                AppIcon(AppIcons.Trash, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("Удалить", "Delete"))
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onDelete != null) {
                FilledTonalButton(
                    onClick = { confirmingDelete = true },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.surfaceContainerHigh,
                        contentColor = scheme.onSurface,
                    ),
                    modifier = Modifier.height(48.dp),
                ) {
                    AppIcon(AppIcons.Trash, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Удалить", "Delete"))
                }
            }
            Button(
                onClick = onSave,
                enabled = saveEnabled,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(
                    saveLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
internal fun EditorDialog(
    title: String,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: () -> Unit,
    saveEnabled: Boolean = true,
    saveLabel: String = tr("Сохранить", "Save"),
    icon: ImageVector = AppIcons.Routing,
    content: @Composable () -> Unit,
) {
    VeilBottomSheet(onDismiss = onDismiss) { dismissSmooth ->
        SheetHeader(
            title = title,
            icon = icon,
            onClose = { dismissSmooth {} },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState(), overscrollEffect = null),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }

        SheetEditorFooter(
            saveLabel = saveLabel,
            saveEnabled = saveEnabled,
            onSave = { dismissSmooth(onSave) },
            onDelete = onDelete?.let { delete -> { dismissSmooth(delete) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipRow(
    title: String,
    options: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEachIndexed { index, (label, selected) ->
                ExpressiveToggleChip(selected = selected, onClick = { onSelect(index) }, label = label)
            }
        }
    }
}

@Composable
internal fun MultilineField(
    label: String,
    value: String,
    placeholder: String = "",
    monospace: Boolean = false,
    onChange: (String) -> Unit,
) {
    val style = if (monospace) {
        MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
    } else {
        MaterialTheme.typography.bodyMedium
    }
    OutlinedTextField(
        colors = veilFieldColors(),
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = if (placeholder.isNotBlank()) ({ Text(placeholder) }) else null,
        textStyle = style,
        minLines = 2,
        maxLines = 4,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

internal fun splitLines(raw: String): List<String> =
    raw.split('\n', ',', ' ')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
