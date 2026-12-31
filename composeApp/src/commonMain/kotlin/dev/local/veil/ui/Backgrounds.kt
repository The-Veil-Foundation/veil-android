package dev.local.veil.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.local.veil.core.AppSettings
import dev.local.veil.core.BackgroundMode

@Composable internal expect fun backgroundPhoto(version: Long): ImageBitmap?
@Composable internal expect fun rememberBackgroundPicker(state: VeilState): (() -> Unit)?
@Composable internal expect fun rememberRemoveBackground(state: VeilState): () -> Unit

@Composable
internal fun serverBackground(settings: AppSettings, label: String): ImageBitmap? {
    if (settings.backgroundMode == BackgroundMode.PHOTO) return backgroundPhoto(settings.backgroundPhotoVersion)
    if (settings.backgroundMode != BackgroundMode.COUNTRY) return null
    val scene = remember(label) { Scenery.detect(label) } ?: return null
    val night = MaterialTheme.colorScheme.surface.luminance() < .4f
    return remember(scene, night) { renderScenery(scene, night, 900, 600) }
}

internal fun Modifier.cover(image: ImageBitmap) = drawWithCache {
    val scale = maxOf(size.width / image.width, size.height / image.height)
    val dst = IntSize((image.width * scale).toInt(), (image.height * scale).toInt())
    val offset = IntOffset((size.width.toInt() - dst.width) / 2, (size.height.toInt() - dst.height) / 2)
    val shade = Brush.verticalGradient(
        0f to Color(0xB3001020), .28f to Color(0x71001020), .46f to Color.Transparent,
        .70f to Color.Transparent, .85f to Color(0x95001020), 1f to Color(0xCF001020),
    )
    onDrawBehind {
        drawImage(image, dstOffset = offset, dstSize = dst)
        drawRect(shade)
    }
}

@Composable
internal fun BackgroundSettings(state: VeilState) {
    val settings = state.settings
    val pick = rememberBackgroundPicker(state)
    val remove = rememberRemoveBackground(state)
    val selected = state.selected
    val name = selected?.let { state.displayName(it) + " " + it.name }.orEmpty()
    val image = serverBackground(settings, name)
    val scheme = MaterialTheme.colorScheme
    val hasPhoto = settings.backgroundPhotoVersion != 0L
    fun choose(mode: BackgroundMode) = state.saveSettings(state.settings.copy(backgroundMode = mode))
    SettingsGroup(
        title = tr("Фон подключения и виджета", "Connection and widget background"),
        icon = AppIcons.Global,
        rows = buildList<@Composable () -> Unit> {
            add {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(162.dp)
                        .then(if (image != null) Modifier.cover(image) else Modifier.valley(scheme.primaryContainer, scheme.primary)),
                )
            }
            add {
                SegmentChoice(
                    title = tr("Пейзаж", "Landscape"),
                    subtitle = if (settings.backgroundMode == BackgroundMode.COUNTRY) {
                        tr("Страна определяется по флагу или названию сервера", "Country comes from the flag or server name")
                    } else {
                        null
                    },
                    options = buildList {
                        add(SegmentOption(tr("По стране", "Country"), settings.backgroundMode == BackgroundMode.COUNTRY) { choose(BackgroundMode.COUNTRY) })
                        add(SegmentOption("Veil", settings.backgroundMode == BackgroundMode.VEIL) { choose(BackgroundMode.VEIL) })
                        if (hasPhoto) add(SegmentOption(tr("Моё фото", "My photo"), settings.backgroundMode == BackgroundMode.PHOTO) { choose(BackgroundMode.PHOTO) })
                    },
                )
            }
            if (pick != null) add {
                SegmentAction(
                    title = if (hasPhoto) tr("Заменить фото", "Change photo") else tr("Выбрать из галереи", "Choose from gallery"),
                    icon = AppIcons.Add,
                    onClick = pick,
                )
            }
            if (hasPhoto) add {
                SegmentAction(tr("Удалить фон из Veil", "Remove photo from Veil"), icon = AppIcons.Trash,
                    onClick = remove)
            }
        },
    )
}
