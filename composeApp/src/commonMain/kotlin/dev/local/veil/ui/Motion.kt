package dev.local.veil.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
internal fun rememberNoUpwardPullNestedScroll(): NestedScrollConnection = remember {
    object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset = if (available.y < 0f) Offset(0f, available.y) else Offset.Zero

        override suspend fun onPostFling(
            consumed: Velocity,
            available: Velocity,
        ): Velocity = if (available.y < 0f) Velocity(0f, available.y) else Velocity.Zero
    }
}

internal val LocalReduceMotion = staticCompositionLocalOf { false }

internal object VeilMotion {
    /** Material 3 Emphasized Decelerate (entries, fade-through, shared axis). */
    val emphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    /** Material 3 Emphasized Accelerate (exits). */
    val emphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    /** Material 3 Standard curve. */
    val standard = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    val fastSpatial = spring<Float>(dampingRatio = 0.9f, stiffness = 1400f)
    val defaultSpatial = spring<Float>(dampingRatio = 0.9f, stiffness = 700f)
    val slowSpatial = spring<Float>(dampingRatio = 0.9f, stiffness = 300f)
    val fastEffects = spring<Float>(dampingRatio = 1f, stiffness = 3800f)
    val defaultEffects = spring<Float>(dampingRatio = 1f, stiffness = 1600f)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun pressScale(source: MutableInteractionSource, pressed: Float = 0.95f): Float {
    if (LocalTvMode.current || LocalReduceMotion.current) return 1f
    val isPressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressed else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "press",
    )
    return scale
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Modifier.staggerIn(seen: MutableSet<Any>, key: Any, index: Int): Modifier {
    if (LocalTvMode.current || LocalReduceMotion.current) return this
    val already = remember { key in seen }
    val progress = remember { Animatable(if (already) 1f else 0f) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        if (!already) {
            delay(index.coerceIn(0, 6) * 10L)
            progress.animateTo(1f, spec)
            seen += key
        }
    }
    return graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 16.dp.toPx()
        val s = 0.96f + 0.04f * p
        scaleX = s
        scaleY = s
    }
}
