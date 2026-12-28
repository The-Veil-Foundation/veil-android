package dev.local.veil.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import dev.local.veil.platform.PlatformBackHandler
import kotlin.math.abs

/**
 * Top-level tab navigation.
 *
 * By default (Material 3 guideline for bottom navigation bars) uses **Fade Through**:
 * outgoing screen fades out quickly while the incoming screen fades in with a subtle
 * scale (0.96 -> 1.0) using Emphasized Decelerate — no flying across intermediate tabs.
 *
 * When [swipeEnabled] is on, uses [HorizontalPager] for 1:1 finger tracking, and jumps
 * directly without dragging through intermediate pages when tapping non-adjacent tabs.
 */
@Composable
internal fun <T> TabNavigation(
    page: T,
    tabs: List<T>,
    pageOrder: (T) -> Int,
    previous: T?,
    onSelect: (T) -> Unit,
    swipeEnabled: Boolean,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val reduced = !animationsEnabled || LocalReduceMotion.current || LocalTvMode.current
    var backProgress by remember { mutableStateOf(-1f) }

    PlatformBackHandler(
        enabled = previous != null,
        onProgress = { backProgress = it },
        onBack = {
            backProgress = -1f
            previous?.let(onSelect)
        },
    )

    val pageIndex = tabs.indexOf(page)
    val usePager = swipeEnabled && !LocalTvMode.current && pageIndex >= 0 && tabs.isNotEmpty()

    if (!usePager) {
        val enterFade = remember { tween<Float>(durationMillis = 190, delayMillis = 45, easing = VeilMotion.emphasizedDecelerate) }
        val enterScale = remember { tween<Float>(durationMillis = 220, delayMillis = 45, easing = VeilMotion.emphasizedDecelerate) }
        val exitFade = remember { tween<Float>(durationMillis = 75, easing = VeilMotion.emphasizedAccelerate) }

        AnimatedContent(
            targetState = page,
            transitionSpec = {
                (if (reduced) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(enterFade) + scaleIn(enterScale, initialScale = 0.96f)) togetherWith
                        fadeOut(exitFade)
                }) using SizeTransform(clip = false)
            },
            modifier = modifier.fillMaxSize().graphicsLayer {
                if (backProgress > 0f && !reduced) {
                    val scale = 1f - backProgress * 0.04f
                    scaleX = scale
                    scaleY = scale
                }
            },
            label = "tab-fade-through",
        ) { destination ->
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                content(destination)
            }
        }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = pageIndex,
        pageCount = { tabs.size },
    )
    val latestPage by rememberUpdatedState(page)
    val latestTabs by rememberUpdatedState(tabs)
    val latestOnSelect by rememberUpdatedState(onSelect)
    var animatingTo by remember { mutableStateOf<Int?>(null) }
    val pageSpec = remember { spring<Float>(dampingRatio = 1f, stiffness = 560f) }

    LaunchedEffect(page, tabs, reduced) {
        val target = tabs.indexOf(page)
        if (target < 0) return@LaunchedEffect
        // If the pager is already on target (e.g. user is swiping/flinging there),
        // don't interrupt their gesture.
        if (pagerState.currentPage == target) {
            return@LaunchedEffect
        }
        animatingTo = target
        try {
            // Avoid dragging across intermediate tabs (composing heavy unseen screens mid-flight).
            if (reduced || abs(target - pagerState.currentPage) > 1) {
                pagerState.scrollToPage(target)
            } else {
                pagerState.animateScrollToPage(
                    target,
                    animationSpec = pageSpec,
                )
            }
        } finally {
            if (animatingTo == target) animatingTo = null
        }
    }

    LaunchedEffect(pagerState) {
        // React immediately on currentPage (midpoint crossing) instead of waiting for settledPage,
        // so the navigation bar and top bar stay in sync with swipes.
        snapshotFlow { pagerState.currentPage }
            .collect { current ->
                if (animatingTo == null) {
                    val destination = latestTabs.getOrNull(current)
                    if (destination != null && destination != latestPage) {
                        latestOnSelect(destination)
                    }
                }
            }
    }

    HorizontalPager(
        state = pagerState,
        userScrollEnabled = backProgress < 0f,
        beyondViewportPageCount = 1,
        key = { index -> tabs.getOrNull(index) ?: index },
        modifier = modifier.fillMaxSize().graphicsLayer {
            if (backProgress > 0f && !reduced) {
                val scale = 1f - backProgress * 0.04f
                scaleX = scale
                scaleY = scale
            }
        },
    ) { index ->
        val destination = tabs.getOrNull(index) ?: return@HorizontalPager
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            content(destination)
        }
    }
}
