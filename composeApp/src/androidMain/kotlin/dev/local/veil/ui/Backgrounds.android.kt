package dev.local.veil.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.AtomicFile
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import dev.local.veil.core.BackgroundMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val PHOTO_LIMIT = 1440
private fun photoFile(context: Context) = AtomicFile(File(context.filesDir, "background.jpg"))

internal fun readBackground(context: Context, sample: Int = 1): Bitmap? = runCatching {
    photoFile(context).openRead().use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}.getOrNull()

private fun importBackground(context: Context, uri: Uri) {
    val resolver = context.contentResolver
    val image = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = PHOTO_LIMIT.toDouble() / maxOf(w, h)
            if (scale < 1) decoder.setTargetSize(maxOf(1, (w * scale).toInt()), maxOf(1, (h * scale).toInt()))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        fun open() = checkNotNull(resolver.openInputStream(uri))
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, options) }
        require(options.outWidth > 0 && options.outHeight > 0)
        options.inJustDecodeBounds = false
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > PHOTO_LIMIT) {
            options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
        }
        val raw = checkNotNull(open().use { BitmapFactory.decodeStream(it, null, options) })
        val orientation = runCatching {
            open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
        }.getOrDefault(1)
        val matrix = Matrix().apply {
            when (orientation) {
                3, 4 -> setRotate(180f)
                5, 6 -> setRotate(90f)
                7, 8 -> setRotate(-90f)
            }
            if (orientation in listOf(2, 4, 5, 7)) postScale(-1f, 1f)
        }
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    }
    val file = photoFile(context)
    val stream = file.startWrite()
    try {
        check(image.compress(Bitmap.CompressFormat.JPEG, 92, stream))
        file.finishWrite(stream)
    } catch (failure: Exception) {
        file.failWrite(stream)
        throw failure
    } finally {
        image.recycle()
    }
}

@Composable
internal actual fun backgroundPhoto(version: Long): ImageBitmap? {
    val context = LocalContext.current.applicationContext
    val image by produceState<ImageBitmap?>(null, version) {
        value = withContext(Dispatchers.IO) { readBackground(context)?.asImageBitmap() }
    }
    return image
}

@Composable
internal actual fun rememberBackgroundPicker(state: VeilState): (() -> Unit)? {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    fun error() = state.showBulletin(tr("Не удалось открыть фото", "Could not open photo"), BulletinKind.ERROR)
    val launcher = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) { importBackground(context, uri) }
                state.saveSettings(state.settings.copy(
                    backgroundMode = BackgroundMode.PHOTO, backgroundPhotoVersion = System.currentTimeMillis(),
                ))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error()
            }
        }
    }
    return {
        try {
            launcher.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        } catch (_: android.content.ActivityNotFoundException) {
            error()
        }
    }
}

@Composable
internal actual fun rememberRemoveBackground(state: VeilState): () -> Unit {
    val context = LocalContext.current.applicationContext
    return {
        photoFile(context).delete()
        val mode = state.settings.backgroundMode
        state.saveSettings(state.settings.copy(
            backgroundMode = if (mode == BackgroundMode.PHOTO) BackgroundMode.COUNTRY else mode,
            backgroundPhotoVersion = 0L,
        ))
    }
}
