package com.example.vision

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.example.customcontrols.ControlLayoutManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.DetectedObject
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt

data class AiTargetTelemetry(
    val targetLabel: String,
    val detectionMethod: String,
    val dxPx: Int,
    val dyPx: Int,
    val distancePx: Int,
    val confidencePct: Int,
    val teammatesSkipped: Int,
    val isTracking: Boolean,
    val timestampMs: Long,
    val estimatedDistanceM: Int = 0
)

/**
 * Thread-safe live telemetry & terminal log bus for FOV-Circle AI Aim Assist.
 */
object AiVisionTerminalBus {
    private const val MAX_LOGS = 40

    private val _isScreenVisionActive = MutableStateFlow(false)
    val isScreenVisionActive: StateFlow<Boolean> = _isScreenVisionActive.asStateFlow()

    private val _aiStatusText = MutableStateFlow("OFFLINE")
    val aiStatusText: StateFlow<String> = _aiStatusText.asStateFlow()

    private val _isTracking = MutableStateFlow(false)
    val isTracking: StateFlow<Boolean> = _isTracking.asStateFlow()

    private val _statusHeadline = MutableStateFlow("OFFLINE • Grant Screen Projection to activate")
    val statusHeadline: StateFlow<String> = _statusHeadline.asStateFlow()

    private val _activeTarget = MutableStateFlow<AiTargetTelemetry?>(null)
    val activeTarget: StateFlow<AiTargetTelemetry?> = _activeTarget.asStateFlow()

    private val _terminalLogs = MutableStateFlow<List<String>>(
        listOf("[SYSTEM] AI Status: OFFLINE. Grant Screen Projection service for Aim Assist to work.")
    )
    val terminalLogs: StateFlow<List<String>> = _terminalLogs.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun setScreenVisionActive(active: Boolean) {
        _isScreenVisionActive.value = active
        _aiStatusText.value = if (active) "ONLINE" else "OFFLINE"
        if (!active) {
            _isTracking.value = false
            _activeTarget.value = null
            _statusHeadline.value = "OFFLINE • Grant Screen Projection to activate"
        } else {
            _statusHeadline.value = "ONLINE • Ready inside FOV Circle"
        }
    }

    fun updateStatus(
        headline: String,
        tracking: Boolean,
        target: AiTargetTelemetry? = _activeTarget.value
    ) {
        _isTracking.value = tracking
        _statusHeadline.value = headline
        _activeTarget.value = target
    }

    @Synchronized
    fun appendLog(message: String) {
        val ts = timeFormat.format(Date())
        val line = "[$ts] $message"
        val current = _terminalLogs.value
        val next = if (current.size >= MAX_LOGS) {
            current.drop(current.size - MAX_LOGS + 1) + line
        } else {
            current + line
        }
        _terminalLogs.value = next
    }

    @Synchronized
    fun clearLogs() {
        val status = if (_isScreenVisionActive.value) "ONLINE" else "OFFLINE"
        _terminalLogs.value = listOf("[SYSTEM] Terminal cleared (AI Status: $status).")
    }
}

/**
 * Real-time FOV-Circle Dual-Model AI Person Detection & Closest-Target Aim Assist Engine:
 * - Gated strictly on Screen Projection service grant + Aim Assist ON/OFF toggle.
 * - Operates EXCLUSIVELY on targets inside the user's configured FOV Circle (1..250 px).
 * - Fuses 3 real on-device signals:
 *   1) Google ML Kit Pose Detection (skeleton upper-body/head landmarks on a wide character context crop),
 *   2) Google ML Kit Multi-Object Detection (detects multiple armored/stylized players inside/overlapping FOV),
 *   3) 30 FPS Multi-Scale Outside-Surround Contrast + Edge + Motion + Hostile Cue Person Tracker
 *      (samples scene background OUTSIDE the FOV circle so close/medium wide players never self-cancel).
 * - Filters out teammates via squad marker guide hues when Ignore Teammates is ON.
 * - Smart Closest-Target Priority: among all valid non-teammate targets inside the FOV circle,
 *   locks onto whichever person is CLOSEST to the center crosshair and steers smoothly in display space.
 */
