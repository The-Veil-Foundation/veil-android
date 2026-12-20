package dev.local.veil.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

@Composable internal actual fun backgroundPhoto(version: Long): ImageBitmap? = null
@Composable internal actual fun rememberBackgroundPicker(state: VeilState): (() -> Unit)? = null
@Composable internal actual fun rememberRemoveBackground(state: VeilState): () -> Unit = {}
