package com.example.core.screen

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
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
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.core.automation.FreefallAccessibilityService
import com.example.core.model.ScreenNode
import com.example.core.model.ScreenSnapshot
import com.example.core.protocol.FreefallEventBus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/**
 * Pure Kotlin perceptual luminance hash & frame-diff helper.
 * Compares 8x8 grayscale samples so unchanged frames are never re-sent.
 */
object FrameChangeDetector {
    fun computeDHash(luminanceGrid: IntArray): Long {
        if (luminanceGrid.size < 64) return 0L
        var hash = 0L
        var bit = 0
        for (row in 0 until 8) {
            val base = row * 8
            for (col in 0 until 7) {
                if (luminanceGrid[base + col] > luminanceGrid[base + col + 1]) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return hash
    }

    fun changedRatio(previousHash: Long?, currentHash: Long): Float {
        if (previousHash == null) return 1.0f
        val diffBits = java.lang.Long.bitCount(previousHash xor currentHash)
        return diffBits / 56f
    }

    fun shouldTransmit(
        previousHash: Long?,
        currentHash: Long,
        threshold: Float
    ): Boolean = changedRatio(previousHash, currentHash) >= threshold.coerceIn(0.01f, 1.0f)

    fun sampleGridFromPixels(pixels: IntArray, width: Int, height: Int): IntArray {
        val grid = IntArray(64)
        if (width <= 0 || height <= 0 || pixels.isEmpty()) return grid
        for (gy in 0 until 8) {
            val py = ((gy + 0.5f) * height / 8f).toInt().coerceIn(0, height - 1)
            for (gx in 0 until 8) {
                val px = ((gx + 0.5f) * width / 8f).toInt().coerceIn(0, width - 1)
                val color = pixels[py * width + px]
                val r = (color shr 16) and 0xFF
                val g = (color shr 8) and 0xFF
                val b = color and 0xFF
                grid[gy * 8 + gx] = (r * 30 + g * 59 + b * 11) / 100
            }
        }
        return grid
    }
}

data class CaptureStats(
    val isCapturing: Boolean = false,
    val isPaused: Boolean = false,
    val framesCaptured: Int = 0,
    val framesSkippedUnchanged: Int = 0,
    val lastChangePercent: Int = 0,
    val lastFrameBytes: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val lastTimestampMs: Long = 0L,
    val statusNote: String = "Screen capture idle."
) {
    val savingsPercent: Int
        get() {
            val total = framesCaptured + framesSkippedUnchanged
            return if (total == 0) 0 else ((framesSkippedUnchanged * 100f) / total).toInt()
        }
}

object ScreenCaptureHub {
    private val _latestSnapshot = MutableStateFlow<ScreenSnapshot?>(null)
    val latestSnapshot: StateFlow<ScreenSnapshot?> = _latestSnapshot.asStateFlow()

    private val _latestPreviewBitmap = MutableStateFlow<Bitmap?>(null)
    val latestPreviewBitmap: StateFlow<Bitmap?> = _latestPreviewBitmap.asStateFlow()

    private val _stats = MutableStateFlow(CaptureStats())
    val stats: StateFlow<CaptureStats> = _stats.asStateFlow()

    private var lastHash: Long? = null
    @Volatile var intervalMs: Long = 1500L
    @Volatile var maxWidth: Int = 720
    @Volatile var jpegQuality: Int = 70
    @Volatile var diffThreshold: Float = 0.04f
    @Volatile var isPaused: Boolean = false
    @Volatile var privateMode: Boolean = false
    @Volatile var excludedPackages: Set<String> = emptySet()

    var eventBus: FreefallEventBus? = null

    fun setPausedState(paused: Boolean) {
        isPaused = paused
        _stats.value = _stats.value.copy(
            isPaused = paused,
            statusNote = if (paused) "Capture paused." else if (_stats.value.isCapturing) "Observing screen." else "Idle."
        )
    }

    fun onServiceStarted(note: String = "MediaProjection active.") {
        lastHash = null
        _stats.value = CaptureStats(isCapturing = true, isPaused = false, statusNote = note)
    }

    fun onServiceStopped() {
        isPaused = false
        _stats.value = _stats.value.copy(
            isCapturing = false,
            isPaused = false,
            statusNote = "Screen capture stopped."
        )
    }

    fun onBitmapCaptured(
        bitmap: Bitmap,
        packageName: String = "foreground.app",
        nodes: List<ScreenNode> = emptyList()
    ) {
        if (isPaused) {
            bitmap.recycle()
            return
        }
        val excluded = privateMode || packageName in excludedPackages
        val scaledWidth = minOf(bitmap.width, maxWidth.coerceAtLeast(360))
        val scaledHeight = (bitmap.height * (scaledWidth.toFloat() / bitmap.width)).toInt().coerceAtLeast(1)
        val scaled = if (scaledWidth != bitmap.width) {
            Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true).also {
                if (it !== bitmap) bitmap.recycle()
            }
        } else {
            bitmap
        }

        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        val grid = FrameChangeDetector.sampleGridFromPixels(pixels, scaled.width, scaled.height)
        val hash = FrameChangeDetector.computeDHash(grid)
        val ratio = FrameChangeDetector.changedRatio(lastHash, hash)

        if (!excluded && !FrameChangeDetector.shouldTransmit(lastHash, hash, diffThreshold)) {
            scaled.recycle()
            _stats.value = _stats.value.copy(
                framesSkippedUnchanged = _stats.value.framesSkippedUnchanged + 1,
                lastChangePercent = (ratio * 100).toInt(),
                statusNote = "Skipped unchanged frame (${_stats.value.savingsPercent}% saved)."
            )
            return
        }
        lastHash = hash

        val jpegBytes = if (excluded) {
            null
        } else {
            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(30, 95), out)
                out.toByteArray()
            }
        }

