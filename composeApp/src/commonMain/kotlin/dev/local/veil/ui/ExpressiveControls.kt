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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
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

@Composable
internal fun ExpressiveActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current || LocalTvMode.current
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 16.dp
            active -> 24.dp
            else -> 36.dp
        },
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = .75f, stiffness = 700f),
        label = "action-shape",
    )
    val scale = pressScale(source, .97f)
    val shape = RoundedCornerShape(corner)
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        shape = shape,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
        modifier = modifier
            .heightIn(min = 64.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .tvFocusRing(shape),
        content = content,
    )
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AccentIcon(icon: ImageVector, accent: Accent, size: Dp = 44.dp) {
    val colors = MaterialTheme.colorScheme
    val shape = when (accent) {
        Accent.PRIMARY -> MaterialShapes.Cookie9Sided
        Accent.SECONDARY -> MaterialShapes.Clover4Leaf
        Accent.TERTIARY -> MaterialShapes.Gem
    }.toShape()
    val (bg, fg) = when (accent) {
        Accent.PRIMARY -> colors.primaryContainer to colors.onPrimaryContainer
        Accent.SECONDARY -> colors.secondaryContainer to colors.onSecondaryContainer
        Accent.TERTIARY -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    Box(Modifier.size(size).background(bg, shape), contentAlignment = Alignment.Center) {
        AppIcon(icon, modifier = Modifier.size(size * .5f), tint = fg)
    }
}
