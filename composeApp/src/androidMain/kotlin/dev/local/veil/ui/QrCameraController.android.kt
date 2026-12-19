package dev.local.veil.ui

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import android.view.Surface
import android.view.TextureView
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal class QrCameraController(
    context: Context,
    private val textureView: TextureView,
    private val onCode: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onTorchAvailable: (Boolean) -> Unit,
) {
    private val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val thread = HandlerThread("veil-qr").apply { start() }
    private val handler = Handler(thread.looper)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val reader = MultiFormatReader().apply { setHints(QR_HINTS) }
    private var frameIndex = 0
    private var sensorOrientation = 90
    private var zoomRatio: Float? = null

    private var cameraId: String? = null
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var images: ImageReader? = null
    private var previewSize: Size? = null
    private var luminance = ByteArray(0)
    private var lastFrameAt = 0L
    private var torch = false
    private var requestBuilder: CaptureRequest.Builder? = null
    private var reportedError = false

    @Volatile private var closed = false

    init {
        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                openCamera(width, height)
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                previewSize?.let { configureTransform(width, height, it) }
            }

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                stop()
                return true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
        }
    }

    fun setTorch(on: Boolean) {
        handler.post {
            val builder = requestBuilder ?: return@post
            val s = session ?: return@post
            torch = on
            builder.set(
                CaptureRequest.FLASH_MODE,
                if (on) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF,
            )
            runCatching { s.setRepeatingRequest(builder.build(), null, handler) }
        }
    }

    private fun openCamera(viewWidth: Int, viewHeight: Int) {
        if (closed) return
        val id = runCatching { pickCameraId() }.getOrNull()
        if (id == null) {
            fail(tr("Камера не найдена", "No camera found"))
            return
        }
        cameraId = id
        val characteristics = runCatching { manager.getCameraCharacteristics(id) }.getOrNull()
        val map = characteristics?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        if (characteristics == null || map == null) {
            fail(tr("Камера недоступна", "Camera is unavailable"))
            return
        }

        sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        zoomRatio = chooseZoom(characteristics)
        val preview = choosePreviewSize(map, viewWidth, viewHeight)
        val analysis = chooseAnalysisSize(map, preview)
        previewSize = preview
        textureView.surfaceTexture?.setDefaultBufferSize(preview.width, preview.height)
        if (viewWidth > 0 && viewHeight > 0) configureTransform(viewWidth, viewHeight, preview)

        val imageReader = runCatching {
            ImageReader.newInstance(analysis.width, analysis.height, ImageFormat.YUV_420_888, 2)
        }.getOrNull()
        if (imageReader == null) {
            fail(tr("Не удалось получить кадры камеры", "Could not read camera frames"))
            return
        }
        images = imageReader
        imageReader.setOnImageAvailableListener({ r -> drainFrame(r) }, handler)

        val flash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        mainHandler.post { if (!closed) onTorchAvailable(flash) }

        runCatching {
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    if (closed) {
                        camera.close()
                        return
                    }
                    device = camera
                    startSession(camera, imageReader)
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    device = null
                }

                override fun onError(camera: CameraDevice, errorCode: Int) {
                    camera.close()
                    device = null
                    fail(
                        tr(
                            "Камера занята другим приложением или недоступна",
                            "The camera is busy or unavailable",
                        ),
                    )
                }
            }, handler)
        }.onFailure {
            fail(tr("Не удалось открыть камеру: ${it.message}", "Could not open the camera: ${it.message}"))
        }
    }

    private fun startSession(camera: CameraDevice, imageReader: ImageReader) {
        val surfaceTexture = textureView.surfaceTexture
        if (surfaceTexture == null) {
            fail(tr("Превью недоступно", "Preview is unavailable"))
            return
        }
        val preview = Surface(surfaceTexture)
        runCatching {
            camera.createCaptureSession(
                listOf(preview, imageReader.surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) {
                        if (closed) {
                            s.close()
                            return
                        }
                        session = s
                        val builder = runCatching {
                            camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                addTarget(preview)
                                addTarget(imageReader.surface)
                                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                                set(
                                    CaptureRequest.CONTROL_AF_MODE,
                                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                                )
                                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)

                                if (android.os.Build.VERSION.SDK_INT >= 30) {
                                    zoomRatio?.let { set(CaptureRequest.CONTROL_ZOOM_RATIO, it) }
                                }
                                if (torch) set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                            }
                        }.getOrNull() ?: return
                        requestBuilder = builder
                        runCatching { s.setRepeatingRequest(builder.build(), null, handler) }
                            .onFailure { fail(tr("Камера не запустилась", "The camera did not start")) }
                    }

                    override fun onConfigureFailed(s: CameraCaptureSession) {
                        fail(tr("Не удалось настроить камеру", "Could not configure the camera"))
                    }
                },
                handler,
            )
        }.onFailure {
            fail(tr("Не удалось настроить камеру: ${it.message}", "Could not configure the camera: ${it.message}"))
        }
    }

    private fun drainFrame(imageReader: ImageReader) {
        val image = runCatching { imageReader.acquireLatestImage() }.getOrNull() ?: return
        try {
            if (closed) return

            val now = SystemClock.elapsedRealtime()
            if (now - lastFrameAt < 40L) return
            lastFrameAt = now
            val text = decode(image)
            if (!text.isNullOrBlank() && !closed) {
                closed = true
                mainHandler.post { onCode(text) }
            }
        } catch (_: Throwable) {

        } finally {
            runCatching { image.close() }
        }
    }

    private fun decode(image: Image): String? {
        val plane = image.planes.firstOrNull() ?: return null
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return null
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        if (luminance.size != width * height) luminance = ByteArray(width * height)
        val data = luminance

        if (rowStride == width) {
            buffer.rewind()
            buffer.get(data, 0, min(buffer.remaining(), data.size))
        } else {

            var out = 0
            var y = 0
            while (y < height && out < data.size) {
                val start = y * rowStride
                if (start >= buffer.limit()) break
                val length = min(width, buffer.limit() - start)
                buffer.position(start)
                buffer.get(data, out, length)
                out += length
                y++
            }
        }

        val index = frameIndex++
        val side = (min(width, height) * 0.85f).toInt()
        val source: LuminanceSource = if (index % 3 == 2) {
            PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
        } else {
            PlanarYUVLuminanceSource(
                data, width, height, (width - side) / 2, (height - side) / 2, side, side, false,
            )
        }
        return reader.decodeAll(source, thorough = index % 2 == 1)
    }

    private fun pickCameraId(): String? {
        val ids = manager.cameraIdList
        return ids.firstOrNull { candidate ->
            manager.getCameraCharacteristics(candidate).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: ids.firstOrNull()
    }

    private fun choosePreviewSize(
        map: android.hardware.camera2.params.StreamConfigurationMap,
        viewWidth: Int,
        viewHeight: Int,
    ): Size {
        val sizes = map.getOutputSizes(SurfaceTexture::class.java)?.toList().orEmpty()
        if (sizes.isEmpty()) return Size(1920, 1080)
        val viewRatio = if (viewWidth > 0 && viewHeight > 0) {
            max(viewWidth, viewHeight).toFloat() / min(viewWidth, viewHeight)
        } else {
            16f / 9f
        }

        val targetRatio = min(viewRatio, 16f / 9f)
        val candidates = sizes.filter { it.width <= 1920 && it.height <= 1080 && it.height >= 480 }
            .ifEmpty { sizes }
        return candidates.minByOrNull { size ->
            val ratio = max(size.width, size.height).toFloat() / min(size.width, size.height)
            abs(ratio - targetRatio) * 4_000_000 + abs(size.width * size.height - 1_920 * 1_080)
        } ?: sizes.first()
    }

    private fun chooseAnalysisSize(
        map: android.hardware.camera2.params.StreamConfigurationMap,
        preview: Size,
    ): Size {
        val sizes = map.getOutputSizes(ImageFormat.YUV_420_888)?.toList().orEmpty()
        if (sizes.isEmpty()) return Size(1280, 720)
        val previewRatio = preview.width.toFloat() / preview.height
        val usable = sizes.filter { it.width * it.height <= 1920 * 1080 && it.height >= 480 }
            .ifEmpty { sizes.filter { it.width * it.height <= 1920 * 1080 } }
            .ifEmpty { sizes }
        return usable.minByOrNull { size ->
            abs(size.width.toFloat() / size.height - previewRatio) * 4_000_000 +
                abs(size.width * size.height - 1_920 * 1_080)
        } ?: Size(1280, 720)
    }

    private fun chooseZoom(characteristics: CameraCharacteristics): Float? {
        if (android.os.Build.VERSION.SDK_INT < 30) return null
        val range = characteristics.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) ?: return null
        if (range.upper < 1.5f) return null
        return 1.5f.coerceIn(range.lower, range.upper)
    }

    private fun configureTransform(viewWidth: Int, viewHeight: Int, preview: Size) {
        if (viewWidth <= 0 || viewHeight <= 0) return
        val rotation = textureView.display?.rotation ?: Surface.ROTATION_0
        val displayDegrees = when (rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        val vw = viewWidth.toFloat()
        val vh = viewHeight.toFloat()
        val cx = vw / 2f
        val cy = vh / 2f
        val matrix = Matrix()

        val sensorSideways = sensorOrientation % 180 != 0
        val naturalW = if (sensorSideways) preview.height.toFloat() else preview.width.toFloat()
        val naturalH = if (sensorSideways) preview.width.toFloat() else preview.height.toFloat()

        val displaySideways = displayDegrees % 180 != 0
        val contentW = if (displaySideways) naturalH else naturalW
        val contentH = if (displaySideways) naturalW else naturalH

        if (displaySideways) {

            val viewRect = RectF(0f, 0f, vw, vh)
            val bufferRect = RectF(0f, 0f, preview.height.toFloat(), preview.width.toFloat())
            bufferRect.offset(cx - bufferRect.centerX(), cy - bufferRect.centerY())
            matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
            val scale = max(vh / preview.height, vw / preview.width)
            matrix.postScale(scale, scale, cx, cy)
            matrix.postRotate(-displayDegrees.toFloat(), cx, cy)
        } else {
            val scale = max(vw / contentW, vh / contentH)
            matrix.setScale(contentW * scale / vw, contentH * scale / vh, cx, cy)
            if (displayDegrees == 180) matrix.postRotate(180f, cx, cy)
        }
        textureView.setTransform(matrix)
    }

    private fun fail(message: String) {
        if (closed || reportedError) return
        reportedError = true
        mainHandler.post { onError(message) }
    }

    fun stop() {
        closed = true
        requestBuilder = null
        runCatching { session?.stopRepeating() }
        runCatching { session?.close() }
        session = null
        runCatching { device?.close() }
        device = null
        runCatching { images?.close() }
        images = null
        runCatching { thread.quitSafely() }
    }
}