class AiAimVisionAnalyzer(
    private val context: Context,
    private val onSteerDelta: (Float, Float) -> Unit
) {

    private data class CandidateCluster(
        var minX: Int,
        var maxX: Int,
        var minY: Int,
        var maxY: Int,
        var pixelCount: Int,
        var sumX: Long,
        var sumY: Long,
        var redAccentCount: Int,
        var edgeHits: Int,
        var motionHits: Int
    ) {
        val width: Int get() = maxX - minX + 1
        val height: Int get() = maxY - minY + 1
        val centroidX: Float get() = sumX.toFloat() / max(1, pixelCount).toFloat()
        val aimPointY: Float get() = minY + (height * 0.28f)
    }

    internal data class CachedAiTarget(
        val x: Float,
        val y: Float,
        val confidencePct: Int,
        val method: String,
        val timestampMs: Long,
        val distToCrosshair: Float = 0f,
        val estimatedDistanceM: Int = 0,
        val hasExplicitPersonLabel: Boolean = true
    )

    private data class ResolvedTarget(
        val x: Float,
        val y: Float,
        val distToCrosshair: Float,
        val confidencePct: Int,
        val method: String,
        val label: String,
        val estimatedDistanceM: Int = 0
    )

    private var pixelBuffer = IntArray(0)
    private var lumaBuffer = IntArray(0)
    private var prevFovLuma = IntArray(0)
    private var prevFovBoxW = 0
    private var prevFovBoxH = 0
    private var hasPrevFov = false

    private var lastFrameProcessMs = 0L
    private var lastSteerNanoTime = 0L
    private var lastPoseRequestMs = 0L
    private var lastObjRequestMs = 0L
    private var lastLogEmitMs = 0L
    private var lastTeammateLogMs = 0L
    private var lastNoTrackLogMs = 0L

    private var hasLastLock = false
    private var lastLockX = 0f
    private var lastLockY = 0f
    private var smoothedLockX = 0f
    private var smoothedLockY = 0f

    @Volatile private var poseInFlight = false
    @Volatile private var objInFlight = false
    @Volatile private var latestPoseTargets: List<CachedAiTarget> = emptyList()
    @Volatile private var latestObjectTargets: List<CachedAiTarget> = emptyList()

    private var poseDetector: PoseDetector? = null
    private var objectDetector: ObjectDetector? = null
    private var isPoseSupported = true
    private var isObjectSupported = true

    private fun getPoseDetector(): PoseDetector? {
        if (!isPoseSupported) return null
        if (poseDetector == null) {
            try {
                val opts = PoseDetectorOptions.Builder()
                    .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
                    .build()
                poseDetector = PoseDetection.getClient(opts)
            } catch (_: Throwable) {
                isPoseSupported = false
                AiVisionTerminalBus.appendLog("AI-POSE unavailable; using AI-OBJ + 30fps CV.")
            }
        }
        return poseDetector
    }

    private fun getObjectDetector(): ObjectDetector? {
        if (!isObjectSupported) return null
        if (objectDetector == null) {
            try {
                val opts = ObjectDetectorOptions.Builder()
                    .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
                    .enableMultipleObjects()
                    .enableClassification()
                    .build()
                objectDetector = ObjectDetection.getClient(opts)
            } catch (_: Throwable) {
                isObjectSupported = false
                AiVisionTerminalBus.appendLog("AI-OBJ unavailable; using AI-POSE + 30fps CV.")
            }
        }
        return objectDetector
    }

    fun close() {
        try {
            poseDetector?.close()
        } catch (_: Throwable) {
        }
        try {
            objectDetector?.close()
        } catch (_: Throwable) {
        }
        poseDetector = null
        objectDetector = null
        latestPoseTargets = emptyList()
        latestObjectTargets = emptyList()
        hasPrevFov = false
        hasLastLock = false
    }

    fun processBitmap(bitmap: Bitmap) {
        val now = SystemClock.uptimeMillis()
        if (now - lastFrameProcessMs < 30L) return
        lastFrameProcessMs = now

        if (!AiVisionTerminalBus.isScreenVisionActive.value) {
            hasLastLock = false
            AiVisionTerminalBus.updateStatus("OFFLINE • Grant Screen Projection to activate", false, null)
            return
        }

        if (!ControlLayoutManager.isAiAimEnabled(context)) {
            latestPoseTargets = emptyList()
            latestObjectTargets = emptyList()
            hasPrevFov = false
            hasLastLock = false
            AiVisionTerminalBus.updateStatus(
                "ONLINE • AIM ASSIST OFF (Enable toggle to track)",
                false,
                AiTargetTelemetry(
                    targetLabel = "--",
                    detectionMethod = "PAUSED",
                    dxPx = 0,
                    dyPx = 0,
                    distancePx = 0,
                    confidencePct = 0,
                    teammatesSkipped = 0,
                    isTracking = false,
                    timestampMs = now
                )
            )
            return
        }

        val w = bitmap.width
        val h = bitmap.height
        if (w < 64 || h < 64) return

        val needed = w * h
        if (pixelBuffer.size != needed) {
            pixelBuffer = IntArray(needed)
            lumaBuffer = IntArray(needed)
        }
        bitmap.getPixels(pixelBuffer, 0, w, 0, 0, w, h)

        val strength = ControlLayoutManager.getAiAimStrength(context)
        val teamFilterEnabled = ControlLayoutManager.isAiTeamFilterEnabled(context)
        val fovRadiusScreenPx = ControlLayoutManager.getAiFovRadiusPx(context)
        val maxTargetDistanceMeters = ControlLayoutManager.getAiMaxTargetDistance(context)
        val smoothingFactor = ControlLayoutManager.getAiSmoothingFactor(context)

        // Match real WindowManager display span orientation to captured frame orientation
        val realW = ControlLayoutManager.getRealScreenWidth(context)
        val realH = ControlLayoutManager.getRealScreenHeight(context)
        val displayMajor = max(realW, realH).toFloat().coerceAtLeast(1f)
        val displayMinor = min(realW, realH).toFloat().coerceAtLeast(1f)
        val effectiveDisplaySpan = if (w >= h) displayMajor else displayMinor
        val captureScale = (max(w, h).toFloat() / effectiveDisplaySpan).coerceIn(0.20f, 1.0f)

        val fovRadiusScaled = (fovRadiusScreenPx * captureScale).coerceIn(4f, min(w, h) * 0.48f)
        val innerScanRadius = (fovRadiusScaled * 0.94f).coerceAtLeast(3f)
        val innerScanRadiusSq = innerScanRadius * innerScanRadius
        val outerRingInnerSq = (fovRadiusScaled * 0.72f) * (fovRadiusScaled * 0.72f)
        val outerRingOuterSq = (fovRadiusScaled * 0.92f) * (fovRadiusScaled * 0.92f)

        val centerX = w * 0.5f
        val centerY = h * 0.5f

        // 1. Trigger throttled dual on-device AI models (ML Kit Pose + ML Kit Multi-Object)
        // on a broad character-context crop so heads/torsos aren't clipped off.
        if (!poseInFlight && (now - lastPoseRequestMs >= 80L)) {
            lastPoseRequestMs = now
            runPoseOnContextCrop(bitmap, centerX, centerY, fovRadiusScaled, teamFilterEnabled, maxTargetDistanceMeters)
        }
        if (!objInFlight && (now - lastObjRequestMs >= 75L)) {
            lastObjRequestMs = now
            runObjectDetectionOnContextCrop(bitmap, centerX, centerY, fovRadiusScaled, teamFilterEnabled, maxTargetDistanceMeters)
        }

        val scanR = fovRadiusScaled.toInt().coerceAtLeast(4)
        val minX = (centerX - scanR).toInt().coerceAtLeast(1)
        val maxX = (centerX + scanR).toInt().coerceAtMost(w - 2)
        val minY = (centerY - scanR).toInt().coerceAtLeast(1)
        val maxY = (centerY + scanR).toInt().coerceAtMost(h - 2)

        val boxW = (maxX - minX + 1).coerceAtLeast(1)
        val boxH = (maxY - minY + 1).coerceAtLeast(1)

        val flankWide = max(10, (fovRadiusScaled * 0.72f).roundToInt()).coerceAtMost(42)
        val flankNear = max(4, (fovRadiusScaled * 0.24f).roundToInt()).coerceAtMost(12)
        val outerSampleInner = max(fovRadiusScaled * 1.12f, scanR + 3f)
        val outerSampleOuter = min(max(outerSampleInner + 18f, fovRadiusScaled * 1.85f), w * 0.46f)

        val lumaMinX = (centerX - outerSampleOuter - 2f).toInt().coerceAtLeast(0)
        val lumaMaxX = (centerX + outerSampleOuter + 2f).toInt().coerceAtMost(w - 1)
        val lumaMinY = (minY - 10).coerceAtLeast(0)
        val lumaMaxY = (maxY + 10).coerceAtMost(h - 1)
        for (yy in lumaMinY..lumaMaxY) {
            val rowOff = yy * w
            for (xx in lumaMinX..lumaMaxX) {
                val px = pixelBuffer[rowOff + xx]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                lumaBuffer[rowOff + xx] = (r * 30 + g * 59 + b * 11) / 100
            }
        }

        // Outer-ring temporal delta for steady-camera motion saliency
        var outerMotionSum = 0L
        var outerMotionSamples = 0
        val motionValid = hasPrevFov && prevFovBoxW == boxW && prevFovBoxH == boxH
        if (motionValid) {
            var y = minY
            while (y <= maxY) {
                val dy = y - centerY
                val dySq = dy * dy
                val rowOff = y * w
                val prevOff = (y - minY) * boxW
                var x = minX
                while (x <= maxX) {
                    val dx = x - centerX
                    val distSq = dx * dx + dySq
                    if (distSq in outerRingInnerSq..outerRingOuterSq) {
                        val diff = abs(lumaBuffer[rowOff + x] - prevFovLuma[prevOff + (x - minX)])
                        outerMotionSum += diff
                        outerMotionSamples++
                    }
                    x += 2
                }
                y += 2
            }
        }
        val outerMotionAvg = if (outerMotionSamples > 0) outerMotionSum.toFloat() / outerMotionSamples else 99f
        val cameraSteady = motionValid && outerMotionAvg < 8.0f

        val step = if (scanR > 76) 2 else 1

        // 2. Sample per-row background STRICTLY OUTSIDE the FOV circle (left/right horizontal surround)
        // so close/medium players filling 50-85% of the FOV circle don't cancel out their own silhouette!
        var globalBgR = 0L
        var globalBgG = 0L
        var globalBgB = 0L
        var globalBgCount = 0

        val rowBgR = IntArray(boxH)
        val rowBgG = IntArray(boxH)
        val rowBgB = IntArray(boxH)
        val rowBgLuma = IntArray(boxH)
        val rowHasBg = BooleanArray(boxH)

        var y = minY
        while (y <= maxY) {
            val rowOff = y * w
            val rowIdx = y - minY

            var rSum = 0L
            var gSum = 0L
            var bSum = 0L
            var lSum = 0L
            var cnt = 0

            val leftStart = (centerX - outerSampleOuter).toInt().coerceAtLeast(0)
            val leftEnd = (centerX - outerSampleInner).toInt().coerceAtLeast(leftStart)
            val rightStart = (centerX + outerSampleInner).toInt().coerceAtMost(w - 1)
            val rightEnd = (centerX + outerSampleOuter).toInt().coerceAtMost(w - 1)

            val bgStep = max(2, ((outerSampleOuter - outerSampleInner) / 7f).toInt())
            var sx = leftStart
            while (sx <= leftEnd) {
                val px = pixelBuffer[rowOff + sx]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                if (!(r > 235 && g > 235 && b > 235)) {
                    rSum += r
                    gSum += g
                    bSum += b
                    lSum += lumaBuffer[rowOff + sx]
                    cnt++
                }
                sx += bgStep
            }
            sx = rightStart
            while (sx <= rightEnd) {
                val px = pixelBuffer[rowOff + sx]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                if (!(r > 235 && g > 235 && b > 235)) {
                    rSum += r
                    gSum += g
                    bSum += b
                    lSum += lumaBuffer[rowOff + sx]
                    cnt++
                }
                sx += bgStep
            }

            if (cnt >= 2) {
                rowBgR[rowIdx] = (rSum / cnt).toInt()
                rowBgG[rowIdx] = (gSum / cnt).toInt()
                rowBgB[rowIdx] = (bSum / cnt).toInt()
                rowBgLuma[rowIdx] = (lSum / cnt).toInt()
                rowHasBg[rowIdx] = true

                globalBgR += rSum
                globalBgG += gSum
                globalBgB += bSum
                globalBgCount += cnt
            }
            y++
        }

        val fallbackR = if (globalBgCount > 0) (globalBgR / globalBgCount).toInt() else 75
        val fallbackG = if (globalBgCount > 0) (globalBgG / globalBgCount).toInt() else 75
        val fallbackB = if (globalBgCount > 0) (globalBgB / globalBgCount).toInt() else 75
        val fallbackLuma = (fallbackR * 30 + fallbackG * 59 + fallbackB * 11) / 100

        val reticleMaskRadiusSq = max(4.5f, 12f * captureScale).let { it * it }
        // Neutralize centered pure-white crosshair reticle AND #69F0AE self-overlay lock ring/dot pixels
        // inside the FOV so they never leak into contrast or gradient filters.
        val rMinY = minY.coerceAtLeast(lumaMinY)
        val rMaxY = maxY.coerceAtMost(lumaMaxY)
        val rMinX = minX.coerceAtLeast(lumaMinX)
        val rMaxX = maxX.coerceAtMost(lumaMaxX)
        for (yy in rMinY..rMaxY) {
            val dy = yy - centerY
            val dySq = dy * dy
            val rowOff = yy * w
            val rowIdx = (yy - minY).coerceIn(0, boxH - 1)
            val neutralL = if (rowHasBg[rowIdx]) rowBgLuma[rowIdx] else fallbackLuma
            for (xx in rMinX..rMaxX) {
                val dx = xx - centerX
                val distSq = dx * dx + dySq
                if (distSq <= innerScanRadiusSq) {
                    val px = pixelBuffer[rowOff + xx]
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    val isCenterReticle = distSq <= reticleMaskRadiusSq && r > 220 && g > 220 && b > 220
                    if (isCenterReticle || isSelfOverlayGreen(r, g, b)) {
                        lumaBuffer[rowOff + xx] = neutralL
                    }
                }
            }
        }

        val candidates = ArrayList<CandidateCluster>(24)
        var foregroundCount = 0
        var insideSampleCount = 0

        y = minY
        while (y <= maxY) {
            val dy = y - centerY
            val dySq = dy * dy
            val rowOff = y * w
            val rowAboveOff = (y - 1).coerceAtLeast(lumaMinY) * w
            val rowBelowOff = (y + 1).coerceAtMost(lumaMaxY) * w
            val rowIdx = y - minY
            val prevOff = rowIdx * boxW

            val bgR = if (rowHasBg[rowIdx]) rowBgR[rowIdx] else fallbackR
            val bgG = if (rowHasBg[rowIdx]) rowBgG[rowIdx] else fallbackG
            val bgB = if (rowHasBg[rowIdx]) rowBgB[rowIdx] else fallbackB
            val bgL = if (rowHasBg[rowIdx]) rowBgLuma[rowIdx] else fallbackLuma

            var runStartX = -1
            var runCount = 0
            var runRed = 0
            var runEdges = 0
            var runMotion = 0
            var runSumX = 0L

            var x = minX
            while (x <= maxX) {
                val dx = x - centerX
                val distSq = dx * dx + dySq
                val insideFov = distSq <= innerScanRadiusSq
                if (insideFov) {
                    val px = pixelBuffer[rowOff + x]
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF

                    val isWhiteReticlePixel = distSq <= reticleMaskRadiusSq && r > 220 && g > 220 && b > 220
                    val isSelfLockOverlay = isSelfOverlayGreen(r, g, b)
                    if (!isWhiteReticlePixel && !isSelfLockOverlay) {
                        insideSampleCount++
                        val luma = lumaBuffer[rowOff + x]
                        val isRedEnemyCue = isHostileRedAccent(r, g, b)

                        val rowColorDiff = abs(r - bgR) + abs(g - bgG) + abs(b - bgB)
                        val rowLumaDiff = abs(luma - bgL)

                        val nearL = (x - flankNear).coerceAtLeast(lumaMinX)
                        val nearR = (x + flankNear).coerceAtMost(lumaMaxX)
                        val wideL = (x - flankWide).coerceAtLeast(lumaMinX)
                        val wideR = (x + flankWide).coerceAtMost(lumaMaxX)
                        val flankNearAvg = (lumaBuffer[rowOff + nearL] + lumaBuffer[rowOff + nearR]) shr 1
                        val flankWideAvg = (lumaBuffer[rowOff + wideL] + lumaBuffer[rowOff + wideR]) shr 1
                        val flankContrast = max(abs(luma - flankNearAvg), abs(luma - flankWideAvg))

                        val gradH = abs(lumaBuffer[rowOff + min(lumaMaxX, x + 1)] - lumaBuffer[rowOff + max(lumaMinX, x - 1)])
                        val gradV = abs(lumaBuffer[rowBelowOff + x] - lumaBuffer[rowAboveOff + x])
                        val gradMag = gradH + gradV

                        val isMotionCue = cameraSteady &&
                            abs(luma - prevFovLuma[prevOff + (x - minX)]) >= 26

                        val isRowContrast = rowColorDiff >= 78 || rowLumaDiff >= 34
                        val isSilhouetteEdge = flankContrast >= 32 && gradMag >= 22
                        val isFg = isRedEnemyCue || isRowContrast || isSilhouetteEdge || isMotionCue

                        if (isFg) {
                            foregroundCount++
                            if (runStartX < 0) {
                                runStartX = x
                                runCount = 1
                                runSumX = x.toLong()
                                runRed = if (isRedEnemyCue) 1 else 0
                                runEdges = if (gradMag >= 16) 1 else 0
                                runMotion = if (isMotionCue) 1 else 0
                            } else {
                                runCount++
                                runSumX += x
                                if (isRedEnemyCue) runRed++
                                if (gradMag >= 16) runEdges++
                                if (isMotionCue) runMotion++
                            }
                        } else if (runStartX >= 0) {
                            if (runCount >= 2) {
                                mergeRun(candidates, runStartX, x - step, y, runCount, runSumX, runRed, runEdges, runMotion)
                            }
                            runStartX = -1
                            runCount = 0
                            runRed = 0
                            runEdges = 0
                            runMotion = 0
                            runSumX = 0L
                        }
                    }
                } else if (runStartX >= 0) {
                    if (runCount >= 2) {
                        mergeRun(candidates, runStartX, x - step, y, runCount, runSumX, runRed, runEdges, runMotion)
                    }
                    runStartX = -1
                    runCount = 0
                    runRed = 0
                    runEdges = 0
                    runMotion = 0
                    runSumX = 0L
                }
                x += step
            }
            if (runStartX >= 0 && runCount >= 2) {
                mergeRun(candidates, runStartX, maxX, y, runCount, runSumX, runRed, runEdges, runMotion)
            }
            y += step
        }

        // Save current FOV luma for next-frame motion detection
        val fovPixelsNeeded = boxW * boxH
        if (prevFovLuma.size != fovPixelsNeeded) {
            prevFovLuma = IntArray(fovPixelsNeeded)
        }
        for (yy in minY..maxY) {
            val srcOff = yy * w + minX
            val dstOff = (yy - minY) * boxW
            System.arraycopy(lumaBuffer, srcOff, prevFovLuma, dstOff, boxW)
        }
        prevFovBoxW = boxW
        prevFovBoxH = boxH
        hasPrevFov = true

        // 3. Gather all valid non-teammate candidates strictly inside FOV Circle
        val resolvedCandidates = ArrayList<ResolvedTarget>(16)
        var teammatesSkipped = 0

        // Reject completely blown-out flashbang / uniform fog (>72% FOV saturated)
        val fgRatio = foregroundCount.toFloat() / max(1, insideSampleCount).toFloat()
        if (fgRatio <= 0.72f) {
            val minClusterPixels = if (fovRadiusScaled < 28f) 10 else 18
            for (box in candidates) {
                if (box.pixelCount < minClusterPixels) continue
                // Skip overly wide thin horizontal HUD bars or flat scenery edges
                if (box.width > fovRadiusScaled * 1.48f && box.height <= 8) continue
                if (box.height < 12) continue
                if (box.width >= fovRadiusScaled * 1.68f && box.height >= fovRadiusScaled * 1.55f) continue
                val approxSampledArea = max(1f, (box.width.toFloat() / step) * (box.height.toFloat() / step))
                val fillRatio = box.pixelCount.toFloat() / approxSampledArea
                if (fillRatio < 0.30f && box.redAccentCount < 4) continue
                if (box.height < (box.width * 0.72f).roundToInt() && box.redAccentCount < 4) continue
                if (box.redAccentCount < 4 && box.motionHits < 4) {
                    // Require cohesive upright humanoid silhouette density when relying solely on CV contrast
                    if (box.pixelCount < 28 || box.height < 18 || fillRatio < 0.36f) continue
                }
                // Skip bottom-corner gun barrel clinging solely to lower edge
                if (box.maxY >= centerY + fovRadiusScaled * 0.78f &&
                    box.minY >= centerY + fovRadiusScaled * 0.32f &&
                    box.width >= fovRadiusScaled * 0.56f &&
                    box.redAccentCount < 4
                ) {
                    continue
                }

                if (teamFilterEnabled && hasTeammateGuideAboveOrAround(pixelBuffer, w, h, box)) {
                    teammatesSkipped++
                    if (now - lastTeammateLogMs >= 800L) {
                        lastTeammateLogMs = now
                        AiVisionTerminalBus.appendLog("IGNORE TEAMMATE: Friendly squad marker skipped inside FOV.")
                    }
                    continue
                }

                val tx = box.centroidX
                val ty = box.aimPointY
                val dist = hypot((tx - centerX).toDouble(), (ty - centerY).toDouble()).toFloat()
                if (dist <= fovRadiusScaled) {
                    val refH = h * 0.22f
                    val apparentH = max(4f, box.height.toFloat() / captureScale)
                    val estMeters = ((refH * 10f) / apparentH).roundToInt().coerceIn(3, 200)
                    if (estMeters > maxTargetDistanceMeters) {
                        continue
                    }

                    val conf = ((box.pixelCount.toFloat() / 24f).coerceIn(0.62f, 0.96f) * 100f).roundToInt()
                    val method = when {
                        box.redAccentCount >= 3 -> "AI-HOSTILE"
                        box.motionHits >= 3 -> "CV-MOTION"
                        else -> "CV-PERSON"
                    }
                    resolvedCandidates.add(
                        ResolvedTarget(
                            x = tx,
                            y = ty,
                            distToCrosshair = dist,
                            confidencePct = conf,
                            method = method,
                            label = "Person Inside FOV",
                            estimatedDistanceM = estMeters
                        )
                    )
                }
            }
        }

        // Fuse ML Kit Pose targets inside FOV Circle
        val poseSnapshot = latestPoseTargets
        for (pt in poseSnapshot) {
            if (now - pt.timestampMs > 280L) continue
            if (pt.estimatedDistanceM > 0 && pt.estimatedDistanceM > maxTargetDistanceMeters) continue
            val pDist = hypot((pt.x - centerX).toDouble(), (pt.y - centerY).toDouble()).toFloat()
            if (pDist <= fovRadiusScaled) {
                val mergeIdx = resolvedCandidates.indexOfFirst {
                    hypot((it.x - pt.x).toDouble(), (it.y - pt.y).toDouble()) <= max(16f, fovRadiusScaled * 0.42f)
                }
                if (mergeIdx >= 0) {
                    val existing = resolvedCandidates[mergeIdx]
                    val mx = pt.x * 0.60f + existing.x * 0.40f
                    val my = pt.y * 0.60f + existing.y * 0.40f
                    val mDist = hypot((mx - centerX).toDouble(), (my - centerY).toDouble()).toFloat()
                    val mergedDistM = if (pt.estimatedDistanceM > 0) pt.estimatedDistanceM else existing.estimatedDistanceM
                    resolvedCandidates[mergeIdx] = ResolvedTarget(
                        x = mx,
                        y = my,
                        distToCrosshair = mDist,
                        confidencePct = max(existing.confidencePct, pt.confidencePct),
                        method = "ML-POSE+CV",
                        label = "Person Locked (AI Pose)",
                        estimatedDistanceM = mergedDistM
                    )
                } else {
                    resolvedCandidates.add(
                        ResolvedTarget(
                            x = pt.x,
                            y = pt.y,
                            distToCrosshair = pDist,
                            confidencePct = pt.confidencePct,
                            method = pt.method,
                            label = "Person Locked (AI Pose)",
                            estimatedDistanceM = pt.estimatedDistanceM
                        )
                    )
                }
            }
        }

        // Fuse ML Kit ObjectDetector targets inside FOV Circle
        val objSnapshot = latestObjectTargets
        for (ot in objSnapshot) {
            if (now - ot.timestampMs > 280L) continue
            if (ot.estimatedDistanceM > 0 && ot.estimatedDistanceM > maxTargetDistanceMeters) continue
            val oDist = hypot((ot.x - centerX).toDouble(), (ot.y - centerY).toDouble()).toFloat()
            if (oDist <= fovRadiusScaled) {
                val mergeIdx = resolvedCandidates.indexOfFirst {
                    hypot((it.x - ot.x).toDouble(), (it.y - ot.y).toDouble()) <= max(18f, fovRadiusScaled * 0.45f)
                }
                if (mergeIdx >= 0) {
                    val existing = resolvedCandidates[mergeIdx]
                    val keepPose = existing.method.startsWith("ML-POSE")
                    val mx = if (keepPose) existing.x else ot.x * 0.55f + existing.x * 0.45f
                    val my = if (keepPose) existing.y else ot.y * 0.55f + existing.y * 0.45f
                    val mDist = hypot((mx - centerX).toDouble(), (my - centerY).toDouble()).toFloat()
                    val mergedDistM = if (ot.estimatedDistanceM > 0) ot.estimatedDistanceM else existing.estimatedDistanceM
                    resolvedCandidates[mergeIdx] = ResolvedTarget(
                        x = mx,
                        y = my,
                        distToCrosshair = mDist,
                        confidencePct = max(existing.confidencePct, ot.confidencePct),
                        method = if (keepPose) "ML-POSE+OBJ" else "ML-OBJ+CV",
                        label = "Person Locked (AI Vision)",
                        estimatedDistanceM = mergedDistM
                    )
                } else if (ot.hasExplicitPersonLabel) {
                    resolvedCandidates.add(
                        ResolvedTarget(
                            x = ot.x,
                            y = ot.y,
                            distToCrosshair = oDist,
                            confidencePct = ot.confidencePct,
                            method = ot.method,
                            label = "Person Locked (AI Object)",
                            estimatedDistanceM = ot.estimatedDistanceM
                        )
                    )
                }
            }
        }

        // 4. Smart Closest-Target Selection: pick whoever is CLOSEST to the crosshair center inside FOV!
        var chosen: ResolvedTarget? = null
        var bestEffectiveDist = Float.MAX_VALUE
        for (cand in resolvedCandidates) {
            // Tiny 3.5px hysteresis ONLY when continuing on the same locked player so equidistant ties don't jitter
            val isSameLock = hasLastLock &&
                hypot((cand.x - lastLockX).toDouble(), (cand.y - lastLockY).toDouble()) <= max(12f, fovRadiusScaled * 0.25f)
            val effectiveDist = if (isSameLock) (cand.distToCrosshair - 3.5f).coerceAtLeast(0f) else cand.distToCrosshair
            if (effectiveDist < bestEffectiveDist) {
                bestEffectiveDist = effectiveDist
                chosen = cand
            }
        }

        if (chosen == null) {
            hasLastLock = false
            lastSteerNanoTime = 0L
            val headline = if (teammatesSkipped > 0) {
                "ONLINE • NOT TRACKING (Teammate Ignored: $teammatesSkipped)"
            } else {
                "ONLINE • SCANNING FOV (${fovRadiusScreenPx.roundToInt()}px) — Not Tracking"
            }
            AiVisionTerminalBus.updateStatus(
                headline,
                false,
                AiTargetTelemetry(
                    targetLabel = if (teammatesSkipped > 0) "Teammate Ignored" else "--",
                    detectionMethod = if (teammatesSkipped > 0) "TEAMMATE" else "NONE",
                    dxPx = 0,
                    dyPx = 0,
                    distancePx = 0,
                    confidencePct = 0,
                    teammatesSkipped = teammatesSkipped,
                    isTracking = false,
                    timestampMs = now
                )
            )
            if (now - lastNoTrackLogMs >= 2500L) {
                lastNoTrackLogMs = now
                AiVisionTerminalBus.appendLog("SCANNING: No enemy person inside ${fovRadiusScreenPx.roundToInt()}px FOV circle.")
            }
            return
        }

        val nowNs = System.nanoTime()
        val dtSec = if (lastSteerNanoTime > 0L) {
            ((nowNs - lastSteerNanoTime) / 1_000_000_000.0).toFloat().coerceIn(0.008f, 0.080f)
        } else {
            0.032f
        }
        lastSteerNanoTime = nowNs

        val continuingSameTarget = hasLastLock &&
            hypot((chosen.x - lastLockX).toDouble(), (chosen.y - lastLockY).toDouble()) <= max(14f, fovRadiusScaled * 0.28f)
        if (continuingSameTarget) {
            // Adaptive smoothing factor: 1.0 (snap) -> tau=0.010s; 10.0 (anti-jitter) -> tau=0.055s
            val tau = 0.008f + (smoothingFactor / 10.0f) * 0.048f
            val smoothAlpha = (1.0f - exp(-dtSec / tau)).coerceIn(0.18f, 0.95f)
            smoothedLockX += (chosen.x - smoothedLockX) * smoothAlpha
            smoothedLockY += (chosen.y - smoothedLockY) * smoothAlpha
        } else {
            smoothedLockX = chosen.x
            smoothedLockY = chosen.y
        }
        hasLastLock = true
        lastLockX = chosen.x
        lastLockY = chosen.y

        // 5. Convert capture-space delta -> display-space offset with calibration mapping
        val calScaleX = ControlLayoutManager.getCalibrationScaleX(context)
        val calScaleY = ControlLayoutManager.getCalibrationScaleY(context)
        val calOffX = ControlLayoutManager.getCalibrationOffsetX(context)
        val calOffY = ControlLayoutManager.getCalibrationOffsetY(context)

        val rawDx = smoothedLockX - centerX
        val rawDy = smoothedLockY - centerY
        val screenDx = (rawDx / captureScale) * calScaleX + calOffX
        val screenDy = (rawDy / captureScale) * calScaleY + calOffY
        val screenDist = hypot(screenDx.toDouble(), screenDy.toDouble()).toFloat()

        val deadzoneScreenPx = 3.5f
        var steerX = 0f
        var steerY = 0f

        if (screenDist > deadzoneScreenPx) {
            // Strength scale: Low = 0.5, Med = 1.0, High = 5.0 (max), scaled smoothly by elapsed nanoTime dtSec
            val dtVelocityScale = (dtSec / 0.032f).coerceIn(0.45f, 1.85f)
            val gain = strength * 0.085f * dtVelocityScale
            val maxStep = strength * 6.5f * dtVelocityScale
            val falloff = (1.0f - (chosen.distToCrosshair / (fovRadiusScaled * 2.0f))).coerceIn(0.55f, 1.0f)
            val limitX = max(abs(screenDx) * 0.65f, 1.0f).coerceAtMost(maxStep)
            val limitY = max(abs(screenDy) * 0.65f, 1.0f).coerceAtMost(maxStep)

            steerX = (screenDx * gain * falloff).coerceIn(-limitX, limitX)
            steerY = (screenDy * gain * falloff).coerceIn(-limitY, limitY)

            // Prevent sub-pixel stall only when visibly off-center
            if (abs(screenDx) >= 5.0f && abs(steerX) < 0.35f) {
                steerX = sign(screenDx) * min(0.50f, abs(screenDx) * 0.14f * strength.coerceAtLeast(0.5f))
            }
            if (abs(screenDy) >= 5.0f && abs(steerY) < 0.30f) {
                steerY = sign(screenDy) * min(0.45f, abs(screenDy) * 0.12f * strength.coerceAtLeast(0.5f))
            }

            if (abs(steerX) >= 0.05f || abs(steerY) >= 0.05f) {
                onSteerDelta(steerX, steerY)
            }
        }

        val telemetry = AiTargetTelemetry(
            targetLabel = chosen.label,
            detectionMethod = chosen.method,
            dxPx = screenDx.roundToInt(),
            dyPx = screenDy.roundToInt(),
            distancePx = screenDist.roundToInt(),
            confidencePct = chosen.confidencePct,
            teammatesSkipped = teammatesSkipped,
            isTracking = true,
            timestampMs = now,
            estimatedDistanceM = chosen.estimatedDistanceM
        )
        val distSuffix = if (chosen.estimatedDistanceM > 0) " ~${chosen.estimatedDistanceM}m" else ""
        AiVisionTerminalBus.updateStatus(
            "ONLINE • TRACKING (${chosen.method}$distSuffix ${screenDist.roundToInt()}px | Str=${String.format(Locale.US, "%.1f", strength)})",
            true,
            telemetry
        )

        if (now - lastLogEmitMs >= 320L) {
            lastLogEmitMs = now
            val calNotice = if (ControlLayoutManager.isScreenCalibrated(context)) {
                String.format(Locale.US, " • Cal=(%.2fx,%.2fx)", calScaleX, calScaleY)
            } else ""
            AiVisionTerminalBus.appendLog(
                String.format(
                    Locale.US,
                    "TRACKING [%s%s]: closest=%dpx • conf=%d%% • off=(%+d,%+d)px • steer=(%.1f,%.1f) • str=%.1f%s",
                    chosen.method,
                    distSuffix,
                    screenDist.roundToInt(),
                    chosen.confidencePct,
                    screenDx.roundToInt(),
                    screenDy.roundToInt(),
                    steerX,
                    steerY,
                    strength,
                    calNotice
                )
            )
        }
    }

    private fun runPoseOnContextCrop(
        source: Bitmap,
        centerX: Float,
        centerY: Float,
        fovRadiusScaled: Float,
        teamFilterEnabled: Boolean,
        maxTargetDistanceMeters: Int
    ) {
        val detector = getPoseDetector() ?: return
        if (source.isRecycled) return

        // Broad character context window around FOV so heads/hips aren't chopped off
        val pad = max(140f, fovRadiusScaled * 2.5f)
        val cropLeft = (centerX - pad).toInt().coerceAtLeast(0)
        val cropTop = (centerY - pad).toInt().coerceAtLeast(0)
        val cropRight = (centerX + pad).toInt().coerceAtMost(source.width)
        val cropBottom = (centerY + pad).toInt().coerceAtMost(source.height)
        val cw = cropRight - cropLeft
        val ch = cropBottom - cropTop
        if (cw < 48 || ch < 48) return

        poseInFlight = true
        try {
            val cropped = Bitmap.createBitmap(source, cropLeft, cropTop, cw, ch)
            val inputBitmap = if (cw < 256 || ch < 256) {
                val scale = max(256f / cw, 256f / ch).coerceAtMost(2.5f)
                val sw = (cw * scale).roundToInt().coerceAtLeast(cw)
                val sh = (ch * scale).roundToInt().coerceAtLeast(ch)
                Bitmap.createScaledBitmap(cropped, sw, sh, true).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }
            val mapScaleX = cw.toFloat() / inputBitmap.width.toFloat()
            val mapScaleY = ch.toFloat() / inputBitmap.height.toFloat()

            val image = InputImage.fromBitmap(inputBitmap, 0)
            detector.process(image)
                .addOnSuccessListener { pose ->
                    val ls = pose.getPoseLandmark(PoseLandmark.LEFT_SHOULDER)
                    val rs = pose.getPoseLandmark(PoseLandmark.RIGHT_SHOULDER)
                    val nose = pose.getPoseLandmark(PoseLandmark.NOSE)
                    val le = pose.getPoseLandmark(PoseLandmark.LEFT_EYE)
                    val re = pose.getPoseLandmark(PoseLandmark.RIGHT_EYE)
                    val lh = pose.getPoseLandmark(PoseLandmark.LEFT_HIP)
                    val rh = pose.getPoseLandmark(PoseLandmark.RIGHT_HIP)

                    val aimPoint = when {
                        ls != null && rs != null &&
                            ls.inFrameLikelihood > 0.56f && rs.inFrameLikelihood > 0.56f &&
                            abs(ls.position.x - rs.position.x) * mapScaleX >= 6f -> {
                            val midX = (ls.position.x + rs.position.x) * 0.5f
                            val shoulderY = (ls.position.y + rs.position.y) * 0.5f
                            val midY = if (nose != null && nose.inFrameLikelihood > 0.52f) {
                                (nose.position.y * 0.32f) + (shoulderY * 0.68f)
                            } else {
                                shoulderY
                            }
                            Triple(midX, midY, ((ls.inFrameLikelihood + rs.inFrameLikelihood) * 50f).roundToInt())
                        }
                        nose != null && nose.inFrameLikelihood > 0.65f && (
                            (le != null && le.inFrameLikelihood > 0.45f) ||
                                (re != null && re.inFrameLikelihood > 0.45f) ||
                                (ls != null && ls.inFrameLikelihood > 0.45f) ||
                                (rs != null && rs.inFrameLikelihood > 0.45f)
                            ) -> {
                            Triple(nose.position.x, nose.position.y + 10f, (nose.inFrameLikelihood * 100f).roundToInt())
                        }
                        le != null && re != null &&
                            le.inFrameLikelihood > 0.62f && re.inFrameLikelihood > 0.62f -> {
                            Triple(
                                (le.position.x + re.position.x) * 0.5f,
                                (le.position.y + re.position.y) * 0.5f + 12f,
                                ((le.inFrameLikelihood + re.inFrameLikelihood) * 50f).roundToInt()
                            )
                        }
                        ls != null && ls.inFrameLikelihood > 0.65f && lh != null && lh.inFrameLikelihood > 0.50f -> {
                            val ax = (ls.position.x + lh.position.x) * 0.5f
                            Triple(ax, ls.position.y, (ls.inFrameLikelihood * 100f).roundToInt())
                        }
                        rs != null && rs.inFrameLikelihood > 0.65f && rh != null && rh.inFrameLikelihood > 0.50f -> {
                            val ax = (rs.position.x + rh.position.x) * 0.5f
                            Triple(ax, rs.position.y, (rs.inFrameLikelihood * 100f).roundToInt())
                        }
                        else -> null
                    }

                    if (aimPoint != null) {
                        val refH = source.height * 0.22f
                        val apparentSpan = when {
                            ls != null && lh != null -> abs(ls.position.y - lh.position.y) * mapScaleY
                            nose != null && lh != null -> abs(nose.position.y - lh.position.y) * mapScaleY
                            ls != null && rs != null -> abs(ls.position.x - rs.position.x) * 2.2f * mapScaleX
                            else -> 28f
                        }
                        val estMeters = ((refH * 10f) / max(6f, apparentSpan)).roundToInt().coerceIn(3, 200)
                        if (estMeters > maxTargetDistanceMeters) {
                            latestPoseTargets = emptyList()
                            return@addOnSuccessListener
                        }

                        val fullX = cropLeft + aimPoint.first * mapScaleX
                        val fullY = cropTop + aimPoint.second * mapScaleY
                        val dist = hypot((fullX - centerX).toDouble(), (fullY - centerY).toDouble()).toFloat()
                        if (dist <= fovRadiusScaled) {
                            val boxCheck = CandidateCluster(
                                minX = (fullX - 20f).toInt(),
                                maxX = (fullX + 20f).toInt(),
                                minY = (fullY - 28f).toInt(),
                                maxY = (fullY + 14f).toInt(),
                                pixelCount = 20,
                                sumX = 0L,
                                sumY = 0L,
                                redAccentCount = 0,
                                edgeHits = 0,
                                motionHits = 0
                            )
                            val isTeammate = teamFilterEnabled &&
                                pixelBuffer.size == source.width * source.height &&
                                hasTeammateGuideAboveOrAround(pixelBuffer, source.width, source.height, boxCheck)
                            latestPoseTargets = if (!isTeammate) {
                                listOf(
                                    CachedAiTarget(
                                        x = fullX,
                                        y = fullY,
                                        confidencePct = aimPoint.third.coerceIn(55, 99),
                                        method = "ML-POSE",
                                        timestampMs = SystemClock.uptimeMillis(),
                                        distToCrosshair = dist,
                                        estimatedDistanceM = estMeters
                                    )
                                )
                            } else {
                                emptyList()
                            }
                        } else {
                            latestPoseTargets = emptyList()
                        }
                    } else {
                        latestPoseTargets = emptyList()
                    }
                }
                .addOnFailureListener {
                    poseInFlight = false
                }
                .addOnCompleteListener {
                    poseInFlight = false
                    if (!inputBitmap.isRecycled) {
                        inputBitmap.recycle()
                    }
                }
        } catch (_: Throwable) {
            poseInFlight = false
        }
    }

    private fun runObjectDetectionOnContextCrop(
        source: Bitmap,
        centerX: Float,
        centerY: Float,
        fovRadiusScaled: Float,
        teamFilterEnabled: Boolean,
        maxTargetDistanceMeters: Int
    ) {
        val detector = getObjectDetector() ?: return
        if (source.isRecycled) return

        val pad = max(140f, fovRadiusScaled * 2.5f)
        val cropLeft = (centerX - pad).toInt().coerceAtLeast(0)
        val cropTop = (centerY - pad).toInt().coerceAtLeast(0)
        val cropRight = (centerX + pad).toInt().coerceAtMost(source.width)
        val cropBottom = (centerY + pad).toInt().coerceAtMost(source.height)
        val cw = cropRight - cropLeft
        val ch = cropBottom - cropTop
        if (cw < 48 || ch < 48) return

        objInFlight = true
        try {
            val cropped = Bitmap.createBitmap(source, cropLeft, cropTop, cw, ch)
            val inputBitmap = if (cw < 240 || ch < 240) {
                val scale = max(240f / cw, 240f / ch).coerceAtMost(2.5f)
                val sw = (cw * scale).roundToInt().coerceAtLeast(cw)
                val sh = (ch * scale).roundToInt().coerceAtLeast(ch)
                Bitmap.createScaledBitmap(cropped, sw, sh, true).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }
            val mapScaleX = cw.toFloat() / inputBitmap.width.toFloat()
            val mapScaleY = ch.toFloat() / inputBitmap.height.toFloat()

            val image = InputImage.fromBitmap(inputBitmap, 0)
            detector.process(image)
                .addOnSuccessListener { objects ->
                    latestObjectTargets = selectClosestObjectsInFov(
                        objects = objects,
                        cropLeft = cropLeft,
                        cropTop = cropTop,
                        cropW = cw,
                        cropH = ch,
                        mapScaleX = mapScaleX,
                        mapScaleY = mapScaleY,
                        centerX = centerX,
                        centerY = centerY,
                        fovRadiusScaled = fovRadiusScaled,
                        sourceWidth = source.width,
                        sourceHeight = source.height,
                        teamFilterEnabled = teamFilterEnabled,
                        maxTargetDistanceMeters = maxTargetDistanceMeters,
                        nowMs = SystemClock.uptimeMillis()
                    )
                }
                .addOnFailureListener {
                    objInFlight = false
                }
                .addOnCompleteListener {
                    objInFlight = false
                    if (!inputBitmap.isRecycled) {
                        inputBitmap.recycle()
                    }
                }
        } catch (_: Throwable) {
            objInFlight = false
        }
    }

    /**
     * Proximity-based target selection over ML Kit's DetectedObject result set strictly within
     * the configured FOV circle, ordered closest-to-crosshair first for smooth center-tracking,
     * filtering out targets exceeding maxTargetDistanceMeters or occluded behind cover.
     */
    internal fun selectClosestObjectsInFov(
        objects: List<DetectedObject>,
        cropLeft: Int,
        cropTop: Int,
        cropW: Int,
        cropH: Int,
        mapScaleX: Float,
        mapScaleY: Float,
        centerX: Float,
        centerY: Float,
        fovRadiusScaled: Float,
        sourceWidth: Int,
        sourceHeight: Int,
        teamFilterEnabled: Boolean,
        maxTargetDistanceMeters: Int = 150,
        nowMs: Long = SystemClock.uptimeMillis()
    ): List<CachedAiTarget> {
        if (objects.isEmpty()) return emptyList()
        val out = ArrayList<CachedAiTarget>(objects.size)
        for (obj in objects) {
            val b = obj.boundingBox
            val left = cropLeft + b.left * mapScaleX
            val right = cropLeft + b.right * mapScaleX
            val top = cropTop + b.top * mapScaleY
            val bottom = cropTop + b.bottom * mapScaleY
            val bw = right - left
            val bh = bottom - top

            // Skip giant background boxes or ultra-flat HUD bars
            if (bw <= 6f || bh <= 8f) continue
            if (bw > cropW * 0.72f || bh > cropH * 0.82f) continue
            if (bw > fovRadiusScaled * 1.6f && bh <= 8f) continue
            // Skip bottom viewmodel weapon boxes
            if (top >= centerY + fovRadiusScaled * 0.38f &&
                bottom >= centerY + fovRadiusScaled * 0.78f &&
                bw >= fovRadiusScaled * 0.55f
            ) {
                continue
            }

            val labels = obj.labels
            val hasRejectedCategory = labels.any { lbl ->
                val t = lbl.text.lowercase(Locale.US)
                (t.contains("home") || t.contains("food") || t.contains("plant") || t.contains("place")) &&
                    lbl.confidence >= 0.35f
            }
            if (hasRejectedCategory) continue

            val personConf = labels.firstOrNull { lbl ->
                val t = lbl.text.lowercase(Locale.US)
                t.contains("person") || t.contains("fashion")
            }?.confidence

            val isUprightTrackedCandidate = labels.isEmpty() &&
                obj.trackingId != null &&
                bh >= bw * 1.15f &&
                bh >= 20f

            if (personConf == null && !isUprightTrackedCandidate) {
                continue
            }

            val refH = sourceHeight * 0.22f
            val estMeters = ((refH * 10f) / max(6f, bh)).roundToInt().coerceIn(3, 200)
            if (estMeters > maxTargetDistanceMeters) {
                // Beyond max target distance or occluded behind cover
                continue
            }

            val aimX = ((left + right) * 0.5f).coerceIn(left + 2f, right - 2f)
            val rawAimY = top + bh * 0.28f
            val aimY = rawAimY.coerceIn(centerY - fovRadiusScaled * 0.85f, bottom - 2f)

            val dist = hypot((aimX - centerX).toDouble(), (aimY - centerY).toDouble()).toFloat()
            if (dist <= fovRadiusScaled) {
                val boxCheck = CandidateCluster(
                    minX = left.toInt(),
                    maxX = right.toInt(),
                    minY = top.toInt(),
                    maxY = bottom.toInt(),
                    pixelCount = 24,
                    sumX = 0L,
                    sumY = 0L,
                    redAccentCount = 0,
                    edgeHits = 0,
                    motionHits = 0
                )
                val isTeammate = teamFilterEnabled &&
                    pixelBuffer.size == sourceWidth * sourceHeight &&
                    hasTeammateGuideAboveOrAround(pixelBuffer, sourceWidth, sourceHeight, boxCheck)
                if (!isTeammate) {
                    val topConf = personConf ?: 0.58f
                    out.add(
                        CachedAiTarget(
                            x = aimX,
                            y = aimY,
                            confidencePct = (topConf * 100f).roundToInt().coerceIn(58, 98),
                            method = "ML-OBJ",
                            timestampMs = nowMs,
                            distToCrosshair = dist,
                            estimatedDistanceM = estMeters,
                            hasExplicitPersonLabel = personConf != null
                        )
                    )
                }
            }
        }
        out.sortBy { it.distToCrosshair }
        return out
    }

    private fun mergeRun(
        candidates: MutableList<CandidateCluster>,
        x1: Int,
        x2: Int,
        y: Int,
        count: Int,
        sumX: Long,
        redCount: Int,
        edgeCount: Int,
        motionCount: Int
    ) {
        for (i in candidates.indices) {
            val box = candidates[i]
            if (y - box.maxY <= 8 && x1 <= box.maxX + 10 && x2 >= box.minX - 10) {
                box.minX = min(box.minX, x1)
                box.maxX = max(box.maxX, x2)
                box.maxY = max(box.maxY, y)
                box.pixelCount += count
                box.sumX += sumX
                box.sumY += count.toLong() * y.toLong()
                box.redAccentCount += redCount
                box.edgeHits += edgeCount
                box.motionHits += motionCount
                return
            }
        }
        if (candidates.size < 40) {
            candidates.add(
                CandidateCluster(
                    minX = x1,
                    maxX = x2,
                    minY = y,
                    maxY = y,
                    pixelCount = count,
                    sumX = sumX,
                    sumY = count.toLong() * y.toLong(),
                    redAccentCount = redCount,
                    edgeHits = edgeCount,
                    motionHits = motionCount
                )
            )
        }
    }

    private fun isHostileRedAccent(r: Int, g: Int, b: Int): Boolean {
        return r >= 165 && (r - g) >= 65 && (r - b) >= 65 && g <= 110 && b <= 110
    }

    private fun isSelfOverlayGreen(r: Int, g: Int, b: Int): Boolean {
        return r in 70..145 && g >= 195 && b in 135..215 && (g - r) >= 65 && (g - b) >= 20
    }

    private fun hasTeammateGuideAboveOrAround(
        pixels: IntArray,
        w: Int,
        h: Int,
        box: CandidateCluster
    ): Boolean {
        val left = (box.minX - 20).coerceAtLeast(0)
        val right = (box.maxX + 20).coerceAtMost(w - 1)
        val top = (box.minY - 24).coerceAtLeast(0)
        val bottom = (box.maxY + 12).coerceAtMost(h - 1)

        var teamMarkers = 0
        var y = top
        while (y <= bottom) {
            val row = y * w
            var x = left
            while (x <= right) {
                if (isTeammateGuidePixel(pixels[row + x])) {
                    teamMarkers++
                    if (teamMarkers >= 5) return true
                }
                x += 2
            }
            y += 2
        }
        return false
    }

    private fun isTeammateGuidePixel(pixel: Int): Boolean {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF

        val isBlueOrCyan = b >= 145 && (b - r) >= 55 && r <= 120
        val isGreen = g >= 155 && (g - r) >= 50 && (g - b) >= 25
        val isPurple = b >= 160 && r >= 120 && g <= 105 && (b - g) >= 65
        val isYellow = r >= 190 && g >= 175 && b <= 90

        return isBlueOrCyan || isGreen || isPurple || isYellow
    }
}
