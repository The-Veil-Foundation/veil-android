package dev.local.veil.ui

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun BulletinHost(
    bulletin: Bulletin?,
    onDismiss: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hostState = remember { SnackbarHostState() }
    val dismiss by rememberUpdatedState(onDismiss)
    var lastKind by remember { mutableStateOf(BulletinKind.INFO) }
    if (bulletin != null) lastKind = bulletin.kind

    LaunchedEffect(bulletin?.id) {
        val current = bulletin ?: return@LaunchedEffect
        hostState.showSnackbar(
            message = current.text,
            withDismissAction = true,
            duration = if (current.kind == BulletinKind.ERROR) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        dismiss(current.id)
    }

    SnackbarHost(hostState = hostState, modifier = modifier.widthIn(max = 560.dp)) { data ->
        val colors = MaterialTheme.colorScheme
        val container = when (lastKind) {
            BulletinKind.ERROR -> colors.errorContainer
            BulletinKind.SUCCESS -> colors.secondaryContainer
            else -> colors.surfaceContainerHigh
        }
        val content = when (lastKind) {
            BulletinKind.ERROR -> colors.onErrorContainer
            BulletinKind.SUCCESS -> colors.onSecondaryContainer
            else -> colors.onSurface
        }
        Snackbar(
            snackbarData = data,
            shape = MaterialTheme.shapes.large,
            containerColor = container,
            contentColor = content,
            dismissActionContentColor = content,
        )
    }
}
