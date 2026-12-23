package dev.local.veil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
internal actual fun rememberConfigFilePicker(onResult: (ConfigFileResult) -> Unit): (() -> Unit)? {
    val scope = rememberCoroutineScope()
    val callback = rememberUpdatedState(onResult)
    return {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dialog = FileDialog(null as Frame?, "Import config", FileDialog.LOAD)
                    dialog.isVisible = true
                    val dir = dialog.directory
                    val file = dialog.file
                    if (dir == null || file == null) {
                        ConfigFileResult.Cancelled
                    } else {
                        val target = File(dir, file)
                        if (target.length() > 4 * 1024 * 1024) ConfigFileResult.TooLarge
                        else ConfigFileResult.Loaded(target.readText(Charsets.UTF_8).trim(), target.name)
                    }
                }.getOrDefault(ConfigFileResult.Unreadable)
            }
            callback.value(result)
        }
    }
}
