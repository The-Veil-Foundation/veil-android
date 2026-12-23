package dev.local.veil.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RefreshableBox(
    enabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (enabled) {
        val state = rememberPullToRefreshState()
        val reduced = LocalReduceMotion.current || LocalTvMode.current
        PullToRefreshBox(
            state = state,
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = modifier,
            indicator = {
                Box(
                    Modifier.align(Alignment.TopCenter)
                        .size(width = 56.dp, height = 160.dp)
                        .clipToBounds(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val indicatorModifier = Modifier
                        .size(48.dp)
                        .graphicsLayer {
                            val pullPx = state.distanceFraction * PullToRefreshDefaults.PositionalThreshold.toPx()
                            translationY = pullPx - size.height
                            val alphaFrac = (state.distanceFraction * 2f).coerceIn(0f, 1f)
                            alpha = if (isRefreshing) 1f else alphaFrac
                        }
                    if (isRefreshing) {
                        if (reduced) {
                            ExpressiveContainedLoader(modifier = indicatorModifier, diameter = 48.dp)
                        } else {
                            ContainedLoadingIndicator(
                                modifier = indicatorModifier,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                indicatorColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    } else if (!reduced) {
                        ContainedLoadingIndicator(
                            progress = { state.distanceFraction.coerceIn(0f, 1f) },
                            modifier = indicatorModifier,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            indicatorColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    } else {
                        ExpressiveContainedLoader(modifier = indicatorModifier, diameter = 48.dp)
                    }
                }
            },
            content = content,
        )
    } else {
        Box(modifier = modifier, content = content)
    }
}
