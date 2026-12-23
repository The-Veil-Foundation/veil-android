package dev.local.veil.ui

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_CONFIG_FILE_BYTES = 4 * 1024 * 1024

@Composable
internal actual fun rememberConfigFilePicker(onResult: (ConfigFileResult) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val available = remember(context) {
        Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .resolveActivity(context.packageManager) != null
    }
    val scope = rememberCoroutineScope()
    val callback = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            callback.value(ConfigFileResult.Cancelled)
        } else {
            scope.launch {
                val result = try {
                    withContext(Dispatchers.IO) {
                        val name = runCatching {
                            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                                if (c.moveToFirst()) c.getString(0) else null
                            }
                        }.getOrNull().orEmpty()
                        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                            val out = java.io.ByteArrayOutputStream()
                            val buf = ByteArray(16 * 1024)
                            var total = 0
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                total += n
                                if (total > MAX_CONFIG_FILE_BYTES) return@withContext ConfigFileResult.TooLarge
                                out.write(buf, 0, n)
                            }
                            out.toByteArray()
                        } ?: return@withContext ConfigFileResult.Unreadable
                        val text = String(bytes, Charsets.UTF_8).trim()
                        if (text.isEmpty()) ConfigFileResult.Unreadable else ConfigFileResult.Loaded(text, name)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    ConfigFileResult.Unreadable
                }
                callback.value(result)
            }
        }
    }
    if (!available) return null
    return {
        try {
            launcher.launch(arrayOf("*/*"))
        } catch (_: android.content.ActivityNotFoundException) {
            callback.value(ConfigFileResult.Unreadable)
        }
    }
}