        val snapshot = ScreenSnapshot(
            timestampMs = System.currentTimeMillis(),
            packageName = packageName,
            width = scaled.width,
            height = scaled.height,
            jpegBytes = jpegBytes,
            perceptualHash = hash,
            changedRatio = ratio,
            redactedCount = if (excluded) 1 else 0,
            isPrivateMasked = excluded,
            nodes = nodes
        )
        _latestSnapshot.value = snapshot
        _latestPreviewBitmap.value = if (excluded) null else scaled.copy(Bitmap.Config.RGB_565, false)
        scaled.recycle()

        _stats.value = _stats.value.copy(
            isCapturing = true,
            framesCaptured = _stats.value.framesCaptured + 1,
            lastChangePercent = (ratio * 100).toInt(),
            lastFrameBytes = jpegBytes?.size ?: 0,
            width = snapshot.width,
            height = snapshot.height,
            lastTimestampMs = snapshot.timestampMs,
            statusNote = if (excluded) "Private mode masked frame." else "Captured ${snapshot.width}x${snapshot.height} (${(jpegBytes?.size ?: 0) / 1024} KB)"
        )
        eventBus?.emit(
            "screen.frame",
            "pkg=$packageName ${snapshot.width}x${snapshot.height} diff=${abs((ratio * 100).toInt())}% masked=$excluded"
        )
    }
}

class ScreenCaptureService : Service() {
    companion object {
        const val ACTION_START = "com.freefall.android.START_CAPTURE"
        const val ACTION_STOP = "com.freefall.android.STOP_CAPTURE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        private const val CHANNEL_ID = "freefall_screen_capture"
        private const val NOTIF_ID = 4401
        private const val TAG = "ScreenCaptureService"
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null
    private var lastSampleMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCapture()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                startForeground(NOTIF_ID, buildNotification())
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, -1)
                val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (code != -1 && data != null) {
                    startProjection(code, data)
                } else {
                    Log.e(TAG, "Missing MediaProjection consent extras.")
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        try {
            bgThread = HandlerThread("freefall-capture").apply { start() }
            bgHandler = Handler(bgThread!!.looper)

            val mgr = getSystemService(MediaProjectionManager::class.java)
            mediaProjection = mgr.getMediaProjection(resultCode, data)
            mediaProjection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopCapture()
                    stopSelf()
                }
            }, bgHandler)

            val metrics = resources.displayMetrics
            val width = minOf(metrics.widthPixels, ScreenCaptureHub.maxWidth.coerceAtLeast(360))
            val height = (metrics.heightPixels * (width.toFloat() / metrics.widthPixels)).toInt().coerceAtLeast(1)
            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader?.setOnImageAvailableListener({ reader ->
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val now = System.currentTimeMillis()
                    if (now - lastSampleMs < ScreenCaptureHub.intervalMs) {
                        return@setOnImageAvailableListener
                    }
                    lastSampleMs = now
                    val plane = image.planes[0]
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * image.width
                    val rawBmp = Bitmap.createBitmap(
                        image.width + rowPadding / pixelStride,
                        image.height,
                        Bitmap.Config.ARGB_8888
                    )
                    rawBmp.copyPixelsFromBuffer(plane.buffer)
                    val cropped = Bitmap.createBitmap(rawBmp, 0, 0, image.width, image.height)
                    if (cropped !== rawBmp) rawBmp.recycle()
                    val activePkg = FreefallAccessibilityService.activePackage.value
                    ScreenCaptureHub.onBitmapCaptured(cropped, packageName = activePkg)
                } catch (e: Exception) {
                    Log.e(TAG, "Frame capture error", e)
                } finally {
                    image.close()
                }
            }, bgHandler)

            virtualDisplay = mediaProjection?.createVirtualDisplay(
                "FreefallCapture",
                width,
                height,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                bgHandler
            )
            ScreenCaptureHub.onServiceStarted()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaProjection", e)
            ScreenCaptureHub.onServiceStopped()
            stopSelf()
        }
    }

    private fun stopCapture() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { bgThread?.quitSafely() }
        bgThread = null
        bgHandler = null
        ScreenCaptureHub.onServiceStopped()
    }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Freefall Screen Sharing",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible notification while Freefall observes the screen with your consent."
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Freefall screen observation active")
            .setContentText("Adaptive frame diffing enabled. Tap Stop to end capture.")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }
}
