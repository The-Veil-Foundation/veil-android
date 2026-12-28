package dev.local.veil.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import dev.local.veil.platform.PlatformBackHandler

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> PredictiveNavigation(
    page: T,
    previous: T?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val seek = remember { SeekableTransitionState(page) }
    var progress by remember { mutableStateOf(-1f) }
    val reduced = LocalReduceMotion.current || LocalTvMode.current
    // Linear inside the transition so predictive-back tracks the finger 1:1
    // and animateTo applies a single M3 Emphasized curve without double-easing.
    val linearSlide = remember { tween<IntOffset>(durationMillis = 260, easing = LinearEasing) }
    val linearFloat = remember { tween<Float>(durationMillis = 260, easing = LinearEasing) }
    val linearFadeIn = remember { tween<Float>(durationMillis = 195, delayMillis = 65, easing = LinearEasing) }
    val linearFadeOut = remember { tween<Float>(durationMillis = 100, easing = LinearEasing) }
    val navAnimSpec = remember { tween<Float>(durationMillis = 280, easing = VeilMotion.emphasizedDecelerate) }

    PlatformBackHandler(enabled = previous != null, onProgress = { progress = it }, onBack = onBack)
    LaunchedEffect(page, progress, reduced) {
        if (progress >= 0f && previous != null && !reduced) {
            seek.seekTo(progress, previous)
        } else if (reduced) {
            if (seek.currentState != page || seek.targetState != page) {
                seek.snapTo(page)
            }
        } else if (seek.currentState != page || seek.targetState != page) {
            seek.animateTo(page, navAnimSpec)
        }
    }
    val transition = rememberTransition(seek, label = "predictive-navigation")
    transition.AnimatedContent(
        modifier = modifier,
        transitionSpec = {
            (if (reduced) EnterTransition.None togetherWith ExitTransition.None
            else if (targetState == previous) {
                (slideInHorizontally(linearSlide) { -it / 8 } + fadeIn(linearFadeIn) + scaleIn(linearFloat, initialScale = 0.97f)) togetherWith
                    (slideOutHorizontally(linearSlide) { it / 3 } + fadeOut(linearFadeOut))
            } else {
                (slideInHorizontally(linearSlide) { it / 4 } + fadeIn(linearFadeIn)) togetherWith
                    (slideOutHorizontally(linearSlide) { -it / 8 } + fadeOut(linearFadeOut) + scaleOut(linearFloat, targetScale = 0.97f))
            }) using SizeTransform(clip = false)
        },
    ) { destination ->
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            content(destination)
        }
    }
}
