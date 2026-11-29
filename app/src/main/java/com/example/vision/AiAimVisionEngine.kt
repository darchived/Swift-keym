package com.example.vision

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.example.customcontrols.ControlLayoutManager
import com.google.mlkit.vision.common.InputImage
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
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
    val timestampMs: Long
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
 * Real-time FOV-Circle AI Person Detection & Aim Assist Engine:
 * - Gated strictly on Screen Projection service grant + Aim Assist ON/OFF toggle.
 * - Operates EXCLUSIVELY inside the user's configured FOV Circle (1..250 px). Anything outside
 *   the FOV circle is ignored.
 * - Uses orientation-matched WindowManager bounds for exact 1:1 FOV circle coordinate mapping,
 *   masks out our own white crosshair & FOV circle stroke, and fuses:
 *   1) Per-row adaptive background subtraction (cancels multi-tone walls/floors/gun lighting),
 *   2) Horizontal flank contrast + edge saliency (detects both dark & bright humanoids/dummies),
 *   3) Frame-to-frame motion saliency when camera is steady,
 *   4) Hostile red/orange accent cues, and
 *   5) Bundled on-device ML Kit Pose human skeleton landmarks.
 * - Filters out teammates via squad guide colors when Ignore Teammates is ON.
 * - Steers the crosshair smoothly toward the upper-chest/head of the person inside FOV.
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
        val aimPointY: Float
            get() = minY + (height * 0.28f)
    }

    private data class CachedPoseTarget(
        val x: Float,
        val y: Float,
        val confidencePct: Int,
        val timestampMs: Long
    )

    private var pixelBuffer = IntArray(0)
    private var lumaBuffer = IntArray(0)
    private var prevFovLuma = IntArray(0)
    private var prevFovBoxW = 0
    private var prevFovBoxH = 0
    private var hasPrevFov = false

    private var lastFrameProcessMs = 0L
    private var lastPoseRequestMs = 0L
    private var lastLogEmitMs = 0L
    private var lastTeammateLogMs = 0L
    private var lastNoTrackLogMs = 0L

    @Volatile private var poseInFlight = false
    @Volatile private var latestPoseTarget: CachedPoseTarget? = null
    private var poseDetector: PoseDetector? = null
    private var isPoseSupported = true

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
                AiVisionTerminalBus.appendLog("AI-VISION: Using 30fps CV FOV Person Tracker.")
            }
        }
        return poseDetector
    }

    fun close() {
        try {
            poseDetector?.close()
        } catch (_: Throwable) {
        }
        poseDetector = null
        latestPoseTarget = null
        hasPrevFov = false
    }

    fun processBitmap(bitmap: Bitmap) {
        val now = SystemClock.uptimeMillis()
        // Cap analysis at ~30 FPS for crisp tracking without starving UI/game threads
        if (now - lastFrameProcessMs < 32L) return
        lastFrameProcessMs = now

        if (!AiVisionTerminalBus.isScreenVisionActive.value) {
            AiVisionTerminalBus.updateStatus("OFFLINE • Grant Screen Projection to activate", false, null)
            return
        }

        if (!ControlLayoutManager.isAiAimEnabled(context)) {
            latestPoseTarget = null
            hasPrevFov = false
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
        val fovRadiusDpOrPx = ControlLayoutManager.getAiFovRadiusPx(context)

        // Match real WindowManager display span orientation to captured frame orientation
        val realW = ControlLayoutManager.getRealScreenWidth(context)
        val realH = ControlLayoutManager.getRealScreenHeight(context)
        val displayMajor = max(realW, realH).toFloat().coerceAtLeast(1f)
        val displayMinor = min(realW, realH).toFloat().coerceAtLeast(1f)
        val effectiveDisplaySpan = if (w >= h) displayMajor else displayMinor
        val captureScale = (max(w, h).toFloat() / effectiveDisplaySpan).coerceIn(0.20f, 1.0f)

        val fovRadiusScaled = (fovRadiusDpOrPx * captureScale).coerceIn(4f, min(w, h) * 0.48f)
        val innerScanRadius = (fovRadiusScaled * 0.92f).coerceAtLeast(3f)
        val innerScanRadiusSq = innerScanRadius * innerScanRadius
        val outerRingInnerSq = (fovRadiusScaled * 0.72f) * (fovRadiusScaled * 0.72f)
        val outerRingOuterSq = (fovRadiusScaled * 0.91f) * (fovRadiusScaled * 0.91f)

        val centerX = w * 0.5f
        val centerY = h * 0.5f

        // 1. Trigger throttled ML Kit Human Pose Detection strictly on the FOV Circle crop
        if (!poseInFlight && (now - lastPoseRequestMs >= 95L)) {
            lastPoseRequestMs = now
            runPoseOnFovCrop(bitmap, centerX, centerY, fovRadiusScaled, teamFilterEnabled)
        }

        val scanR = fovRadiusScaled.toInt().coerceAtLeast(4)
        val minX = (centerX - scanR).toInt().coerceAtLeast(1)
        val maxX = (centerX + scanR).toInt().coerceAtMost(w - 2)
        val minY = (centerY - scanR).toInt().coerceAtLeast(1)
        val maxY = (centerY + scanR).toInt().coerceAtMost(h - 2)

        val boxW = (maxX - minX + 1).coerceAtLeast(1)
        val boxH = (maxY - minY + 1).coerceAtLeast(1)

        // Compute fast integer luma only inside the FOV bounding box + flanking margin
        val lumaMinX = (minX - 12).coerceAtLeast(0)
        val lumaMaxX = (maxX + 12).coerceAtMost(w - 1)
        for (yy in minY..maxY) {
            val rowOff = yy * w
            for (xx in lumaMinX..lumaMaxX) {
                val px = pixelBuffer[rowOff + xx]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                lumaBuffer[rowOff + xx] = (r * 30 + g * 59 + b * 11) / 100
            }
        }

        // Check outer-ring frame motion stability to enable steady-camera motion saliency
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
        val cameraSteady = motionValid && outerMotionAvg < 11.5f

        // Compute global fallback outer-arc baseline RGB
        var globalBgR = 0L
        var globalBgG = 0L
        var globalBgB = 0L
        var globalBgCount = 0
        val step = if (scanR > 72) 2 else 1

        // Precompute per-row horizontal edge/flank background inside FOV so bright walls above & dark floors/guns below stay isolated!
        val rowBgR = IntArray(boxH)
        val rowBgG = IntArray(boxH)
        val rowBgB = IntArray(boxH)
        val rowBgLuma = IntArray(boxH)
        val rowHasBg = BooleanArray(boxH)

        var y = minY
        while (y <= maxY) {
            val dy = y - centerY
            val dySq = dy * dy
            val rowOff = y * w
            val rowIdx = y - minY

            var rSum = 0L
            var gSum = 0L
            var bSum = 0L
            var lSum = 0L
            var cnt = 0

            val chordHalf = sqrt(max(0f, fovRadiusScaled * fovRadiusScaled - dySq))
            val innerChord = chordHalf * 0.68f
            val outerChord = chordHalf * 0.91f

            var x = minX
            while (x <= maxX) {
                val absDx = abs(x - centerX)
                if (absDx in innerChord..outerChord) {
                    val px = pixelBuffer[rowOff + x]
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    // Exclude pure bright white HUD ring pixels from background average
                    if (!(r > 235 && g > 235 && b > 235)) {
                        rSum += r
                        gSum += g
                        bSum += b
                        lSum += lumaBuffer[rowOff + x]
                        cnt++
                    }
                }
                x += step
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

        // Center HUD reticle ignore radius for neutral bright-white crosshair pixels ONLY
        val reticleMaskRadiusSq = max(3.5f, 10f * captureScale).let { it * it }
        val flankOffset = max(4, (fovRadiusScaled * 0.28f).roundToInt()).coerceAtMost(11)

        val candidates = ArrayList<CandidateCluster>(24)
        var foregroundCount = 0
        var insideSampleCount = 0

        y = minY
        while (y <= maxY) {
            val dy = y - centerY
            val dySq = dy * dy
            val rowOff = y * w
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

                    // Skip neutral pure-white center crosshair overlay pixels so our reticle isn't tracked
                    val isWhiteReticlePixel = distSq <= reticleMaskRadiusSq && r > 225 && g > 225 && b > 225
                    if (!isWhiteReticlePixel) {
                        insideSampleCount++
                        val luma = lumaBuffer[rowOff + x]
                        val isRedEnemyCue = isHostileRedAccent(r, g, b)

                        // Row-baseline color + luma contrast (handles dark targets & light targets cleanly)
                        val rowColorDiff = abs(r - bgR) + abs(g - bgG) + abs(b - bgB)
                        val rowLumaDiff = abs(luma - bgL)

                        // Local horizontal flanking contrast + silhouette edge sharpness
                        val lx = (x - flankOffset).coerceAtLeast(lumaMinX)
                        val rx = (x + flankOffset).coerceAtMost(lumaMaxX)
                        val flankAvg = (lumaBuffer[rowOff + lx] + lumaBuffer[rowOff + rx]) shr 1
                        val flankContrast = abs(luma - flankAvg)
                        val gradH = abs(lumaBuffer[rowOff + (x + 1)] - lumaBuffer[rowOff + (x - 1)])

                        val isMotionCue = cameraSteady &&
                            abs(luma - prevFovLuma[prevOff + (x - minX)]) >= 20

                        val isSilhouetteEdge = flankContrast >= 24 && gradH >= 10
                        val isRowContrast = rowColorDiff >= 62 || rowLumaDiff >= 26
                        val isFg = isRedEnemyCue || isRowContrast || isSilhouetteEdge || isMotionCue

                        if (isFg) {
                            foregroundCount++
                            if (runStartX < 0) {
                                runStartX = x
                                runCount = 1
                                runSumX = x.toLong()
                                runRed = if (isRedEnemyCue) 1 else 0
                                runEdges = if (gradH >= 12) 1 else 0
                                runMotion = if (isMotionCue) 1 else 0
                            } else {
                                runCount++
                                runSumX += x
                                if (isRedEnemyCue) runRed++
                                if (gradH >= 12) runEdges++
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

        // Ignore full-FOV flashbang / explosion / solid wall (>78% saturated foreground)
        val fgRatio = foregroundCount.toFloat() / max(1, insideSampleCount).toFloat()
        var teammatesSkipped = 0
        var chosenTargetX = 0f
        var chosenTargetY = 0f
        var chosenDist = Float.MAX_VALUE
        var chosenScore = -1f
        var chosenConf = 0
        var chosenMethod = "NONE"
        var chosenLabel = "--"

        if (fgRatio <= 0.78f) {
            val minClusterPixels = if (fovRadiusScaled < 28f) 4 else 7
            for (box in candidates) {
                if (box.pixelCount < minClusterPixels) continue
                // Skip overly wide horizontal HUD lines/bars
                if (box.width > fovRadiusScaled * 1.45f && box.height <= 5) continue
                // Skip wide bottom weapon/optic barrel frames clinging to bottom of FOV
                if (box.maxY >= centerY + fovRadiusScaled * 0.76f &&
                    box.width >= fovRadiusScaled * 0.58f &&
                    box.redAccentCount < 3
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
                val dx = tx - centerX
                val dy = ty - centerY
                val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()

                // Strictly enforce FOV circle boundary
                if (dist <= fovRadiusScaled) {
                    // Score favors humanoid compactness, edge contrast, hostile/motion cues & center proximity
                    val aspect = box.height.toFloat() / max(1, box.width).toFloat()
                    val humanoidBonus = if (aspect in 0.75f..4.5f) 1.45f else 0.85f
                    val hostileBonus = if (box.redAccentCount >= 2) 1.6f else 1.0f
                    val motionBonus = if (box.motionHits >= 3) 1.25f else 1.0f
                    val proximity = (1.15f - (dist / max(1f, fovRadiusScaled)) * 0.65f).coerceIn(0.4f, 1.15f)
                    val score = (box.pixelCount + box.edgeHits * 2 + box.redAccentCount * 4) *
                        humanoidBonus * hostileBonus * motionBonus * proximity

                    if (score > chosenScore) {
                        chosenScore = score
                        chosenDist = dist
                        chosenTargetX = tx
                        chosenTargetY = ty
                        chosenConf = ((box.pixelCount.toFloat() / 28f).coerceIn(0.60f, 0.96f) * 100f).roundToInt()
                        chosenMethod = when {
                            box.redAccentCount >= 3 -> "AI-HOSTILE"
                            box.motionHits >= 4 -> "CV-MOTION"
                            else -> "CV-PERSON"
                        }
                        chosenLabel = "Person Inside FOV"
                    }
                }
            }
        }

        // 4. Prioritize/merge recent ML Kit Pose landmark target strictly inside the FOV circle
        val poseTarget = latestPoseTarget
        if (poseTarget != null && (now - poseTarget.timestampMs <= 260L)) {
            val pdx = poseTarget.x - centerX
            val pdy = poseTarget.y - centerY
            val pDist = hypot(pdx.toDouble(), pdy.toDouble()).toFloat()
            if (pDist <= fovRadiusScaled) {
                if (chosenMethod != "NONE" &&
                    hypot((chosenTargetX - poseTarget.x).toDouble(), (chosenTargetY - poseTarget.y).toDouble()) <= fovRadiusScaled * 0.48f
                ) {
                    chosenTargetX = poseTarget.x * 0.45f + chosenTargetX * 0.55f
                    chosenTargetY = poseTarget.y * 0.45f + chosenTargetY * 0.55f
                    chosenDist = hypot((chosenTargetX - centerX).toDouble(), (chosenTargetY - centerY).toDouble()).toFloat()
                    chosenConf = max(chosenConf, poseTarget.confidencePct)
                    chosenMethod = "ML-POSE+CV"
                    chosenLabel = "Person Locked (AI Pose)"
                } else {
                    chosenTargetX = poseTarget.x
                    chosenTargetY = poseTarget.y
                    chosenDist = pDist
                    chosenConf = poseTarget.confidencePct
                    chosenMethod = "ML-POSE"
                    chosenLabel = "Person Locked (AI Pose)"
                }
            }
        }

        if (chosenMethod == "NONE") {
            val headline = if (teammatesSkipped > 0) {
                "ONLINE • NOT TRACKING (Teammate Ignored: $teammatesSkipped)"
            } else {
                "ONLINE • SCANNING FOV (${fovRadiusDpOrPx.roundToInt()}px) — Not Tracking"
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
                AiVisionTerminalBus.appendLog("SCANNING: No enemy person inside ${fovRadiusDpOrPx.roundToInt()}px FOV circle.")
            }
            return
        }

        // 5. Steer crosshair smoothly toward the detected person inside the FOV circle
        val rawDx = chosenTargetX - centerX
        val rawDy = chosenTargetY - centerY
        val deadzonePx = 1.5f
        var steerX = 0f
        var steerY = 0f

        if (chosenDist > deadzonePx) {
            // Strength scale: Low = 0.5, Med = 1.0, High = 5.0 (max)
            val gain = strength * 0.22f
            val maxStep = strength * 8.0f
            val falloff = (1.0f - (chosenDist / (fovRadiusScaled * 1.65f))).coerceIn(0.45f, 1.0f)
            val limitX = max(abs(rawDx) * 0.85f, 1f).coerceAtMost(maxStep)
            val limitY = max(abs(rawDy) * 0.85f, 1f).coerceAtMost(maxStep)
            steerX = (rawDx * gain * falloff).coerceIn(-limitX, limitX)
            steerY = (rawDy * gain * falloff).coerceIn(-limitY, limitY)
            if (abs(steerX) >= 0.03f || abs(steerY) >= 0.03f) {
                onSteerDelta(steerX, steerY)
            }
        }

        val telemetry = AiTargetTelemetry(
            targetLabel = chosenLabel,
            detectionMethod = chosenMethod,
            dxPx = rawDx.roundToInt(),
            dyPx = rawDy.roundToInt(),
            distancePx = chosenDist.roundToInt(),
            confidencePct = chosenConf,
            teammatesSkipped = teammatesSkipped,
            isTracking = true,
            timestampMs = now
        )
        AiVisionTerminalBus.updateStatus(
            "ONLINE • TRACKING ($chosenMethod ${chosenDist.roundToInt()}px | Str=${String.format(Locale.US, "%.1f", strength)})",
            true,
            telemetry
        )

        if (now - lastLogEmitMs >= 320L) {
            lastLogEmitMs = now
            AiVisionTerminalBus.appendLog(
                String.format(
                    Locale.US,
                    "TRACKING [%s]: conf=%d%% • off=(%+d,%+d)px • steer=(%.1f,%.1f) • str=%.1f",
                    chosenMethod,
                    chosenConf,
                    rawDx.roundToInt(),
                    rawDy.roundToInt(),
                    steerX,
                    steerY,
                    strength
                )
            )
        }
    }

    private fun runPoseOnFovCrop(
        source: Bitmap,
        centerX: Float,
        centerY: Float,
        fovRadiusScaled: Float,
        teamFilterEnabled: Boolean
    ) {
        val detector = getPoseDetector() ?: return
        if (source.isRecycled) return

        val pad = max(48f, fovRadiusScaled * 1.25f)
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
            val inputBitmap = if (cw < 160 || ch < 160) {
                val scale = max(160f / cw, 160f / ch).coerceAtMost(2.5f)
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

                    val aimPoint = when {
                        ls != null && rs != null && ls.inFrameLikelihood > 0.45f && rs.inFrameLikelihood > 0.45f -> {
                            val midX = (ls.position.x + rs.position.x) * 0.5f
                            val midY = if (nose != null && nose.inFrameLikelihood > 0.45f) {
                                (nose.position.y * 0.35f) + (((ls.position.y + rs.position.y) * 0.5f) * 0.65f)
                            } else {
                                (ls.position.y + rs.position.y) * 0.5f
                            }
                            Triple(midX, midY, ((ls.inFrameLikelihood + rs.inFrameLikelihood) * 50f).roundToInt())
                        }
                        nose != null && nose.inFrameLikelihood > 0.50f -> {
                            Triple(nose.position.x, nose.position.y + 8f, (nose.inFrameLikelihood * 100f).roundToInt())
                        }
                        else -> null
                    }

                    if (aimPoint != null) {
                        val fullX = cropLeft + aimPoint.first * mapScaleX
                        val fullY = cropTop + aimPoint.second * mapScaleY
                        val dist = hypot((fullX - centerX).toDouble(), (fullY - centerY).toDouble()).toFloat()
                        if (dist <= fovRadiusScaled) {
                            val boxCheck = CandidateCluster(
                                minX = (fullX - 18f).toInt(),
                                maxX = (fullX + 18f).toInt(),
                                minY = (fullY - 26f).toInt(),
                                maxY = (fullY + 12f).toInt(),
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
                            if (!isTeammate) {
                                latestPoseTarget = CachedPoseTarget(
                                    x = fullX,
                                    y = fullY,
                                    confidencePct = aimPoint.third.coerceIn(55, 99),
                                    timestampMs = SystemClock.uptimeMillis()
                                )
                            } else {
                                latestPoseTarget = null
                            }
                        } else {
                            latestPoseTarget = null
                        }
                    } else {
                        latestPoseTarget = null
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
        return r >= 155 && (r - g) >= 55 && (r - b) >= 55 && g <= 120 && b <= 120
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
