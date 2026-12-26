package dev.local.veil.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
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

object Md3Shapes {
    val xs = 8.dp
    val sm = 12.dp
    val md = 20.dp
    val lg = 28.dp
    val xl = 36.dp

    val card = RoundedCornerShape(lg)
    val cardLarge = RoundedCornerShape(xl)
    val segmentOuter = RoundedCornerShape(lg)
    val segmentInner = RoundedCornerShape(10.dp)
    val sheet = RoundedCornerShape(topStart = xl, topEnd = xl)
    val dialog = RoundedCornerShape(lg)
    val pill = RoundedCornerShape(percent = 50)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object CachedMaterialShapes {
    val Cookie7Sided: Shape @Composable get() = MaterialShapes.Cookie7Sided.toShape()
    val Cookie9Sided: Shape @Composable get() = MaterialShapes.Cookie9Sided.toShape()
    val Cookie12Sided: Shape @Composable get() = MaterialShapes.Cookie12Sided.toShape()
    val Clover4Leaf: Shape @Composable get() = MaterialShapes.Clover4Leaf.toShape()
    val Clover8Leaf: Shape @Composable get() = MaterialShapes.Clover8Leaf.toShape()
    val SoftBurst: Shape @Composable get() = MaterialShapes.SoftBurst.toShape()
    val Sunny: Shape @Composable get() = MaterialShapes.Sunny.toShape()
    val VerySunny: Shape @Composable get() = MaterialShapes.VerySunny.toShape()
    val Gem: Shape @Composable get() = MaterialShapes.Gem.toShape()
    val Flower: Shape @Composable get() = MaterialShapes.Flower.toShape()
    val Ghostish: Shape @Composable get() = MaterialShapes.Ghostish.toShape()
}

object MaterialShapePresets {
    val Circle = RoundedPolygon.circle(numVertices = 16)
    val SoftTriangle = RoundedPolygon(3, rounding = CornerRounding(0.4f))
    val Clover = RoundedPolygon(4, rounding = CornerRounding(0.6f))
    val SoftPentagon = RoundedPolygon(5, rounding = CornerRounding(0.45f))
    val Flower = RoundedPolygon(6, rounding = CornerRounding(0.45f))
    val Sunny = RoundedPolygon(8, rounding = CornerRounding(0.35f))
    val Cookie = RoundedPolygon(9, rounding = CornerRounding(0.5f))
    val Scallop = RoundedPolygon(12, rounding = CornerRounding(0.35f))
    val SoftSquare = RoundedPolygon(4, rounding = CornerRounding(0.5f))
    val Burst = RoundedPolygon(12, rounding = CornerRounding(0.18f))
    val Diamond = RoundedPolygon(4, rounding = CornerRounding(0.25f)).also {

    }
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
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
internal fun PullLoadingShape(progress: () -> Float) {
    val morph = remember { Morph(RoundedPolygon.circle().normalized(), LoadingShapes.sequence.first()) }
    val path = remember { Path() }
    val matrix = remember { Matrix() }
    val color = MaterialTheme.colorScheme.onSecondaryContainer
    Canvas(Modifier.size(36.dp)) {
        val fraction = progress().coerceIn(0f, 1f)
        path.reset()
        writeCubics(path, morph.asCubics(fraction))
        matrix.reset()
        matrix.scale(size.width * .72f, size.height * .72f)
        path.transform(matrix)
        path.translate(center - path.getBounds().center)
        rotate(-progress() * 180f) { drawPath(path, color) }
    }
}

@Composable
fun CookieBadge(
    modifier: Modifier = Modifier,
    diameter: Dp = 48.dp,
    color: Color = MaterialTheme.colorScheme.secondaryContainer,
    spinning: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (LocalTvMode.current || LocalReduceMotion.current || !spinning) {
        val staticCookiePath = remember { cookiePathForBadge() }
        Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val s = min(size.width, size.height) / 2f
                translate(left = cx, top = cy) {
                    scale(scale = s, pivot = Offset.Zero) {
                        drawPath(staticCookiePath, color)
                    }
                }
            }
            content()
        }
        return
    }
    val spin = rememberInfiniteTransition(label = "cookie")
    val rotation by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(12000, easing = LinearEasing)),
        label = "cookie-rotation",
    )
    val cookiePath = remember { Path().also { writeCubics(it, MaterialShapePresets.Cookie.cubics) } }

    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val s = min(size.width, size.height) / 2f
            rotate(degrees = if (spinning) rotation else 0f, pivot = Offset(cx, cy)) {
                translate(left = cx, top = cy) {
                    scale(scale = s, pivot = Offset.Zero) {
                        drawPath(cookiePath, color)
                    }
                }
            }
        }
        content()
    }
}

private fun cookiePathForBadge(): Path =
    Path().also { writeCubics(it, MaterialShapePresets.Cookie.cubics) }

@Composable
fun VpnConnectSpinner(
    modifier: Modifier = Modifier,
    diameter: Dp = 22.dp,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    ExpressiveLoader(modifier = modifier, diameter = diameter, color = color)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StatusShape(connected: Boolean, working: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val color by animateColorAsState(
        when {
            connected -> scheme.primary
            working -> scheme.tertiary
            else -> scheme.outline
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "status-shape-color",
    )
    if (working) {
        ExpressiveLoader(modifier, 18.dp, color)
    } else {
        val shape = rememberMorphShape(active = connected, to = MaterialShapePresets.SoftPentagon)
        Box(modifier.size(18.dp).clip(shape).background(color))
    }
}
