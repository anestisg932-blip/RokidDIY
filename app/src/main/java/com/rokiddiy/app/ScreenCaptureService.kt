package com.rokiddiy.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Icon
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
import kotlin.math.min
import kotlin.math.roundToInt

/** Captures the user-selected Android app/display and publishes low-rate frames for the spatial desktop. */
class ScreenCaptureService : Service() {
    private lateinit var workerThread: HandlerThread
    private lateinit var worker: Handler
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var paddedFrame: Bitmap? = null
    private var lastFrameAtMs = 0L
    private var foregroundStarted = false

    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            worker.post { finishCapture("Android hat die Bildschirmübertragung beendet.", stopProjection = false) }
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            worker.post {
                if (width > 0 && height > 0 && projection != null) configureOutput(width, height)
            }
        }

        override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
            ScreenCaptureSession.capturedContentVisible = isVisible
            if (!isVisible) ScreenCaptureSession.latestFrame = null
        }
    }

    private val virtualDisplayCallback = object : VirtualDisplay.Callback() {
        override fun onStopped() {
            worker.post { finishCapture("Die Bildschirmübertragung wurde unterbrochen.", stopProjection = false) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        workerThread = HandlerThread("RokidDIY-ScreenCapture").apply { start() }
        worker = Handler(workerThread.looper)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                worker.post { finishCapture("Bildschirmübertragung beendet.", stopProjection = true) }
                return START_NOT_STICKY
            }
            ACTION_START -> {
                if (projection != null || foregroundStarted) return START_NOT_STICKY
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                val resultData = getResultData(intent)
                if (resultData == null) {
                    ScreenCaptureSession.status = "Android hat die Freigabe nicht übergeben."
                    ScreenCaptureSession.isRunning = false
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                try {
                    startAsForeground()
                } catch (_: RuntimeException) {
                    ScreenCaptureSession.status = "Android konnte den Bildschirmdienst nicht starten."
                    ScreenCaptureSession.isRunning = false
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                ScreenCaptureSession.status = "Android richtet die Bildschirmübertragung ein …"
                ScreenCaptureSession.isRunning = true
                ScreenCaptureSession.capturedContentVisible = true
                ScreenCaptureSession.latestFrame = null
                worker.post { beginCapture(resultCode, resultData) }
                return START_NOT_STICKY
            }
            else -> {
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getResultData(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }

    private fun beginCapture(resultCode: Int, resultData: Intent) {
        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val activeProjection = manager.getMediaProjection(resultCode, resultData)
            if (activeProjection == null) {
                finishCapture("Android hat die Bildschirmfreigabe nicht erteilt.", stopProjection = false)
                return
            }
            projection = activeProjection
            activeProjection.registerCallback(projectionCallback, worker)

            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(DISPLAY_SERVICE) as DisplayManager)
                .getDisplay(android.view.Display.DEFAULT_DISPLAY)?.getRealMetrics(metrics)
            val width = metrics.widthPixels.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
            val height = metrics.heightPixels.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
            configureOutput(width, height)
            ScreenCaptureSession.status = "Bildschirmübertragung läuft. Du kannst sie hier oder über die Android-Systemanzeige beenden."
        } catch (_: SecurityException) {
            finishCapture("Android hat den Zugriff auf die Bildschirmübertragung verweigert.", stopProjection = true)
        } catch (_: RuntimeException) {
            finishCapture("Die Bildschirmübertragung konnte nicht gestartet werden.", stopProjection = true)
        }
    }

    private fun configureOutput(sourceWidth: Int, sourceHeight: Int) {
        val activeProjection = projection ?: return
        val scale = min(1f, MAX_CAPTURE_DIMENSION.toFloat() / maxOf(sourceWidth, sourceHeight))
        val width = (sourceWidth * scale).roundToInt().coerceAtLeast(1)
        val height = (sourceHeight * scale).roundToInt().coerceAtLeast(1)
        val current = imageReader
        if (current?.width == width && current.height == height) return

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ availableReader -> copyLatestFrame(availableReader) }, worker)
        imageReader = reader

        val currentDisplay = virtualDisplay
        if (currentDisplay == null) {
            val dpi = resources.displayMetrics.densityDpi.coerceAtLeast(1)
            virtualDisplay = activeProjection.createVirtualDisplay(
                VIRTUAL_DISPLAY_NAME,
                width,
                height,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                virtualDisplayCallback,
                worker
            ) ?: throw IllegalStateException("Android returned no virtual display")
        } else {
            currentDisplay.resize(width, height, resources.displayMetrics.densityDpi.coerceAtLeast(1))
            currentDisplay.setSurface(reader.surface)
        }

        current?.setOnImageAvailableListener(null, null)
        current?.close()
        paddedFrame?.recycle()
        paddedFrame = null
    }

    private fun copyLatestFrame(reader: ImageReader) {
        val image = try {
            reader.acquireLatestImage()
        } catch (_: RuntimeException) {
            null
        } ?: return

        try {
            val now = SystemClock.elapsedRealtime()
            if (!ScreenCaptureSession.isRunning || !ScreenCaptureSession.capturedContentVisible || now - lastFrameAtMs < FRAME_INTERVAL_MS) return
            lastFrameAtMs = now
            renderFrame(image)?.let { ScreenCaptureSession.latestFrame = it }
        } catch (_: RuntimeException) {
            ScreenCaptureSession.status = "Android liefert gerade kein abbildbares Bildschirmbild."
        } finally {
            image.close()
        }
    }

    private fun renderFrame(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val pixelStride = plane.pixelStride
        if (pixelStride <= 0) return null
        val paddedWidth = ((plane.rowStride + pixelStride - 1) / pixelStride).coerceAtLeast(image.width)
        var source = paddedFrame
        if (source == null || source.width != paddedWidth || source.height != image.height) {
            source?.recycle()
            source = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            paddedFrame = source
        }
        val buffer = plane.buffer.duplicate().apply { rewind() }
        source.copyPixelsFromBuffer(buffer)

        val output = Bitmap.createBitmap(PANEL_WIDTH, PANEL_HEIGHT, Bitmap.Config.RGB_565)
        val canvas = Canvas(output)
        canvas.drawColor(Color.BLACK)
        val sourceRect = Rect(0, 0, image.width, image.height)
        val fit = min(PANEL_WIDTH.toFloat() / image.width, PANEL_HEIGHT.toFloat() / image.height)
        val outputWidth = image.width * fit
        val outputHeight = image.height * fit
        val left = (PANEL_WIDTH - outputWidth) / 2f
        val top = (PANEL_HEIGHT - outputHeight) / 2f
        canvas.drawBitmap(source, sourceRect, RectF(left, top, left + outputWidth, top + outputHeight), framePaint)
        return output
    }

    private fun startAsForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundStarted = true
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            STOP_REQUEST_CODE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("RokidDIY-Bildschirmübertragung")
            .setContentText("Eine App wird auf die Rokid-Raumfläche übertragen.")
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_menu_view),
                    "Beenden",
                    stopPendingIntent
                ).build()
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "Bildschirmübertragung",
            NotificationManager.IMPORTANCE_LOW
        )
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
    }

    private fun finishCapture(message: String, stopProjection: Boolean) {
        val activeProjection = projection
        projection = null
        if (activeProjection != null) {
            runCatching { activeProjection.unregisterCallback(projectionCallback) }
        }
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.apply {
            setOnImageAvailableListener(null, null)
            close()
        }
        imageReader = null
        paddedFrame?.recycle()
        paddedFrame = null
        if (stopProjection) runCatching { activeProjection?.stop() }

        ScreenCaptureSession.latestFrame = null
        ScreenCaptureSession.capturedContentVisible = false
        ScreenCaptureSession.isRunning = false
        ScreenCaptureSession.status = message
        if (foregroundStarted) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foregroundStarted = false
        }
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (projection != null || foregroundStarted) {
            finishCapture("Bildschirmübertragung beendet.", stopProjection = true)
        }
        workerThread.quitSafely()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.rokiddiy.app.action.START_SCREEN_CAPTURE"
        const val ACTION_STOP = "com.rokiddiy.app.action.STOP_SCREEN_CAPTURE"
        const val EXTRA_RESULT_CODE = "com.rokiddiy.app.extra.SCREEN_CAPTURE_RESULT_CODE"
        const val EXTRA_RESULT_DATA = "com.rokiddiy.app.extra.SCREEN_CAPTURE_RESULT_DATA"

        private const val NOTIFICATION_CHANNEL_ID = "screen_capture"
        private const val NOTIFICATION_ID = 1501
        private const val STOP_REQUEST_CODE = 1502
        private const val VIRTUAL_DISPLAY_NAME = "RokidDIY screen share"
        private const val MAX_CAPTURE_DIMENSION = 1600
        private const val PANEL_WIDTH = 640
        private const val PANEL_HEIGHT = 420
        private const val FRAME_INTERVAL_MS = 200L
    }
}
