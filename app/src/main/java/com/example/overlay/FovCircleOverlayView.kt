package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import com.example.customcontrols.ControlLayoutManager
import com.example.customcontrols.utils.ControlUtils
import com.example.vision.AiVisionTerminalBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Renders the configurable 1..250 px AI FOV Circle overlay.
 * Live-observes AI Vision tracking state & active target so the circle turns bright green (#69F0AE)
 * and renders a subtle live lock-on reticle on the closest tracked person inside the FOV circle.
 *
 * Opacity polarity per specification:
 * - 0.0f = no opacity / 100% visible
 * - 1.0f = completely invisible
 */
@SuppressLint("ViewConstructor")
class FovCircleOverlayView(context: Context) : View(context) {

    private var attachScope: CoroutineScope? = null
    private var collectorJob: Job? = null

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAA000000.toInt()
        style = Paint.Style.STROKE
        strokeWidth = ControlUtils.dpToPx(context, 3.2f)
    }

    private val fovPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = ControlUtils.dpToPx(context, 1.8f)
    }

    private val lockRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF69F0AE.toInt()
        style = Paint.Style.STROKE
        strokeWidth = ControlUtils.dpToPx(context, 1.8f)
    }

    private val trackingDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF69F0AE.toInt()
        style = Paint.Style.FILL
    }

    private val idleDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xEEFFFFFF.toInt()
        style = Paint.Style.FILL
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        attachScope = scope
        collectorJob = scope.launch {
            combine(
                AiVisionTerminalBus.isScreenVisionActive,
                AiVisionTerminalBus.isTracking,
                AiVisionTerminalBus.activeTarget
            ) { active, tracking, target -> Triple(active, tracking, target) }
                .collect {
                    invalidate()
                }
        }
    }

    override fun onDetachedFromWindow() {
        collectorJob?.cancel()
        collectorJob = null
        attachScope?.cancel()
        attachScope = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val opacity = ControlLayoutManager.getAiFovOpacity(context).coerceIn(0f, 1f)
        val visibilityAlpha = (1.0f - opacity).coerceIn(0f, 1f)
        if (visibilityAlpha <= 0.01f) return

        val cx = w / 2f
        val cy = h / 2f
        val radiusPx = ControlLayoutManager.getAiFovRadiusPx(context)

        shadowPaint.alpha = (170f * visibilityAlpha).roundToInt().coerceIn(0, 255)
        fovPaint.alpha = (255f * visibilityAlpha).roundToInt().coerceIn(0, 255)
        idleDotPaint.alpha = (220f * visibilityAlpha).roundToInt().coerceIn(0, 255)
        trackingDotPaint.alpha = (245f * visibilityAlpha).roundToInt().coerceIn(0, 255)
        lockRingPaint.alpha = (235f * visibilityAlpha).roundToInt().coerceIn(0, 255)

        val isTracking = AiVisionTerminalBus.isScreenVisionActive.value &&
            AiVisionTerminalBus.isTracking.value

        fovPaint.color = if (isTracking) 0xFF69F0AE.toInt() else 0xFFFFFFFF.toInt()
        fovPaint.alpha = (255f * visibilityAlpha).roundToInt().coerceIn(0, 255)

        canvas.drawCircle(cx, cy, radiusPx, shadowPaint)
        canvas.drawCircle(cx, cy, radiusPx, fovPaint)
        canvas.drawCircle(cx, cy, ControlUtils.dpToPx(context, 2f), if (isTracking) trackingDotPaint else idleDotPaint)

        val target = AiVisionTerminalBus.activeTarget.value
        if (isTracking && target != null && target.isTracking) {
            var tx = target.dxPx.toFloat()
            var ty = target.dyPx.toFloat()
            val dist = hypot(tx.toDouble(), ty.toDouble()).toFloat()
            if (dist > radiusPx && dist > 0.001f) {
                val scale = radiusPx / dist
                tx *= scale
                ty *= scale
            }
            val lockX = cx + tx
            val lockY = cy + ty
            val lockRadius = ControlUtils.dpToPx(context, 7f)
            canvas.drawCircle(lockX, lockY, lockRadius, lockRingPaint)
            canvas.drawCircle(lockX, lockY, ControlUtils.dpToPx(context, 2.2f), trackingDotPaint)
        }
    }
}
