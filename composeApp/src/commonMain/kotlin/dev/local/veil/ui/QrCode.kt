package dev.local.veil.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

class QrMatrix(val size: Int, private val bits: BooleanArray) {
    fun isDark(x: Int, y: Int): Boolean = bits[y * size + x]
}

expect fun encodeQr(text: String): QrMatrix?

/**
 * Styled QR card matching Veil iOS in Material 3 Expressive:
 * rounded dots, sculpted 7×7 finder eyes, a centered Veil shield badge
 * (covered by Level-H error correction), cached into two Paths for 120 FPS rendering.
 */
@Composable
fun QrCode(
    text: String,
    modifier: Modifier = Modifier,
    side: Dp = 248.dp,
    badge: String? = null,
) {
    val matrixState by produceState<Pair<Boolean, QrMatrix?>>(initialValue = false to null, key1 = text) {
        val decoded = withContext(Dispatchers.Default) { encodeQr(text) }
        value = true to decoded
    }
    val ready = matrixState.first
    val matrix = matrixState.second
    var revealed by remember(text) { mutableStateOf(false) }
    LaunchedEffect(ready, text) {
        if (ready) revealed = true
    }

    val cardScale by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.94f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "qr-scale",
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "qr-alpha",
    )

    val brandTint = MaterialTheme.colorScheme.primary

    Surface(
        color = Color.White,
        contentColor = Color.Black,
        shape = RoundedCornerShape(32.dp),
        shadowElevation = 10.dp,
        tonalElevation = 0.dp,
        modifier = modifier.graphicsLayer {
            scaleX = cardScale
            scaleY = cardScale
            alpha = cardAlpha
        },
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(side), contentAlignment = Alignment.Center) {
                if (ready && matrix == null) {
                    Text(
                        tr("Не удалось создать QR: данные слишком длинные", "Could not create the QR code: the data is too long"),
                        color = Color.Black,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                } else if (matrix != null) {
                    val count = matrix.size
                    val logoModules = (ceil(count * 0.22).toInt() or 1)
                    val logoStart = (count - logoModules) / 2
                    val logoRange = logoStart until (logoStart + logoModules)

                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawWithCache {
                                val canvasSide = size.minDimension
                                val cell = canvasSide / count
                                val offsetX = (size.width - canvasSide) / 2f
                                val offsetY = (size.height - canvasSide) / 2f
                                val inset = cell * 0.08f
                                val dotSize = (cell - inset * 2f).coerceAtLeast(1f)
                                val dotCorner = CornerRadius(dotSize * 0.38f, dotSize * 0.38f)

                                val dotsPath = Path()
                                for (y in 0 until count) {
                                    for (x in 0 until count) {
                                        if (!matrix.isDark(x, y)) continue
                                        if (inFinder(x, y, count)) continue
                                        if (x in logoRange && y in logoRange) continue
                                        val left = offsetX + x * cell + inset
                                        val top = offsetY + y * cell + inset
                                        dotsPath.addRoundRect(
                                            RoundRect(left, top, left + dotSize, top + dotSize, dotCorner),
                                        )
                                    }
                                }

                                val eyesRingPath = Path().apply {
                                    fillType = PathFillType.EvenOdd
                                    addFinderEyeRing(offsetX, offsetY, 0, 0, cell)
                                    addFinderEyeRing(offsetX, offsetY, count - 7, 0, cell)
                                    addFinderEyeRing(offsetX, offsetY, 0, count - 7, cell)
                                }
                                addFinderEyeCenter(dotsPath, offsetX, offsetY, 0, 0, cell)
                                addFinderEyeCenter(dotsPath, offsetX, offsetY, count - 7, 0, cell)
                                addFinderEyeCenter(dotsPath, offsetX, offsetY, 0, count - 7, cell)

                                onDrawBehind {
                                    drawPath(dotsPath, color = Color.Black)
                                    drawPath(eyesRingPath, color = Color.Black)
                                }
                            },
                    )

                    val logoSide = side * (logoModules.toFloat() / count.toFloat())
                    Box(
                        modifier = Modifier
                            .size(logoSide)
                            .background(Color.White, RoundedCornerShape(logoSide * 0.28f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        VeilMark(
                            size = logoSide * 0.78f,
                            background = brandTint,
                            foreground = Color.White,
                        )
                    }
                }
            }

            if (!badge.isNullOrBlank()) {
                Text(
                    text = badge.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                    color = Color.Black.copy(alpha = 0.45f),
                )
            }
        }
    }
}

private fun inFinder(x: Int, y: Int, count: Int): Boolean =
    (x < 7 && y < 7) || (x >= count - 7 && y < 7) || (x < 7 && y >= count - 7)

private fun Path.addFinderEyeRing(
    offsetX: Float,
    offsetY: Float,
    gridX: Int,
    gridY: Int,
    cell: Float,
) {
    val left = offsetX + gridX * cell
    val top = offsetY + gridY * cell
    addRoundRect(RoundRect(Rect(left, top, left + cell * 7f, top + cell * 7f), CornerRadius(cell * 2.2f, cell * 2.2f)))
    addRoundRect(RoundRect(Rect(left + cell, top + cell, left + cell * 6f, top + cell * 6f), CornerRadius(cell * 1.5f, cell * 1.5f)))
}

private fun addFinderEyeCenter(
    path: Path,
    offsetX: Float,
    offsetY: Float,
    gridX: Int,
    gridY: Int,
    cell: Float,
) {
    val left = offsetX + gridX * cell
    val top = offsetY + gridY * cell
    path.addRoundRect(
        RoundRect(
            Rect(left + cell * 2f, top + cell * 2f, left + cell * 5f, top + cell * 5f),
            CornerRadius(cell * 1.0f, cell * 1.0f),
        ),
    )
}
