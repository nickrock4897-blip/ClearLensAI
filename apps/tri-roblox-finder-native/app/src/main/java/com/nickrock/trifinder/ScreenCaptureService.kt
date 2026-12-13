package com.nickrock.trifinder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import android.content.pm.ServiceInfo
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

data class CaptureUiState(
    val active: Boolean = false,
    val formDetected: Boolean = false,
    val visibleText: String = "",
    val message: String = "Screen sharing is off."
)

object ScreenCaptureState {
    private val _state = MutableStateFlow(CaptureUiState())
    val state = _state.asStateFlow()
    internal fun update(value: CaptureUiState) { _state.value = value }
}

class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var workerHandler: Handler? = null
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val processing = AtomicBoolean(false)
    private var lastOcrAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        worker = HandlerThread("TRI-local-screen-ocr").apply { start() }
        workerHandler = Handler(worker!!.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (projection != null) return START_NOT_STICKY

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        @Suppress("DEPRECATION")
        val resultData = intent?.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        if (resultCode == 0 || resultData == null) {
            ScreenCaptureState.update(CaptureUiState(message = "Screen-capture permission was not received."))
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            startCapture(resultCode, resultData)
        } catch (error: Exception) {
            ScreenCaptureState.update(CaptureUiState(message = error.message ?: "Could not start screen sharing."))
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startCapture(resultCode: Int, resultData: Intent) {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, resultData)
            ?: throw IllegalStateException("Android did not create a screen-capture session.")

        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                ScreenCaptureState.update(CaptureUiState(message = "Screen sharing was stopped by Android or the user."))
                stopSelf()
            }
        }, workerHandler)

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)

        imageReader = ImageReader.newInstance(width, height, android.graphics.PixelFormat.RGBA_8888, 2)
        imageReader?.setOnImageAvailableListener({ reader -> processLatestFrame(reader) }, workerHandler)
        virtualDisplay = projection?.createVirtualDisplay(
            "TRI local screen text", width, height, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface, null, workerHandler
        )

        ScreenCaptureState.update(
            CaptureUiState(
                active = true,
                message = "Screen sharing is active. Text recognition runs only on this device; no screenshots are saved or uploaded."
            )
        )
    }

    private fun processLatestFrame(reader: ImageReader) {
        val now = SystemClock.elapsedRealtime()
        if (processing.get() || now - lastOcrAt < OCR_INTERVAL_MS) {
            reader.acquireLatestImage()?.close()
            return
        }
        val image = reader.acquireLatestImage() ?: return
        val bitmap = imageToBitmap(image)
        image.close()
        if (bitmap == null) return

        lastOcrAt = now
        processing.set(true)
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { result ->
                val text = result.text.take(MAX_TEXT_CHARS)
                val lower = text.lowercase()
                val looksLikeSignup = lower.contains("username") &&
                    (lower.contains("birthday") || lower.contains("sign up") || lower.contains("password"))
                ScreenCaptureState.update(
                    CaptureUiState(
                        active = true,
                        formDetected = looksLikeSignup,
                        visibleText = text,
                        message = if (looksLikeSignup)
                            "A possible sign-up form is visible. This is a visual hint only; TRI will not tap or type in Roblox."
                        else
                            "Screen sharing is active. Looking for visible form labels."
                    )
                )
            }
            .addOnFailureListener {
                ScreenCaptureState.update(
                    CaptureUiState(active = true, message = "Local text recognition failed. Screen sharing is still active.")
                )
            }
            .addOnCompleteListener {
                bitmap.recycle()
                processing.set(false)
            }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        return try {
            val plane = image.planes.firstOrNull() ?: return null
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val paddedWidth = rowStride / pixelStride
            val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            buffer.rewind()
            padded.copyPixelsFromBuffer(buffer)
            val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
            if (cropped !== padded) padded.recycle()
            cropped
        } catch (_: Exception) {
            null
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("TRI screen recognition is active")
            .setContentText("Local screen text recognition is running. Stop it in TRI.")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "TRI screen sharing", NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible notification while user-approved local screen recognition is active."
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        try { virtualDisplay?.release() } catch (_: Exception) {}
        virtualDisplay = null
        try { imageReader?.setOnImageAvailableListener(null, null); imageReader?.close() } catch (_: Exception) {}
        imageReader = null
        try { projection?.stop() } catch (_: Exception) {}
        projection = null
        try { recognizer.close() } catch (_: Exception) {}
        worker?.quitSafely()
        worker = null
        workerHandler = null
        ScreenCaptureState.update(CaptureUiState(message = "Screen sharing is off."))
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.nickrock.trifinder.action.START_CAPTURE"
        const val ACTION_STOP = "com.nickrock.trifinder.action.STOP_CAPTURE"
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        private const val CHANNEL_ID = "tri_screen_capture"
        private const val NOTIFICATION_ID = 4271
        private const val OCR_INTERVAL_MS = 2200L
        private const val MAX_TEXT_CHARS = 1400
    }
}
