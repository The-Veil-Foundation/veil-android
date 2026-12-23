package dev.local.veil.ui

import androidx.compose.animation.core.spring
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

/** Sibling pages move in tab order using native pager physics so swipes track smoothly. */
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
    if (pageIndex < 0 || tabs.isEmpty()) {
        Surface(
            modifier = modifier.fillMaxSize().graphicsLayer {
                if (backProgress > 0f && !reduced) {
                    val scale = 1f - backProgress * 0.04f
                    scaleX = scale
                    scaleY = scale
                }
            },
            color = MaterialTheme.colorScheme.background,
        ) {
            content(page)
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
    val pageSpec = remember { spring<Float>(dampingRatio = 0.94f, stiffness = 460f) }

    LaunchedEffect(page, tabs, reduced) {
        val target = tabs.indexOf(page)
        if (target < 0) return@LaunchedEffect
        if (pagerState.currentPage == target && pagerState.settledPage == target && !pagerState.isScrollInProgress) {
            return@LaunchedEffect
        }
        animatingTo = target
        try {
            if (reduced) {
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
        snapshotFlow { pagerState.settledPage to pagerState.isScrollInProgress }
            .collect { (settled, scrolling) ->
                if (!scrolling && animatingTo == null) {
                    val destination = latestTabs.getOrNull(settled)
                    if (destination != null && destination != latestPage) {
                        latestOnSelect(destination)
                    }
                }
            }
    }

    HorizontalPager(
        state = pagerState,
        userScrollEnabled = swipeEnabled && !LocalTvMode.current && backProgress < 0f,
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
