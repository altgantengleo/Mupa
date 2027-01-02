package com.xeno.mupa.ui.kita

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.kita.QrCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

/** Pratinjau kamera belakang yang membaca kode QR. Gambarnya tidak disimpan. Izin kamera harus sudah ada. */
@Composable
internal fun QrScanner(onCode: (String) -> Unit, onError: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val code by rememberUpdatedState(onCode)
    val error by rememberUpdatedState(onError)
    val view = remember { TextureView(context) }
    val camera = remember { ScannerCamera(context, view, { code(it) }, { error() }) }
    LifecycleResumeEffect(camera) {
        camera.start()
        onPauseOrDispose { camera.stop() }
    }
    DisposableEffect(camera) { onDispose { camera.stop() } }
    AndroidView(factory = { view }, modifier = modifier)
}

private class ScannerCamera(
    private val context: Context,
    private val view: TextureView,
    private val onCode: (String) -> Unit,
    private val onError: () -> Unit,
) : TextureView.SurfaceTextureListener {
    private val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var surface: Surface? = null
    private var size = Size(1280, 720)

    /** Naik tiap berhenti, supaya balasan kamera yang terlambat tidak menghidupkannya lagi. */
    @Volatile
    private var turn = 0
    private var bytes = ByteArray(0)

    fun start() {
        if (thread != null) return
        view.surfaceTextureListener = this
        thread = HandlerThread("mupa-qr").also {
            it.start()
            handler = Handler(it.looper)
        }
        view.surfaceTexture?.let { open(it) }
    }

    fun stop() {
        turn++
        quietly { session?.close() }
        quietly { device?.close() }
        quietly { reader?.close() }
        quietly { surface?.release() }
        session = null
        device = null
        reader = null
        surface = null
        thread?.quitSafely()
        thread = null
        handler = null
    }

    @SuppressLint("MissingPermission")
    private fun open(texture: SurfaceTexture) {
        val started = turn
        val work = handler ?: return
        if (device != null || reader != null) return
        try {
            val ids = manager.cameraIdList
            val id = ids.firstOrNull { manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
                ?: ids.firstOrNull() ?: return onError()
            val info = manager.getCameraCharacteristics(id)
            val sizes = info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
            size = sizes.minByOrNull { abs(it.width - 1280) + abs(it.height - 720) } ?: size
            texture.setDefaultBufferSize(size.width, size.height)
            fit()
            val preview = Surface(texture).also { surface = it }
            val frames = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2).also { reader = it }
            frames.setOnImageAvailableListener({ read(it, started) }, work)
            manager.openCamera(
                id,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) = view.post {
                        if (started != turn) return@post camera.close()
                        device = camera
                        preview(camera, preview, frames.surface, info, started)
                    }.let { }

                    override fun onDisconnected(camera: CameraDevice) = camera.close()

                    override fun onError(camera: CameraDevice, error: Int) {
                        camera.close()
                        fail(started)
                    }
                },
                work,
            )
        } catch (_: Exception) {
            fail(started)
        }
    }

    @Suppress("DEPRECATION")
    private fun preview(camera: CameraDevice, screen: Surface, frames: Surface, info: CameraCharacteristics, started: Int) {
        try {
            val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(screen)
                addTarget(frames)
                val modes = info.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: IntArray(0)
                if (CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE in modes) {
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                }
            }.build()
            camera.createCaptureSession(
                listOf(screen, frames),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(made: CameraCaptureSession) = view.post {
                        if (started != turn) return@post
                        session = made
                        runCatching { made.setRepeatingRequest(request, null, handler) }.onFailure { fail(started) }
                    }.let { }

                    override fun onConfigureFailed(made: CameraCaptureSession) = fail(started)
                },
                handler,
            )
        } catch (_: Exception) {
            fail(started)
        }
    }

    private fun read(from: ImageReader, started: Int) {
        if (started != turn) return
        val found = runCatching {
            from.acquireLatestImage()?.use { image ->
                val plane = image.planes[0]
                val need = plane.buffer.remaining()
                // Baris terakhir boleh lebih pendek daripada rowStride.
                if (bytes.size < plane.rowStride * image.height) bytes = ByteArray(plane.rowStride * image.height)
                plane.buffer.get(bytes, 0, need)
                QrCode.read(bytes, plane.rowStride, image.width, image.height)
            }
        }.getOrNull() ?: return
        view.post { if (started == turn) onCode(found) }
    }

    private fun fail(started: Int) {
        view.post { if (started == turn) onError() }
    }

    /** Gambar kamera memenuhi bingkai tanpa gepeng, juga saat HP dimiringkan. */
    private fun fit() {
        val w = view.width.toFloat()
        val h = view.height.toFloat()
        if (w == 0f || h == 0f) return
        val rotation = view.display?.rotation ?: Surface.ROTATION_0
        val matrix = Matrix()
        if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
            val screen = RectF(0f, 0f, w, h)
            val buffer = RectF(0f, 0f, size.height.toFloat(), size.width.toFloat())
            buffer.offset(screen.centerX() - buffer.centerX(), screen.centerY() - buffer.centerY())
            matrix.setRectToRect(screen, buffer, Matrix.ScaleToFit.FILL)
            val scale = max(h / size.height, w / size.width)
            matrix.postScale(scale, scale, w / 2, h / 2)
            matrix.postRotate(90f * (rotation - 2), w / 2, h / 2)
        } else {
            val scale = max(w / size.height, h / size.width)
            matrix.setScale(size.height * scale / w, size.width * scale / h, w / 2, h / 2)
            if (rotation == Surface.ROTATION_180) matrix.postRotate(180f, w / 2, h / 2)
        }
        view.setTransform(matrix)
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        if (thread != null) open(texture)
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = fit()

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        stop()
        return true
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}

/** Membaca kode dari gambar yang dipilih, misalnya kiriman teman lewat WhatsApp. */
internal suspend fun readQrFrom(context: Context, uri: Uri): String? = withContext(Dispatchers.Default) {
    runCatching {
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > MAX_SIDE) decoder.setTargetSize(max(1, info.size.width * MAX_SIDE / longest), max(1, info.size.height * MAX_SIDE / longest))
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri).copy(Bitmap.Config.ARGB_8888, false)
        }
        QrCode.read(bitmap)
    }.getOrNull()
}

private const val MAX_SIDE = 1_600
