package com.example.vision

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
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.customcontrols.ControlLayoutManager
import com.example.input.InputBridge
import kotlin.math.roundToInt

/**
 * Dedicated foreground MediaProjection service (Android 14+ compliant) for
 * real-time AI screen vision & FOV-circle person tracking.
 * Dynamically swaps ImageReader surfaces + VirtualDisplay geometry on rotation
 * without recreating the single-use MediaProjection or VirtualDisplay.
 */
class ScreenAssistService : Service() {

    companion object {
        const val ACTION_START_CAPTURE = "com.example.vision.ACTION_START_CAPTURE"
        const val ACTION_STOP_CAPTURE = "com.example.vision.ACTION_STOP_CAPTURE"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        private const val CHANNEL_ID = "swift_keym_ai_vision_channel"
        private const val NOTIF_ID = 4109
        private const val MAX_CAPTURE_MAJOR_PX = 960f

        @Volatile
        var steerSink: ((Float, Float) -> Unit)? = null

        /**
         * Computes aspect-preserving capture size where the longer display axis is capped at 960px,
         * preserving portrait (e.g. 540x960) or landscape (e.g. 960x432) orientation.
         */
        @JvmStatic
        fun computeTargetCaptureSize(rawWidth: Int, rawHeight: Int): Pair<Int, Int> {
            val safeW = rawWidth.coerceAtLeast(1)
            val safeH = rawHeight.coerceAtLeast(1)
            val scale = (MAX_CAPTURE_MAJOR_PX / maxOf(safeW, safeH).toFloat()).coerceAtMost(1.0f)
            val targetW = (safeW * scale).roundToInt().coerceAtLeast(240)
            val targetH = (safeH * scale).roundToInt().coerceAtLeast(240)
            return targetW to targetH
        }
    }

    private val captureLock = Any()
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var displayManager: DisplayManager? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var analyzer: AiAimVisionAnalyzer? = null
    private var reusableBitmap: Bitmap? = null
    private var safeByteBuffer: java.nio.ByteBuffer? = null

