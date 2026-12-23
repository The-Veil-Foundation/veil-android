package dev.local.veil.ui

import androidx.compose.runtime.Composable

internal sealed interface ConfigFileResult {
    data class Loaded(val text: String, val name: String) : ConfigFileResult
    data object Cancelled : ConfigFileResult
    data object TooLarge : ConfigFileResult
    data object Unreadable : ConfigFileResult
}

@Composable
internal expect fun rememberConfigFilePicker(onResult: (ConfigFileResult) -> Unit): (() -> Unit)?
