package dev.local.veil.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TonalToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val scale = pressScale(source, .97f)
    val baseShape = if (active) RoundedCornerShape(22.dp) else CircleShape
    val shapes = ButtonDefaults.shapes(
        shape = baseShape,
        pressedShape = RoundedCornerShape(16.dp),
    )
    Button(
        onClick = onClick,
        shapes = shapes,
        enabled = enabled,
        interactionSource = source,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
        modifier = modifier
            .heightIn(min = 64.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .tvFocusRing(baseShape),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveToggleChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    showCheckmark: Boolean = leadingIcon == null && trailingIcon == null,
) {
    val scheme = MaterialTheme.colorScheme
    TonalToggleButton(
        checked = selected,
        onCheckedChange = { onClick() },
        shapes = ToggleButtonDefaults.shapes(
            shape = CircleShape,
            pressedShape = RoundedCornerShape(10.dp),
            checkedShape = RoundedCornerShape(12.dp),
        ),
        colors = ToggleButtonDefaults.tonalToggleButtonColors(
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurface,
            checkedContainerColor = scheme.primaryContainer,
            checkedContentColor = scheme.onPrimaryContainer,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 38.dp),
    ) {
        if (leadingIcon != null) {
            AppIcon(leadingIcon, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        } else if (selected && showCheckmark) {
            AppIcon(AppIcons.Check, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
        if (trailingIcon != null) {
            Spacer(Modifier.width(6.dp))
            AppIcon(trailingIcon, modifier = Modifier.size(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ConnectedChoices(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (Int) -> Boolean = { true },
    content: @Composable (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(count) { index ->
            val shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = selected == index,
                enabled = enabled(index),
                onCheckedChange = { onSelect(index) },
                shapes = shapes,
                colors = ToggleButtonDefaults.toggleButtonColors(
                    containerColor = scheme.surfaceContainerHigh,
                    contentColor = scheme.onSurface,
                    checkedContainerColor = scheme.primary,
                    checkedContentColor = scheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton },
            ) { content(index) }
        }
    }
}

internal enum class Accent { PRIMARY, SECONDARY, TERTIARY }

@Composable
internal fun AccentIcon(icon: ImageVector, accent: Accent, size: Dp = 44.dp) {
    val colors = MaterialTheme.colorScheme
    val shape = when (accent) {
        Accent.PRIMARY -> CachedMaterialShapes.Cookie9Sided
        Accent.SECONDARY -> CachedMaterialShapes.Clover4Leaf
        Accent.TERTIARY -> CachedMaterialShapes.Gem
    }
    val (bg, fg) = when (accent) {
        Accent.PRIMARY -> colors.primaryContainer to colors.onPrimaryContainer
        Accent.SECONDARY -> colors.secondaryContainer to colors.onSecondaryContainer
        Accent.TERTIARY -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    Box(Modifier.size(size).background(bg, shape), contentAlignment = Alignment.Center) {
        AppIcon(icon, modifier = Modifier.size(size * .5f), tint = fg)
    }
}