    @Volatile
    private var captureWidth = 960
    @Volatile
    private var captureHeight = 540
    private var screenDensityDpi = 320

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit

        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY) return
            val (fullW, fullH) = readCurrentDisplayBounds()
            swapImageReaderAndResizeDisplay(fullW, fullH, reason = "ROTATION")
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            AiVisionTerminalBus.appendLog("SYSTEM: Screen capture session ended.")
            stopSelf()
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            super.onCapturedContentResize(width, height)
            if (width > 0 && height > 0) {
                swapImageReaderAndResizeDisplay(width, height, reason = "CONTENT_RESIZE")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_CAPTURE) {
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        @Suppress("DEPRECATION")
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        startMediaProjectionForeground()
        startCapturePipeline(resultCode, data)
        return START_NOT_STICKY
    }

    private fun readCurrentDisplayBounds(): Pair<Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width().coerceAtLeast(1) to b.height().coerceAtLeast(1)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
        }
    }

    private fun startMediaProjectionForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Swift KeyM AI Vision",
            NotificationManager.IMPORTANCE_LOW
        )
        nm.createNotificationChannel(channel)

        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, ScreenAssistService::class.java).apply { action = ACTION_STOP_CAPTURE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Swift KeyM AI Vision Online")
            .setContentText("FOV Circle AI Person Assist active (${captureWidth}x$captureHeight).")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, "Stop Vision", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun startCapturePipeline(resultCode: Int, data: Intent) {
        teardownCapture()

        val (fullW, fullH) = readCurrentDisplayBounds()
        screenDensityDpi = resources.displayMetrics.densityDpi.coerceAtLeast(160)
        val (targetW, targetH) = computeTargetCaptureSize(fullW, fullH)
        captureWidth = targetW
        captureHeight = targetH

        val thread = HandlerThread("SwiftKeyM-AiVision").apply { start() }
        captureThread = thread
        val handler = Handler(thread.looper)
        captureHandler = handler

        val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        displayManager = dm
        dm.registerDisplayListener(displayListener, handler)

        analyzer = AiAimVisionAnalyzer(this) { dx, dy ->
            val sink = steerSink
            if (sink != null) {
                sink.invoke(dx, dy)
            } else {
                InputBridge.sendMouseMove(dx, dy)
            }
        }

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = mpm.getMediaProjection(resultCode, data)
        if (projection == null) {
            AiVisionTerminalBus.appendLog("ERROR: MediaProjection permission returned null.")
            stopSelf()
            return
        }
        mediaProjection = projection
        projection.registerCallback(projectionCallback, handler)

        try {
            createReaderAndVirtualDisplay(projection, handler)
            AiVisionTerminalBus.setScreenVisionActive(true)
            val aimEnabled = ControlLayoutManager.isAiAimEnabled(this)
            val str = ControlLayoutManager.getAiAimStrength(this)
            val fovRadius = ControlLayoutManager.getAiFovRadiusPx(this).roundToInt()
            val teamFilter = ControlLayoutManager.isAiTeamFilterEnabled(this)
            AiVisionTerminalBus.appendLog(
                String.format(
                    java.util.Locale.US,
                    "AI STATUS: ONLINE (%dx%d) • AimAssist=%s • Strength=%.1f • FOV=%dpx • IgnoreTeammates=%s",
                    captureWidth,
                    captureHeight,
                    if (aimEnabled) "ON" else "OFF",
                    str,
                    fovRadius,
                    if (teamFilter) "ON" else "OFF"
                )
            )
        } catch (t: Throwable) {
            AiVisionTerminalBus.appendLog("ERROR: VirtualDisplay setup failed: ${t.message}")
            stopSelf()
        }
    }

    private fun getSafePaddedBuffer(capacity: Int): java.nio.ByteBuffer {
        var buf = safeByteBuffer
        if (buf == null || buf.capacity() < capacity) {
            buf = java.nio.ByteBuffer.allocateDirect(capacity)
            safeByteBuffer = buf
        }
        return buf
    }

    private fun createConfiguredImageReader(width: Int, height: Int, handler: Handler): ImageReader {
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 4)
        reader.setOnImageAvailableListener({ r ->
            val image = try {
                r.acquireLatestImage()
            } catch (_: Throwable) {
                null
            } ?: return@setOnImageAvailableListener

            try {
                val frameW: Int
                val frameH: Int
                val activeAnalyzer: AiAimVisionAnalyzer?
                synchronized(captureLock) {
                    if (r !== imageReader) return@setOnImageAvailableListener
                    frameW = r.width
                    frameH = r.height
                    activeAnalyzer = analyzer
                }

                val planes = image.planes
                if (planes.isNotEmpty()) {
                    val plane = planes[0]
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride.coerceAtLeast(1)
                    val rowStride = plane.rowStride
                    val rowPadding = (rowStride - pixelStride * frameW).coerceAtLeast(0)
                    val bmpWidth = frameW + (rowPadding / pixelStride)
                    val neededBytes = bmpWidth * frameH * 4

                    var bmp = reusableBitmap
                    if (bmp == null || bmp.width != bmpWidth || bmp.height != frameH || bmp.isRecycled) {
                        bmp?.recycle()
                        bmp = Bitmap.createBitmap(bmpWidth, frameH, Bitmap.Config.ARGB_8888)
                        reusableBitmap = bmp
                    }

                    buffer.rewind()
                    if (buffer.remaining() >= neededBytes) {
                        bmp.copyPixelsFromBuffer(buffer)
                    } else {
                        val safeBuf = getSafePaddedBuffer(neededBytes)
                        safeBuf.clear()
                        safeBuf.put(buffer)
                        while (safeBuf.hasRemaining()) {
                            safeBuf.put(0.toByte())
                        }
                        safeBuf.rewind()
                        bmp.copyPixelsFromBuffer(safeBuf)
                    }

                    val cropped = if (bmpWidth == frameW) {
                        bmp
                    } else {
                        Bitmap.createBitmap(bmp, 0, 0, frameW, frameH)
                    }
                    activeAnalyzer?.processBitmap(cropped)
                    if (cropped !== bmp) {
                        cropped.recycle()
                    }
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    image.close()
                } catch (_: Throwable) {
                }
            }
        }, handler)
        return reader
    }

    private fun createReaderAndVirtualDisplay(projection: MediaProjection, handler: Handler) {
        if (virtualDisplay != null) return
        val reader = createConfiguredImageReader(captureWidth, captureHeight, handler)
        synchronized(captureLock) {
            imageReader = reader
        }

        virtualDisplay = projection.createVirtualDisplay(
            "SwiftKeyM-AiVision",
            captureWidth,
            captureHeight,
            screenDensityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )
    }

    private fun swapImageReaderAndResizeDisplay(rawWidth: Int, rawHeight: Int, reason: String) {
        val vd = virtualDisplay ?: return
        val handler = captureHandler ?: return
        val (nextW, nextH) = computeTargetCaptureSize(rawWidth, rawHeight)

        synchronized(captureLock) {
            if (nextW == captureWidth && nextH == captureHeight) return
            val oldReader = imageReader
            try {
                val newReader = createConfiguredImageReader(nextW, nextH, handler)
                vd.setSurface(newReader.surface)
                vd.resize(nextW, nextH, screenDensityDpi)
                captureWidth = nextW
                captureHeight = nextH
                imageReader = newReader
                reusableBitmap?.recycle()
                reusableBitmap = null
                try {
                    oldReader?.setOnImageAvailableListener(null, null)
                    oldReader?.close()
                } catch (_: Throwable) {
                }
                AiVisionTerminalBus.appendLog("AI STATUS: RESIZED (${nextW}x${nextH}) • $reason")
            } catch (t: Throwable) {
                AiVisionTerminalBus.appendLog("WARN: Reader swap failed ($reason): ${t.message}")
            }
        }
    }

    private fun teardownCapture() {
        AiVisionTerminalBus.setScreenVisionActive(false)
        try {
            displayManager?.unregisterDisplayListener(displayListener)
        } catch (_: Throwable) {
        }
        displayManager = null

        synchronized(captureLock) {
            try {
                virtualDisplay?.release()
            } catch (_: Throwable) {
            }
            virtualDisplay = null

            try {
                imageReader?.setOnImageAvailableListener(null, null)
                imageReader?.close()
            } catch (_: Throwable) {
            }
            imageReader = null

            try {
                mediaProjection?.unregisterCallback(projectionCallback)
                mediaProjection?.stop()
            } catch (_: Throwable) {
            }
            mediaProjection = null

            analyzer?.close()
            analyzer = null

            reusableBitmap?.recycle()
            reusableBitmap = null
        }

        captureThread?.quitSafely()
        captureThread = null
        captureHandler = null
    }

    override fun onDestroy() {
        super.onDestroy()
        teardownCapture()
    }
}
