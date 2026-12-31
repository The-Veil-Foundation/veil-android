package dev.local.veil.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GeoSize
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

actual val qrSupported: Boolean = true

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
actual fun QrScannerDialog(onResult: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    var requested by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var torchAvailable by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var delivered by remember { mutableStateOf(false) }
    var decodingImage by remember { mutableStateOf(false) }

    fun deliver(code: String) {
        if (delivered) return
        delivered = true
        onResult(code)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { ok ->
        granted = ok
        if (!ok) {
            error = tr(
                "Без доступа к камере можно выбрать QR из фото или разрешить камеру в настройках.",
                "Without camera access you can pick a QR from photos or allow the camera in settings.",
            )
        }
    }

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        decodingImage = true
        scope.launch {
            val text = withContext(Dispatchers.Default) { runCatching { decodeImage(context, uri) }.getOrNull() }
            decodingImage = false
            if (text != null) {
                deliver(text)
            } else {
                error = tr("На фото не нашлось QR-кода", "No QR code found in the photo")
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!granted && !requested) {
            requested = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val previous = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose {
            if (activity != null && previous != null) activity.requestedOrientation = previous
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val frame: Dp = min(maxWidth * 0.72f, 320.dp)

            val frameShift: Dp = -(maxHeight * 0.04f)

            val controller = remember { mutableStateOf<QrCameraController?>(null) }
            if (granted) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).also { view ->
                            controller.value = QrCameraController(
                                context = ctx,
                                textureView = view,
                                onCode = ::deliver,
                                onError = { message -> if (error == null) error = message },
                                onTorchAvailable = { torchAvailable = it },
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                DisposableEffect(Unit) {
                    onDispose {
                        controller.value?.stop()
                        controller.value = null
                    }
                }
            }

            if (granted) {
                ViewfinderOverlay(frame = frame, shift = frameShift, active = error == null)

                Text(
                    error ?: tr(
                        "Наведите на QR-код подписки или сервера",
                        "Point at a subscription or server QR code",
                    ),
                    color = if (error == null) Color.White else Color(0xFFFFB4AB),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(y = frameShift + frame / 2 + 36.dp)
                        .padding(horizontal = 32.dp),
                )
            }

            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundControl(AppIcons.Close, tr("Закрыть", "Close"), onClick = onDismiss)
                    Text(
                        tr("Сканер QR", "Scan QR"),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    if (granted && torchAvailable) {
                        RoundControl(
                            icon = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            description = tr("Вспышка", "Flashlight"),
                            highlighted = torchOn,
                            onClick = {
                                val c = controller.value ?: return@RoundControl
                                torchOn = !torchOn
                                c.setTorch(torchOn)
                            },
                        )
                    } else {
                        Spacer(Modifier.size(48.dp))
                    }
                }

                Spacer(Modifier.weight(1f))

                if (!granted) {
                    Text(
                        error ?: tr(
                            "Разрешите доступ к камере для сканирования или выберите фото с QR-кодом.",
                            "Allow camera access to scan, or choose a photo with a QR code.",
                        ),
                        color = if (error == null) Color.White else Color(0xFFFFB4AB),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                    )
                    Spacer(Modifier.height(24.dp))
                    PillButton(
                        text = tr("Разрешить камеру", "Allow camera"),
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Spacer(Modifier.height(12.dp))
                }
                PillButton(
                    text = if (decodingImage) tr("Сканирование…", "Scanning…") else tr("Выбрать фото", "Choose photo"),
                    icon = Icons.Rounded.PhotoLibrary,
                    onClick = {
                        if (decodingImage) return@PillButton
                        error = null
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(if (granted) 28.dp else 48.dp))
            }
        }
    }
}

@Composable
private fun ViewfinderOverlay(frame: Dp, shift: Dp, active: Boolean) {
    val corner by animateColorAsState(
        if (active) Color.White else Color.White.copy(alpha = 0.45f),
        animationSpec = tween(160),
        label = "corner",
    )
    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        val side = frame.toPx()
        val radius = 28.dp.toPx()
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f + shift.toPx()
        drawRect(Color.Black.copy(alpha = 0.52f))
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = GeoSize(side, side),
            cornerRadius = CornerRadius(radius, radius),
            blendMode = BlendMode.Clear,
        )

        val stroke = 4.dp.toPx()
        val arm = side * 0.16f
        val inset = stroke / 2f
        val l = left + inset
        val t = top + inset
        val r = left + side - inset
        val b = top + side - inset
        val rr = radius - inset
        val path = Path().apply {

            moveTo(l, t + rr + arm); lineTo(l, t + rr)
            arcTo(androidx.compose.ui.geometry.Rect(l, t, l + 2 * rr, t + 2 * rr), 180f, 90f, false)
            lineTo(l + rr + arm, t)

            moveTo(r - rr - arm, t); lineTo(r - rr, t)
            arcTo(androidx.compose.ui.geometry.Rect(r - 2 * rr, t, r, t + 2 * rr), 270f, 90f, false)
            lineTo(r, t + rr + arm)

            moveTo(r, b - rr - arm); lineTo(r, b - rr)
            arcTo(androidx.compose.ui.geometry.Rect(r - 2 * rr, b - 2 * rr, r, b), 0f, 90f, false)
            lineTo(r - rr - arm, b)

            moveTo(l + rr + arm, b); lineTo(l + rr, b)
            arcTo(androidx.compose.ui.geometry.Rect(l, b - 2 * rr, l + 2 * rr, b), 90f, 90f, false)
            lineTo(l, b - rr - arm)
        }
        drawPath(path, corner, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}

@Composable
private fun RoundControl(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (highlighted) Color.White else Color.Black.copy(alpha = 0.42f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = if (highlighted) Color.Black else Color.White)
    }
}

@Composable
private fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Row(
        modifier
            .widthIn(min = 168.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}
