package com.example.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream

data class ScreenMirrorState(
    val isMirroring: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val frameCount: Long = 0L,
    val error: String? = null
)

class ScreenCastService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var lastFrameTimeMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopProjection()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Int.MIN_VALUE)
                @Suppress("DEPRECATION")
                val dataIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_DATA_INTENT)
                }

                if (resultCode == Int.MIN_VALUE || dataIntent == null) {
                    _state.value = ScreenMirrorState(error = "Screen capture permission was not granted.")
                    stopSelf()
                    return START_NOT_STICKY
                }

                if (!startAsForeground()) {
                    _state.value = ScreenMirrorState(error = "Unable to start foreground cast service. Check notification permission.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startProjection(resultCode, dataIntent)
            }
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground(): Boolean {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ToolCuts Screen Cast",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active while mirroring your screen over Wi-Fi"
            }
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, ScreenCastService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ToolCuts Raft Screen Cast Live")
            .setContentText("Streaming screen to Wi-Fi TV / Browser receiver")
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop Cast", stopIntent)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else {
            0
        }
        return runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        }.getOrDefault(false)
    }

    private fun startProjection(resultCode: Int, dataIntent: Intent) {
        stopProjectionInternal()

        val container = ToolCutsContainer.get(applicationContext)
        val httpServer = container.wifiHttpServer
        if (!httpServer.status.value.isRunning) {
            httpServer.start(8787)
        }

        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching {
            projectionManager.getMediaProjection(resultCode, dataIntent)
        }.getOrNull()

        if (projection == null) {
            _state.value = ScreenMirrorState(error = "Failed to initialize MediaProjection session.")
            stopSelf()
            return
        }

        val metrics = resources.displayMetrics
        val (targetW, targetH) = computeCaptureDimensions(metrics.widthPixels, metrics.heightPixels)
        val densityDpi = metrics.densityDpi

        val thread = HandlerThread("ToolCutsScreenCapture").apply { start() }
        val handler = Handler(thread.looper)
        captureThread = thread
        captureHandler = handler

        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                stopProjection()
                stopSelf()
            }

            override fun onCapturedContentResize(width: Int, height: Int) {
                if (width <= 0 || height <= 0) return
                val (scaledW, scaledH) = computeCaptureDimensions(width, height)
                recreateSurface(scaledW, scaledH, httpServer)
            }
        }
        projection.registerCallback(callback, handler)
        mediaProjection = projection

        setupReaderAndDisplay(projection, targetW, targetH, densityDpi, handler, httpServer)
        httpServer.setTvCastMode(TvCastPayload.ScreenMirror)
    }

    private fun recreateSurface(width: Int, height: Int, httpServer: WifiHttpServer) {
        val projection = mediaProjection ?: return
        val handler = captureHandler ?: return
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        setupReaderAndDisplay(projection, width, height, resources.displayMetrics.densityDpi, handler, httpServer)
    }

    private fun setupReaderAndDisplay(
        projection: MediaProjection,
        width: Int,
        height: Int,
        densityDpi: Int,
        handler: Handler,
        httpServer: WifiHttpServer
    ) {
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        reader.setOnImageAvailableListener({ imgReader ->
            val now = System.currentTimeMillis()
            val image = runCatching { imgReader.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                // Throttle to ~12 fps for crisp low-latency Wi-Fi streaming
                if (now - lastFrameTimeMs < 75L) return@setOnImageAvailableListener
                lastFrameTimeMs = now

                val planes = image.planes
                if (planes.isEmpty()) return@setOnImageAvailableListener
                val buffer = planes[0].buffer
                val pixelStride = planes[0].pixelStride
                val rowStride = planes[0].rowStride
                if (pixelStride <= 0) return@setOnImageAvailableListener
                val rowPadding = (rowStride - pixelStride * width).coerceAtLeast(0)

                val fullWidth = width + rowPadding / pixelStride
                val rawBitmap = Bitmap.createBitmap(fullWidth, height, Bitmap.Config.ARGB_8888)
                rawBitmap.copyPixelsFromBuffer(buffer)

                val croppedBitmap = if (fullWidth != width) {
                    Bitmap.createBitmap(rawBitmap, 0, 0, width, height).also {
                        rawBitmap.recycle()
                    }
                } else {
                    rawBitmap
                }

                val baos = ByteArrayOutputStream(64 * 1024)
                croppedBitmap.compress(Bitmap.CompressFormat.JPEG, 72, baos)
                croppedBitmap.recycle()

                httpServer.updateLiveScreenFrame(baos.toByteArray())
                val prev = _state.value
                _state.value = prev.copy(
                    isMirroring = true,
                    width = width,
                    height = height,
                    frameCount = prev.frameCount + 1L,
                    error = null
                )
            } catch (_: Exception) {
                // Ignore transient frame allocation errors
            } finally {
                image.close()
            }
        }, handler)

        virtualDisplay = projection.createVirtualDisplay(
            "ToolCutsCastDisplay",
            width,
            height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )

        _state.value = ScreenMirrorState(
            isMirroring = true,
            width = width,
            height = height,
            frameCount = _state.value.frameCount
        )
    }

    private fun computeCaptureDimensions(srcW: Int, srcH: Int): Pair<Int, Int> {
        val maxDim = 960
        val w = srcW.coerceAtLeast(360)
        val h = srcH.coerceAtLeast(360)
        val scale = if (maxOf(w, h) > maxDim) {
            maxDim.toFloat() / maxOf(w, h).toFloat()
        } else {
            1f
        }
        val outW = ((w * scale).toInt() / 2) * 2
        val outH = ((h * scale).toInt() / 2) * 2
        return outW.coerceAtLeast(320) to outH.coerceAtLeast(320)
    }

    private fun stopProjection() {
        val httpServer = ToolCutsContainer.get(applicationContext).wifiHttpServer
        if (httpServer.tvCastPayload.value is TvCastPayload.ScreenMirror) {
            httpServer.setTvCastMode(TvCastPayload.Standby)
        }
        httpServer.clearLiveScreenFrame()
        stopProjectionInternal()
        _state.value = ScreenMirrorState(isMirroring = false)
    }

    private fun stopProjectionInternal() {
        val display = virtualDisplay
        virtualDisplay = null
        val reader = imageReader
        imageReader = null
        val projection = mediaProjection
        mediaProjection = null
        val thread = captureThread
        captureThread = null
        captureHandler = null

        runCatching { display?.release() }
        runCatching { reader?.close() }
        runCatching { projection?.stop() }
        runCatching { thread?.quitSafely() }
    }

    override fun onDestroy() {
        stopProjection()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "toolcuts_screen_cast"
        private const val NOTIFICATION_ID = 7042
        const val ACTION_START = "com.example.action.START_SCREEN_CAST"
        const val ACTION_STOP = "com.example.action.STOP_SCREEN_CAST"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA_INTENT = "extra_data_intent"

        private val _state = MutableStateFlow(ScreenMirrorState())
        val state: StateFlow<ScreenMirrorState> = _state.asStateFlow()

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCastService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA_INTENT, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenCastService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
