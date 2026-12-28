package com.example.service

import android.app.Activity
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
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.LiveScreenFrame
import com.example.data.model.ScreenShareState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Official Android MediaProjection live screen-sharing foreground service.
 * Features adaptive change detection so redundant static frames are skipped,
 * explicit Pause/Resume/Stop notification controls, and revocation handling.
 */
class ScreenShareService : Service() {

    companion object {
        private const val TAG = "ScreenShareService"
        private const val CHANNEL_ID = "aether_live_screen"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.example.screen.START"
        const val ACTION_PAUSE = "com.example.screen.PAUSE"
        const val ACTION_RESUME = "com.example.screen.RESUME"
        const val ACTION_STOP = "com.example.screen.STOP"

        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_INTERVAL_MS = "interval_ms"
        const val EXTRA_THRESHOLD = "threshold_pct"

        private val _state = MutableStateFlow(ScreenShareState.OFF)
        val state: StateFlow<ScreenShareState> = _state.asStateFlow()

        private val _latestFrame = MutableStateFlow<LiveScreenFrame?>(null)
        val latestFrame: StateFlow<LiveScreenFrame?> = _latestFrame.asStateFlow()

        private val _lastError = MutableStateFlow<String?>(null)
        val lastError: StateFlow<String?> = _lastError.asStateFlow()

        private val _skippedFrames = MutableStateFlow(0)
        val skippedFrames: StateFlow<Int> = _skippedFrames.asStateFlow()

        fun start(context: Context, resultCode: Int, data: Intent, intervalMs: Int, thresholdPct: Float) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
                putExtra(EXTRA_INTERVAL_MS, intervalMs)
                putExtra(EXTRA_THRESHOLD, thresholdPct)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, ScreenShareService::class.java).apply { this.action = action }
            context.startService(intent)
        }
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val handler = Handler(Looper.getMainLooper())
    private var sampleIntervalMs: Long = 2500L
    private var changeThresholdPct: Float = 4.5f
    private var lastSampledAt: Long = 0L
    private var lastSignature: IntArray? = null
    private var frameCounter: Int = 0
    private var isPaused: Boolean = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by system/user")
            _state.value = ScreenShareState.STOPPED_BY_SYSTEM
            cleanupProjection()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                sampleIntervalMs = intent.getIntExtra(EXTRA_INTERVAL_MS, 2500).coerceIn(800, 10000).toLong()
                changeThresholdPct = intent.getFloatExtra(EXTRA_THRESHOLD, 4.5f).coerceIn(1f, 30f)

                if (resultCode != Activity.RESULT_OK || data == null) {
                    _lastError.value = "Screen sharing consent was not granted."
                    _state.value = ScreenShareState.ERROR
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundWithNotification(paused = false)
                beginProjection(resultCode, data)
            }
            ACTION_PAUSE -> {
                isPaused = true
                _state.value = ScreenShareState.PAUSED
                updateNotification(paused = true)
            }
            ACTION_RESUME -> {
                isPaused = false
                _state.value = ScreenShareState.SHARING
                updateNotification(paused = false)
            }
            ACTION_STOP -> {
                cleanupProjection()
                _state.value = ScreenShareState.OFF
                _latestFrame.value = null
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun beginProjection(resultCode: Int, data: Intent) {
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, data)
            if (projection == null) {
                _lastError.value = "System returned null MediaProjection session."
                _state.value = ScreenShareState.ERROR
                stopSelf()
                return
            }
            mediaProjection = projection
            projection.registerCallback(projectionCallback, handler)

            val (captureW, captureH, density) = computeScaledMetrics()
            imageReader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2).apply {
                setOnImageAvailableListener({ reader -> processImage(reader) }, handler)
            }
            virtualDisplay = projection.createVirtualDisplay(
                "AetherLiveScreen",
                captureW,
                captureH,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                handler
            )
            isPaused = false
            frameCounter = 0
            _skippedFrames.value = 0
            _lastError.value = null
            _state.value = ScreenShareState.SHARING
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaProjection", e)
            _lastError.value = e.localizedMessage ?: "Unable to start screen capture."
            _state.value = ScreenShareState.ERROR
            cleanupProjection()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun processImage(reader: ImageReader) {
        val img = try {
            reader.acquireLatestImage()
        } catch (_: Exception) {
            null
        } ?: return

        try {
            if (isPaused) return
            val now = System.currentTimeMillis()
            if (now - lastSampledAt < sampleIntervalMs) return
            lastSampledAt = now

            val plane = img.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * img.width
            val fullBmp = Bitmap.createBitmap(
                img.width + rowPadding / pixelStride,
                img.height,
                Bitmap.Config.ARGB_8888
            )
            fullBmp.copyPixelsFromBuffer(buffer)
            val cropped = if (fullBmp.width != img.width) {
                Bitmap.createBitmap(fullBmp, 0, 0, img.width, img.height).also { fullBmp.recycle() }
            } else {
                fullBmp
            }

            val sig = buildSignature(cropped)
            val prev = lastSignature
            val diffPct = if (prev == null) 100f else calculateDiffPercent(prev, sig)
            if (prev != null && diffPct < changeThresholdPct) {
                _skippedFrames.value += 1
                cropped.recycle()
                return
            }
            lastSignature = sig
            frameCounter += 1
            _latestFrame.value = LiveScreenFrame(
                bitmap = cropped,
                width = cropped.width,
                height = cropped.height,
                changePercent = diffPct,
                frameNumber = frameCounter,
                timestamp = now,
                modeLabel = "Sampled Live Frames + UI Hierarchy"
            )
        } catch (e: Exception) {
            Log.w(TAG, "Frame processing error", e)
        } finally {
            img.close()
        }
    }

    private fun buildSignature(bmp: Bitmap): IntArray {
        val grid = 12
        val out = IntArray(grid * grid)
        val stepX = (bmp.width / grid).coerceAtLeast(1)
        val stepY = (bmp.height / grid).coerceAtLeast(1)
        var idx = 0
        for (gy in 0 until grid) {
            for (gx in 0 until grid) {
                val px = bmp.getPixel((gx * stepX).coerceAtMost(bmp.width - 1), (gy * stepY).coerceAtMost(bmp.height - 1))
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                out[idx++] = (r * 30 + g * 59 + b * 11) / 100
            }
        }
        return out
    }

    private fun calculateDiffPercent(a: IntArray, b: IntArray): Float {
        if (a.size != b.size || a.isEmpty()) return 100f
        var diffSum = 0L
        for (i in a.indices) diffSum += abs(a[i] - b[i])
        return (diffSum.toFloat() / (a.size * 255f)) * 100f
    }

    private fun computeScaledMetrics(): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        val scale = (720f / maxOf(dm.widthPixels, 1)).coerceAtMost(1f)
        val w = ((dm.widthPixels * scale).toInt() / 2 * 2).coerceAtLeast(360)
        val h = ((dm.heightPixels * scale).toInt() / 2 * 2).coerceAtLeast(640)
        return Triple(w, h, dm.densityDpi)
    }

    private fun cleanupProjection() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.unregisterCallback(projectionCallback)
        mediaProjection?.stop()
        mediaProjection = null
        lastSignature = null
    }

    private fun startForegroundWithNotification(paused: Boolean) {
        val notif = buildNotification(paused)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    private fun updateNotification(paused: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(paused))
    }

    private fun buildNotification(paused: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).setAction("com.example.action.OPEN_LIVE"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleAction = if (paused) {
            val pi = PendingIntent.getService(
                this, 1, Intent(this, ScreenShareService::class.java).setAction(ACTION_RESUME),
                PendingIntent.FLAG_IMMUTABLE
            )
            NotificationCompat.Action(0, "Resume", pi)
        } else {
            val pi = PendingIntent.getService(
                this, 1, Intent(this, ScreenShareService::class.java).setAction(ACTION_PAUSE),
                PendingIntent.FLAG_IMMUTABLE
            )
            NotificationCompat.Action(0, "Pause", pi)
        }
        val stopPi = PendingIntent.getService(
            this, 2, Intent(this, ScreenShareService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(if (paused) "Aether screen share paused" else "Aether is viewing your screen")
            .setContentText("Sampled Live Frames + UI Hierarchy • Tap to return")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(toggleAction)
            .addAction(0, "Stop", stopPi)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_live_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_live_desc)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        cleanupProjection()
        super.onDestroy()
    }
}
