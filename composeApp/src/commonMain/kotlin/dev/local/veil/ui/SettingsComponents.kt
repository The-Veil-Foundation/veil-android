package dev.local.veil.ui

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun SettingsGroup(
    title: String,
    icon: ImageVector,
    rows: List<@Composable () -> Unit>,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.padding(start = 12.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIcon(icon, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }

        SegmentedGroup(rows = rows)
    }
}

@Composable
internal fun SegmentedGroup(
    modifier: Modifier = Modifier,
    rows: List<@Composable () -> Unit>,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { index, row ->
            val top = if (index == 0) 30.dp else 5.dp
            val bottom = if (index == rows.lastIndex) 30.dp else 5.dp
            Surface(
                shape = RoundedCornerShape(
                    topStart = top,
                    topEnd = top,
                    bottomStart = bottom,
                    bottomEnd = bottom,
                ),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                row()
            }
        }
    }
}

@Composable
internal fun SegmentSwitch(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
) {
    SegmentRow(onClick = { onCheckedChange(!checked) }, checked = checked) {
        icon?.let { SegmentIcon(it) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            subtitle?.let { SegmentCaption(it) }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            thumbContent = {
                AppIcon(if (checked) AppIcons.Check else AppIcons.Close, modifier = Modifier.size(16.dp))
            },
        )
    }
}

@Composable
internal fun SegmentAction(
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    subtitleMonospace: Boolean = false,
) {
    SegmentRow(onClick = if (enabled) onClick else null, enabled = enabled) {
        icon?.let { SegmentIcon(it) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            subtitle?.let { SegmentCaption(it, monospace = subtitleMonospace) }
        }
        AppIcon(
            AppIcons.ChevronRight,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { alpha = if (enabled) 1f else 0f },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SegmentChoice(
    title: String,
    options: List<SegmentOption>,
    subtitle: String? = null,
    icon: ImageVector? = null,
    segmented: Boolean = options.size in 2..3,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            icon?.let { SegmentIcon(it) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                subtitle?.let { SegmentCaption(it) }
            }
        }
        if (segmented && options.size in 2..4) {
            ConnectedChoices(
                count = options.size,
                selected = options.indexOfFirst { it.selected },
                onSelect = { options[it].onClick() },
                modifier = Modifier.padding(top = 12.dp),
            ) { index ->
                Text(
                    options[index].label,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEach { option ->
                    ExpressiveToggleChip(
                        selected = option.selected,
                        onClick = option.onClick,
                        label = option.label,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SegmentInfo(label: String, value: String, monospace: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = if (monospace) {
                MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
internal fun SegmentInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector? = null,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    monospace: Boolean = false,
    isError: Boolean = false,
    errorText: String? = null,
) {
    val resolvedStyle = if (monospace) textStyle.copy(fontFamily = FontFamily.Monospace) else textStyle
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        leadingIcon = icon?.let { vector ->
            @Composable {
                AppIcon(
                    vector,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        textStyle = resolvedStyle,
        isError = isError,
        supportingText = if (isError && !errorText.isNullOrBlank()) {
            { Text(errorText) }
        } else {
            null
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = veilFieldColors(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

internal class SegmentOption(
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun SegmentRow(
    onClick: (() -> Unit)?,
    checked: Boolean? = null,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scale = pressScale(interactionSource, pressed = 0.985f)
    val clickable = if (checked != null && onClick != null) {
        Modifier.toggleable(checked, role = Role.Switch, interactionSource = interactionSource) { onClick() }
    } else if (onClick != null) {
        Modifier.clickable(interactionSource = interactionSource, onClick = onClick)
    } else {
        Modifier
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.38f
            }
            .then(clickable)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
private fun SegmentIcon(icon: ImageVector) {
    val accent = when (icon) {
        AppIcons.Power, AppIcons.Shield, AppIcons.ShieldCheck, AppIcons.Layers, AppIcons.Bell -> Accent.PRIMARY
        AppIcons.Note, AppIcons.Block, AppIcons.Update, AppIcons.Cloud, AppIcons.Filter -> Accent.TERTIARY
        else -> Accent.SECONDARY
    }
    AccentIcon(icon, accent)
}

@Composable
private fun SegmentCaption(text: String, monospace: Boolean = false) {
    Text(
        text,
        style = if (monospace) {
            MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
        } else {
            MaterialTheme.typography.bodySmall
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun veilFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
    disabledBorderColor = androidx.compose.ui.graphics.Color.Transparent,
)
