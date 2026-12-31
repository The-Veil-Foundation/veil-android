package dev.local.veil.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Cubic
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import kotlin.math.min

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object CachedMaterialShapes {
    val Cookie9Sided: Shape @Composable get() = MaterialShapes.Cookie9Sided.toShape()
    val Cookie12Sided: Shape @Composable get() = MaterialShapes.Cookie12Sided.toShape()
    val Clover4Leaf: Shape @Composable get() = MaterialShapes.Clover4Leaf.toShape()
    val Gem: Shape @Composable get() = MaterialShapes.Gem.toShape()
}

object MaterialShapePresets {
    val Circle = RoundedPolygon.circle(numVertices = 16)
    val Cookie = RoundedPolygon(9, rounding = CornerRounding(0.5f))
    val SoftSquare = RoundedPolygon(4, rounding = CornerRounding(0.5f))
}

private fun writeCubics(path: Path, cubics: List<Cubic>) {
    val first = cubics.firstOrNull() ?: return
    path.moveTo(first.anchor0X, first.anchor0Y)
    for (c in cubics) {
        path.cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
    }
    path.close()
}

class CubicsShape(
    private val cubics: List<Cubic>,
    private val rotationDegrees: Float = 0f,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        writeCubics(path, cubics)
        val s = min(size.width, size.height) / 2f
        if (s != 0f) {
            val matrix = Matrix()
            matrix.resetToPivotedTransform(
                pivotX = 0f,
                pivotY = 0f,
                translationX = size.width / 2f,
                translationY = size.height / 2f,
                rotationZ = rotationDegrees,
                scaleX = s,
                scaleY = s,
            )
            path.transform(matrix)
        }
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberMorphShape(
    active: Boolean,
    to: RoundedPolygon = MaterialShapePresets.Cookie,
    turn: Float = 0.6f,
    from: RoundedPolygon = MaterialShapePresets.Circle,
): Shape {
    val t by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (LocalReduceMotion.current || LocalTvMode.current) androidx.compose.animation.core.snap()
            else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "morph",
    )
    val morph = remember(from, to) { Morph(from, to) }
    val clamped = t.coerceIn(0f, 1f)
    val startShape = remember(morph) { CubicsShape(morph.asCubics(0f), rotationDegrees = 0f) }
    val endShape = remember(morph, turn) { CubicsShape(morph.asCubics(1f), rotationDegrees = turn * 60f) }
    return when {
        clamped <= 0.001f -> startShape
        clamped >= 0.999f -> endShape
        else -> remember(morph, clamped, turn) {
            CubicsShape(morph.asCubics(clamped), rotationDegrees = clamped * turn * 60f)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveWavyProgress(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    if (progress != null) {
        LinearWavyProgressIndicator(
            progress = progress,
            modifier = modifier,
            color = color,
            trackColor = trackColor,
            waveSpeed = if (reduced) 0.dp else 10.dp,
        )
    } else {
        LinearWavyProgressIndicator(
            modifier = modifier,
            color = color,
            trackColor = trackColor,
            waveSpeed = if (reduced) 0.dp else 20.dp,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveContainedLoader(
    modifier: Modifier = Modifier,
    diameter: Dp = 44.dp,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    indicatorColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    if (LocalTvMode.current || LocalReduceMotion.current) {
        Box(modifier.size(diameter).clip(CachedMaterialShapes.Cookie9Sided).background(containerColor), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(diameter * 0.45f)) { drawCircle(indicatorColor) }
        }
    } else {
        ContainedLoadingIndicator(
            modifier = modifier.size(diameter),
            containerColor = containerColor,
            indicatorColor = indicatorColor,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveLoader(
    modifier: Modifier = Modifier,
    diameter: Dp = 24.dp,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    if (LocalTvMode.current || LocalReduceMotion.current) {
        Canvas(modifier.progressSemantics().size(diameter)) { drawCircle(color) }
    } else {
        androidx.compose.material3.LoadingIndicator(modifier.size(diameter), color = color)
    }
}

@Composable
fun CookieBadge(
    modifier: Modifier = Modifier,
    diameter: Dp = 48.dp,
    color: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .size(diameter)
            .clip(CachedMaterialShapes.Cookie9Sided)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
