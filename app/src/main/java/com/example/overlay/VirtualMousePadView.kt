package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.example.customcontrols.ControlLayoutManager
import com.example.customcontrols.utils.ControlUtils
import com.example.input.InputBridge
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Always-visible movable floating Virtual Trackpad window when toggled ON.
 * - Top header strip (or whole pad in Edit Mode) repositions and saves X/Y coordinates.
 * - Main pad surface drives crisp relative cursor movement with 3px touch slop & zero deadzone stall.
 * - Optional short tap (< 240ms) dispatches a clean left mouse click when Tap-to-Click is enabled.
 */
@SuppressLint("ViewConstructor")
class VirtualMousePadView(
    context: Context,
    private val windowManager: WindowManager,
    private val windowParams: WindowManager.LayoutParams
) : View(context) {

    var isEditMode: Boolean = false
    var onMoveDelta: ((Float, Float) -> Unit)? = null

    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var currentX = 0f
    private var currentY = 0f
    private var downRawX = 0f
    private var downRawY = 0f
    private var startWindowX = 0
    private var startWindowY = 0
    private var downTimeMs = 0L

    private var isDragging = false
    private var isRepositioning = false

    private var filteredX = 0f
    private var filteredY = 0f
    private var prevSampleDx = 0f
    private var prevSampleDy = 0f
    private var hasPrevSample = false

    private val touchSlopPx = 3f
    private val headerHeightPx = ControlUtils.dpToPx(context, 24f)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8C1E1E1E")
        style = Paint.Style.FILL
    }

    private val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AA141414")
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#88FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = ControlUtils.dpToPx(context, 1.5f)
    }

    private val activeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC69F0AE")
        style = Paint.Style.STROKE
        strokeWidth = ControlUtils.dpToPx(context, 2f)
    }

    private val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EEFFFFFF")
        textSize = ControlUtils.dpToPx(context, 10f)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#66FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = ControlUtils.dpToPx(context, 1.2f)
    }

    private val touchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7700E5FF")
        style = Paint.Style.FILL
    }

    private val touchRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CCFFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = ControlUtils.dpToPx(context, 1.4f)
    }

    private val rectF = RectF()
    private val headerRectF = RectF()

    init {
        setBackgroundColor(Color.TRANSPARENT)
        elevation = ControlUtils.dpToPx(context, 6f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 4f || h <= 4f) return

        val corner = ControlUtils.dpToPx(context, 12f)
        rectF.set(2f, 2f, w - 2f, h - 2f)
        canvas.drawRoundRect(rectF, corner, corner, bgPaint)

        // Slim draggable top handle bar
        headerRectF.set(2f, 2f, w - 2f, headerHeightPx.coerceAtMost(h * 0.4f))
        canvas.save()
        canvas.clipRect(headerRectF)
        canvas.drawRoundRect(rectF, corner, corner, headerPaint)
        canvas.restore()

        val label = if (isEditMode) "⋮⋮ MOVE TRACKPAD" else "⋮⋮ TRACKPAD"
        val baselineY = headerRectF.centerY() - ((headerTextPaint.descent() + headerTextPaint.ascent()) * 0.5f)
        canvas.drawText(label, w * 0.5f, baselineY, headerTextPaint)

        canvas.drawRoundRect(rectF, corner, corner, if (isDragging || isRepositioning) activeBorderPaint else borderPaint)

        // Subtle center reticle inside trackpad body
        val cx = w * 0.5f
        val cy = headerRectF.bottom + (h - headerRectF.bottom) * 0.5f
        val arm = ControlUtils.dpToPx(context, 10f)
        canvas.drawLine(cx - arm, cy, cx + arm, cy, crosshairPaint)
        canvas.drawLine(cx, cy - arm, cx, cy + arm, crosshairPaint)

        if (isDragging && !isRepositioning) {
            val r = ControlUtils.dpToPx(context, 14f)
            canvas.drawCircle(currentX, currentY, r, touchPaint)
            canvas.drawCircle(currentX, currentY, r, touchRingPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val sensX = ControlLayoutManager.getVirtualMousePadSensX(context)
        val sensY = ControlLayoutManager.getVirtualMousePadSensY(context)
        val smoothing = ControlLayoutManager.getVirtualMousePadSmoothing(context).coerceIn(0f, 1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val px = event.getX(idx)
                val py = event.getY(idx)

                if (activePointerId == MotionEvent.INVALID_POINTER_ID) {
                    activePointerId = event.getPointerId(idx)
                    downX = px
                    downY = py
                    lastX = px
                    lastY = py
                    currentX = px
                    currentY = py
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startWindowX = windowParams.x
                    startWindowY = windowParams.y
                    downTimeMs = SystemClock.uptimeMillis()

                    isRepositioning = isEditMode || py <= headerHeightPx
                    isDragging = false
                    filteredX = 0f
                    filteredY = 0f
                    prevSampleDx = 0f
                    prevSampleDy = 0f
                    hasPrevSample = false
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val idx = if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                    event.findPointerIndex(activePointerId)
                } else {
                    -1
                }
                if (idx < 0) return true

                if (isRepositioning) {
                    val moveRawX = event.rawX - downRawX
                    val moveRawY = event.rawY - downRawY
                    if (!isDragging && hypot(moveRawX.toDouble(), moveRawY.toDouble()) >= touchSlopPx) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val screenW = ControlLayoutManager.getRealScreenWidth(context)
                        val screenH = ControlLayoutManager.getRealScreenHeight(context)
                        val maxX = (screenW - width).coerceAtLeast(0)
                        val maxY = (screenH - height).coerceAtLeast(0)
                        windowParams.x = (startWindowX + moveRawX.toInt()).coerceIn(0, maxX)
                        windowParams.y = (startWindowY + moveRawY.toInt()).coerceIn(0, maxY)
                        if (isAttachedToWindow) {
                            try {
                                windowManager.updateViewLayout(this, windowParams)
                            } catch (_: Throwable) {
                            }
                        }
                    }
                    return true
                }

                val currX = event.getX(idx)
                val currY = event.getY(idx)
                currentX = currX
                currentY = currY

                if (!isDragging) {
                    val dist = hypot((currX - downX).toDouble(), (currY - downY).toDouble())
                    if (dist < touchSlopPx) return true
                    isDragging = true
                    lastX = currX
                    lastY = currY
                    invalidate()
                    return true
                }

                val rawDx = currX - lastX
                val rawDy = currY - lastY
                lastX = currX
                lastY = currY

                if (rawDx != 0f || rawDy != 0f) {
                    val rawSpeed = hypot(rawDx.toDouble(), rawDy.toDouble()).toFloat()
                    // Mild acceleration ONLY on quick swipes; slow micro-drags stay linear and crisp
                    val boost = if (rawSpeed > 12f) {
                        1.0f + ((rawSpeed - 12f) / 28f).coerceIn(0f, 0.45f)
                    } else {
                        1.0f
                    }

                    val targetDx = rawDx * boost
                    val targetDy = rawDy * boost

                    val alpha = (1.0f - smoothing * 0.65f).coerceIn(0.25f, 1.0f)
                    filteredX = if (smoothing <= 0.02f) targetDx else filteredX + alpha * (targetDx - filteredX)
                    filteredY = if (smoothing <= 0.02f) targetDy else filteredY + alpha * (targetDy - filteredY)

                    val scaledX = filteredX * sensX
                    val scaledY = filteredY * sensY

                    val moveX = if (hasPrevSample && smoothing > 0.02f) prevSampleDx * 0.25f + scaledX * 0.75f else scaledX
                    val moveY = if (hasPrevSample && smoothing > 0.02f) prevSampleDy * 0.25f + scaledY * 0.75f else scaledY
                    prevSampleDx = scaledX
                    prevSampleDy = scaledY
                    hasPrevSample = true

                    if (abs(moveX) > 0.015f || abs(moveY) > 0.015f) {
                        val sink = onMoveDelta
                        if (sink != null) {
                            sink.invoke(moveX, moveY)
                        } else {
                            InputBridge.sendMouseMove(moveX, moveY)
                        }
                    }
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                val liftedOwningPointer =
                    event.getPointerId(idx) == activePointerId || event.actionMasked != MotionEvent.ACTION_POINTER_UP
                if (liftedOwningPointer) {
                    val wasDrag = isDragging
                    val wasReposition = isRepositioning
                    val elapsed = SystemClock.uptimeMillis() - downTimeMs

                    if (wasReposition && wasDrag) {
                        ControlLayoutManager.setVirtualMousePadPos(context, windowParams.x, windowParams.y)
                    } else if (
                        event.actionMasked != MotionEvent.ACTION_CANCEL &&
                        !wasDrag &&
                        !wasReposition &&
                        !isEditMode &&
                        elapsed <= 240L &&
                        ControlLayoutManager.isVirtualMousePadTapClickEnabled(context)
                    ) {
                        InputBridge.sendMouseButton(MotionEvent.BUTTON_PRIMARY, true)
                        mainHandler.postDelayed({
                            InputBridge.sendMouseButton(MotionEvent.BUTTON_PRIMARY, false)
                        }, 28L)
                    }

                    activePointerId = MotionEvent.INVALID_POINTER_ID
                    isDragging = false
                    isRepositioning = false
                    filteredX = 0f
                    filteredY = 0f
                    prevSampleDx = 0f
                    prevSampleDy = 0f
                    hasPrevSample = false
                    invalidate()
                }
                return true
            }
        }
        return true
    }
}
