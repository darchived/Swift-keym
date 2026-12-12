package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.example.customcontrols.ControlLayoutManager
import com.example.customcontrols.utils.ControlUtils
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Resizable rectangular R-Pad Right-Stick Swipe Surface.
 *
 * CRITICAL VISUAL RULE:
 * Strictly a flat rectangular swipe pad with a bold "R" badge in Edit Mode and a
 * bottom-right corner resize handle — NOT a circular analog joystick/knob.
 * In Play Mode, renders completely transparent so gameplay visibility is unobstructed.
 */
@SuppressLint("ViewConstructor")
class RPadView(
    context: Context,
    private val windowManager: WindowManager,
    private val windowParams: WindowManager.LayoutParams
) : View(context) {

    var isEditMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                if (value) {
                    resetRightStickImmediate()
                    setBackgroundColor(Color.TRANSPARENT)
                } else {
                    setBackgroundColor(Color.argb(1, 0, 0, 0))
                }
                invalidate()
            }
        }

    var onRightStickDelta: ((Int, Int) -> Unit)? = null
    var onGeometryChanged: (() -> Unit)? = null

    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var currTouchX = 0f
    private var currTouchY = 0f
    private var lastSwipeDirX = 0f
    private var lastSwipeDirY = 0f
    private var downRawX = 0f
    private var downRawY = 0f
    private var startWindowX = 0
    private var startWindowY = 0
    private var startWindowW = 0
    private var startWindowH = 0
    private var isDragging = false
    private var isEdgeHolding = false
    private var isResizingCorner = false
    private var isMovingPad = false

    private val touchSlopPx = 3f
    private val resizeHandleSizePx = ControlUtils.dpToPx(context, 30f)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isStickActive = false
    private var lastMoveTimeMs = 0L
    private var smoothDx = 0f
    private var smoothDy = 0f
    private var hasSmoothSample = false
    private var lastSentRx = 0
    private var lastSentRy = 0

    private val centerResetRunnable = Runnable {
        if (!isEdgeHolding && isStickActive) {
            isStickActive = false
            lastSentRx = 0
            lastSentRy = 0
            onRightStickDelta?.invoke(0, 0)
        }
    }

    private val edgeHoldRunnable: Runnable = object : Runnable {
        override fun run() {
            if (isEditMode || !isDragging || activePointerId == MotionEvent.INVALID_POINTER_ID) {
                isEdgeHolding = false
                return
            }
            val sens = ControlLayoutManager.getRPadSensitivity(context)
            val edgeStick = computeEdgeHoldStick(currTouchX, currTouchY, sens)
            if (edgeStick != null) {
                isEdgeHolding = true
                isStickActive = true
                lastSentRx = edgeStick.first
                lastSentRy = edgeStick.second
                mainHandler.removeCallbacks(centerResetRunnable)
                onRightStickDelta?.invoke(edgeStick.first, edgeStick.second)
                mainHandler.postDelayed(this, EDGE_HOLD_TICK_MS)
            } else {
                isEdgeHolding = false
                if (isStickActive) {
                    mainHandler.removeCallbacks(centerResetRunnable)
                    mainHandler.postDelayed(centerResetRunnable, CENTER_RESET_DELAY_MS)
                }
            }
        }
    }

    private val editBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8C1E1E1E")
        style = Paint.Style.FILL
    }

    private val editBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CCFFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = ControlUtils.dpToPx(context, 1.8f)
    }

    private val emblemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EEFFFFFF")
        textSize = ControlUtils.dpToPx(context, 36f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val subLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B8D0D0D0")
        textSize = ControlUtils.dpToPx(context, 10f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }

    private val cornerHandlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFFFFF")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = ControlUtils.dpToPx(context, 2.2f)
    }

    private val cornerBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC2C2C2C")
        style = Paint.Style.FILL
    }

    private val rectF = RectF()

    init {
        setBackgroundColor(Color.argb(1, 0, 0, 0))
        isClickable = false
        isFocusable = false
        @SuppressLint("ClickableViewAccessibility")
        setOnTouchListener { _, event ->
            if (isEditMode) {
                handleEditTouch(event)
            } else {
                handlePlayTouch(event)
            }
        }
    }

    private fun dispatchStickIfChanged(rx: Int, ry: Int) {
        if (!isStickActive || rx != lastSentRx || ry != lastSentRy) {
            isStickActive = true
            lastSentRx = rx
            lastSentRy = ry
            onRightStickDelta?.invoke(rx, ry)
        }
    }

    fun resetRightStickImmediate() {
        mainHandler.removeCallbacks(centerResetRunnable)
        mainHandler.removeCallbacks(edgeHoldRunnable)
        activePointerId = MotionEvent.INVALID_POINTER_ID
        isDragging = false
        isEdgeHolding = false
        isResizingCorner = false
        isMovingPad = false
        lastSwipeDirX = 0f
        lastSwipeDirY = 0f
        lastMoveTimeMs = 0L
        smoothDx = 0f
        smoothDy = 0f
        hasSmoothSample = false
        if (isStickActive) {
            isStickActive = false
            lastSentRx = 0
            lastSentRy = 0
            onRightStickDelta?.invoke(0, 0)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateSystemGestureExclusion(w, h)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) {
            updateSystemGestureExclusion(right - left, bottom - top)
        }
    }

    private fun updateSystemGestureExclusion(w: Int, h: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || w <= 0 || h <= 0) return
        try {
            val maxBandH = ControlUtils.dpToPx(context, 196f).roundToInt().coerceAtMost(h)
            val topY = ((h - maxBandH) / 2).coerceAtLeast(0)
            val bottomY = (topY + maxBandH).coerceAtMost(h)
            systemGestureExclusionRects = listOf(Rect(0, topY, w, bottomY))
        } catch (_: Throwable) {
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        resetRightStickImmediate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!isEditMode) {
            // Completely transparent in Play Mode so nothing obscures gameplay
            return
        }

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 8f || h <= 8f) return

        val corner = ControlUtils.dpToPx(context, 14f)
        rectF.set(2f, 2f, w - 2f, h - 2f)
        canvas.drawRoundRect(rectF, corner, corner, editBgPaint)
        canvas.drawRoundRect(rectF, corner, corner, editBorderPaint)

        // Bold "R" emblem in center of flat swipe pad
        val cx = w * 0.5f
        val cy = h * 0.46f
        val baselineY = cy - ((emblemPaint.descent() + emblemPaint.ascent()) * 0.5f)
        canvas.drawText("R", cx, baselineY, emblemPaint)

        val subOffset = ControlUtils.dpToPx(context, 24f)
        canvas.drawText("R-PAD SWIPE • DRAG / RESIZE", cx, baselineY + subOffset, subLabelPaint)

        // Bottom-right corner resize handle
        val inset = ControlUtils.dpToPx(context, 6f)
        val gripBox = ControlUtils.dpToPx(context, 22f)
        canvas.drawRoundRect(
            w - gripBox - inset * 0.4f,
            h - gripBox - inset * 0.4f,
            w - inset * 0.4f,
            h - inset * 0.4f,
            ControlUtils.dpToPx(context, 5f),
            ControlUtils.dpToPx(context, 5f),
            cornerBadgeBgPaint
        )
        canvas.drawLine(w - inset - 16f, h - inset, w - inset, h - inset - 16f, cornerHandlePaint)
        canvas.drawLine(w - inset - 9f, h - inset, w - inset, h - inset - 9f, cornerHandlePaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isEditMode) {
            return handleEditTouch(event)
        }
        return handlePlayTouch(event)
    }

    private fun handleEditTouch(event: MotionEvent): Boolean {
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val px = event.x
                val py = event.y
                downRawX = event.rawX
                downRawY = event.rawY
                startWindowX = windowParams.x
                startWindowY = windowParams.y
                startWindowW = windowParams.width.coerceAtLeast(width)
                startWindowH = windowParams.height.coerceAtLeast(height)
                isDragging = false
                isResizingCorner = (px >= width - resizeHandleSizePx && py >= height - resizeHandleSizePx)
                isMovingPad = !isResizingCorner
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dxRaw = event.rawX - downRawX
                val dyRaw = event.rawY - downRawY
                if (!isDragging && hypot(dxRaw.toDouble(), dyRaw.toDouble()) >= touchSlopPx) {
                    isDragging = true
                }
                if (!isDragging) return true

                val screenW = ControlLayoutManager.getRealScreenWidth(context)
                val screenH = ControlLayoutManager.getRealScreenHeight(context)
                val minW = ControlUtils.dpToPx(context, 100f).toInt()
                val minH = ControlUtils.dpToPx(context, 90f).toInt()
                val maxW = (screenW - windowParams.x).coerceAtLeast(minW)
                val maxH = (screenH - windowParams.y).coerceAtLeast(minH)

                if (isResizingCorner) {
                    windowParams.width = (startWindowW + dxRaw.roundToInt()).coerceIn(minW, maxW)
                    windowParams.height = (startWindowH + dyRaw.roundToInt()).coerceIn(minH, maxH)
                } else if (isMovingPad) {
                    val curW = windowParams.width.coerceAtLeast(minW)
                    val curH = windowParams.height.coerceAtLeast(minH)
                    windowParams.x = (startWindowX + dxRaw.roundToInt()).coerceIn(0, (screenW - curW).coerceAtLeast(0))
                    windowParams.y = (startWindowY + dyRaw.roundToInt()).coerceIn(0, (screenH - curH).coerceAtLeast(0))
                }
                if (isAttachedToWindow) {
                    try {
                        windowManager.updateViewLayout(this, windowParams)
                    } catch (_: Throwable) {
                    }
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDragging) {
                    val screenW = ControlLayoutManager.getRealScreenWidth(context).toFloat().coerceAtLeast(1f)
                    val screenH = ControlLayoutManager.getRealScreenHeight(context).toFloat().coerceAtLeast(1f)
                    val xPct = (windowParams.x / screenW).coerceIn(0f, 0.95f)
                    val yPct = (windowParams.y / screenH).coerceIn(0f, 0.95f)
                    val wDp = (windowParams.width / density).coerceIn(100f, 800f)
                    val hDp = (windowParams.height / density).coerceIn(90f, 650f)
                    ControlLayoutManager.setRPadGeometry(context, xPct, yPct, wDp, hDp)
                    onGeometryChanged?.invoke()
                }
                isDragging = false
                isResizingCorner = false
                isMovingPad = false
                return true
            }
        }
        return true
    }

    private fun computeEdgeHoldStick(px: Float, py: Float, sens: Float): Pair<Int, Int>? {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 20f || h <= 20f) return null

        val hEdge = (w * 0.18f).coerceIn(
            ControlUtils.dpToPx(context, 18f),
            ControlUtils.dpToPx(context, 40f)
        )
        val vEdge = (h * 0.12f).coerceIn(
            ControlUtils.dpToPx(context, 12f),
            ControlUtils.dpToPx(context, 22f)
        )
        val scale = (sens / 1.0f).coerceIn(0.45f, 1.5f)
        val totalDx = abs(px - downX)
        val totalDy = abs(py - downY)

        var edgeRx = 0
        if (px >= w - hEdge && (px > downX + 10f || lastSwipeDirX > 0f)) {
            val depth = ((px - (w - hEdge)) / hEdge).coerceIn(0.25f, 1.0f)
            edgeRx = ((0.55f + 0.45f * depth) * 32767f * scale).roundToInt().coerceIn(8000, 32767)
        } else if (px <= hEdge && (px < downX - 10f || lastSwipeDirX < 0f)) {
            val depth = ((hEdge - px) / hEdge).coerceIn(0.25f, 1.0f)
            edgeRx = -((0.55f + 0.45f * depth) * 32767f * scale).roundToInt().coerceIn(8000, 32767)
        }

        // Only engage vertical edge-hold when the swipe itself is genuinely vertical,
        // so horizontal left-right turning near upper/lower screen bands never snaps UP/DOWN.
        var edgeRy = 0
        val verticalGesture = totalDy > totalDx * 1.35f &&
            abs(lastSwipeDirY) > abs(lastSwipeDirX) * 1.35f &&
            totalDy > ControlUtils.dpToPx(context, 18f)
        if (verticalGesture) {
            if (py >= h - vEdge && (py > downY + 10f || lastSwipeDirY > 0f)) {
                val depth = ((py - (h - vEdge)) / vEdge).coerceIn(0.25f, 1.0f)
                edgeRy = ((0.45f + 0.45f * depth) * 32767f * scale).roundToInt().coerceIn(7000, 32767)
            } else if (py <= vEdge && (py < downY - 10f || lastSwipeDirY < 0f)) {
                val depth = ((vEdge - py) / vEdge).coerceIn(0.25f, 1.0f)
                edgeRy = -((0.45f + 0.45f * depth) * 32767f * scale).roundToInt().coerceIn(7000, 32767)
            }
        }

        return if (edgeRx != 0 || edgeRy != 0) edgeRx to edgeRy else null
    }

    private fun handlePlayTouch(event: MotionEvent): Boolean {
        val sens = ControlLayoutManager.getRPadSensitivity(context)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                if (activePointerId == MotionEvent.INVALID_POINTER_ID
                    || event.findPointerIndex(activePointerId) < 0
                ) {
                    activePointerId = event.getPointerId(idx)
                    downX = event.getX(idx)
                    downY = event.getY(idx)
                    lastX = downX
                    lastY = downY
                    currTouchX = downX
                    currTouchY = downY
                    lastSwipeDirX = 0f
                    lastSwipeDirY = 0f
                    lastMoveTimeMs = event.eventTime
                    smoothDx = 0f
                    smoothDy = 0f
                    hasSmoothSample = false
                    isDragging = false
                    isEdgeHolding = false
                    mainHandler.removeCallbacks(centerResetRunnable)
                    mainHandler.removeCallbacks(edgeHoldRunnable)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                var idx = if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                    event.findPointerIndex(activePointerId)
                } else {
                    -1
                }
                if (idx < 0) {
                    if (event.pointerCount > 0) {
                        activePointerId = event.getPointerId(0)
                        downX = event.getX(0)
                        downY = event.getY(0)
                        lastX = downX
                        lastY = downY
                        currTouchX = downX
                        currTouchY = downY
                        lastMoveTimeMs = event.eventTime
                        smoothDx = 0f
                        smoothDy = 0f
                        hasSmoothSample = false
                        isDragging = false
                        isEdgeHolding = false
                    }
                    return true
                }

                val currX = event.getX(idx)
                val currY = event.getY(idx)
                currTouchX = currX
                currTouchY = currY

                if (!isDragging) {
                    if (hypot((currX - downX).toDouble(), (currY - downY).toDouble()) < touchSlopPx) {
                        return true
                    }
                    isDragging = true
                    lastX = currX
                    lastY = currY
                    lastMoveTimeMs = event.eventTime
                    return true
                }

                val rawDx = currX - lastX
                val rawDy = currY - lastY
                lastX = currX
                lastY = currY

                val dtMs = if (lastMoveTimeMs > 0L) {
                    (event.eventTime - lastMoveTimeMs).toFloat().coerceIn(4f, 45f)
                } else {
                    16.67f
                }
                lastMoveTimeMs = event.eventTime
                val dtScale = (16.67f / dtMs).coerceIn(0.45f, 2.2f)
                val normDx = rawDx * dtScale
                val normDy = rawDy * dtScale

                val recentHoriz = abs(lastSwipeDirX) > abs(lastSwipeDirY) * 1.6f
                val (cleanDx, cleanDy) = suppressHorizontalSwipeWobble(normDx, normDy, recentHoriz)

                if (abs(cleanDx) > 0.25f) lastSwipeDirX = cleanDx
                if (abs(cleanDy) > 0.25f) lastSwipeDirY = cleanDy

                val filtDx = if (hasSmoothSample) smoothDx * 0.22f + cleanDx * 0.78f else cleanDx
                val filtDy = if (hasSmoothSample) smoothDy * 0.22f + cleanDy * 0.78f else cleanDy
                smoothDx = filtDx
                smoothDy = filtDy
                hasSmoothSample = true

                val edgeStick = computeEdgeHoldStick(currX, currY, sens)
                if (filtDx != 0f || filtDy != 0f) {
                    val rawMapped = mapDeltaToRightStick16(filtDx, filtDy, sens)
                    val boosted = applyDeadzoneFloor(rawMapped.first, rawMapped.second)
                    val finalRx: Int
                    val finalRy: Int
                    if (edgeStick != null) {
                        isEdgeHolding = true
                        finalRx = if (abs(edgeStick.first) > abs(boosted.first) && (edgeStick.first >= 0) == (boosted.first >= 0 || boosted.first == 0)) {
                            edgeStick.first
                        } else {
                            boosted.first
                        }
                        finalRy = if (abs(edgeStick.second) > abs(boosted.second) && (edgeStick.second >= 0) == (boosted.second >= 0 || boosted.second == 0)) {
                            edgeStick.second
                        } else {
                            boosted.second
                        }
                        mainHandler.removeCallbacks(centerResetRunnable)
                        mainHandler.removeCallbacks(edgeHoldRunnable)
                        mainHandler.postDelayed(edgeHoldRunnable, EDGE_HOLD_TICK_MS)
                    } else {
                        isEdgeHolding = false
                        mainHandler.removeCallbacks(edgeHoldRunnable)
                        finalRx = boosted.first
                        finalRy = boosted.second
                        mainHandler.removeCallbacks(centerResetRunnable)
                        mainHandler.postDelayed(centerResetRunnable, CENTER_RESET_DELAY_MS)
                    }
                    if (finalRx != 0 || finalRy != 0 || isStickActive) {
                        dispatchStickIfChanged(finalRx, finalRy)
                    }
                } else if (edgeStick != null) {
                    isEdgeHolding = true
                    mainHandler.removeCallbacks(centerResetRunnable)
                    mainHandler.removeCallbacks(edgeHoldRunnable)
                    dispatchStickIfChanged(edgeStick.first, edgeStick.second)
                    mainHandler.postDelayed(edgeHoldRunnable, EDGE_HOLD_TICK_MS)
                } else if (isEdgeHolding) {
                    isEdgeHolding = false
                    mainHandler.removeCallbacks(edgeHoldRunnable)
                    if (isStickActive) {
                        mainHandler.removeCallbacks(centerResetRunnable)
                        mainHandler.postDelayed(centerResetRunnable, CENTER_RESET_DELAY_MS)
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                if (event.getPointerId(idx) == activePointerId) {
                    var replacementIdx = -1
                    for (i in 0 until event.pointerCount) {
                        if (i != idx) {
                            replacementIdx = i
                            break
                        }
                    }
                    if (replacementIdx >= 0) {
                        mainHandler.removeCallbacks(edgeHoldRunnable)
                        mainHandler.removeCallbacks(centerResetRunnable)
                        isEdgeHolding = false
                        if (isStickActive) {
                            isStickActive = false
                            onRightStickDelta?.invoke(0, 0)
                        }
                        activePointerId = event.getPointerId(replacementIdx)
                        downX = event.getX(replacementIdx)
                        downY = event.getY(replacementIdx)
                        lastX = downX
                        lastY = downY
                        currTouchX = downX
                        currTouchY = downY
                        lastMoveTimeMs = event.eventTime
                        smoothDx = 0f
                        smoothDy = 0f
                        hasSmoothSample = false
                        isDragging = false
                    } else {
                        resetRightStickImmediate()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                resetRightStickImmediate()
                return true
            }
        }
        return true
    }

    companion object {
        private const val RIGHT_STICK_DELTA_SCALE = 1800f
        const val CENTER_RESET_DELAY_MS = 48L
        const val EDGE_HOLD_TICK_MS = 16L
        const val DEFAULT_GAMEPAD_DEADZONE_FLOOR = 4600

        /**
         * Eliminates accidental ±1px vertical thumb arc wobble during horizontal left-right turning,
         * preventing deadzone floor projection from jerking the camera UP then DOWN.
         */
        @JvmStatic
        fun suppressHorizontalSwipeWobble(
            dx: Float,
            dy: Float,
            recentHorizontal: Boolean = false
        ): Pair<Float, Float> {
            val adx = abs(dx)
            val ady = abs(dy)
            if (adx >= 0.35f && ady < 1.50f && adx >= ady * 2.2f) {
                return dx to 0f
            }
            if (recentHorizontal && adx < 0.80f && ady < 1.35f) {
                return dx to 0f
            }
            return dx to dy
        }

        /**
         * Maps relative finger displacement (dx, dy) in pixels scaled by rPadSensitivity
         * onto Linux signed 16-bit gamepad axis range [-32768, 32767].
         */
        @JvmStatic
        fun mapDeltaToRightStick16(dx: Float, dy: Float, sensitivity: Float): Pair<Int, Int> {
            val rx = (dx * sensitivity * RIGHT_STICK_DELTA_SCALE).roundToInt().coerceIn(-32768, 32767)
            val ry = (dy * sensitivity * RIGHT_STICK_DELTA_SCALE).roundToInt().coerceIn(-32768, 32767)
            return rx to ry
        }

        /**
         * Radially lifts intentional right-stick vectors past controller deadzones (~12-15%)
         * while rejecting sub-threshold micro-tremor and tiny cross-axis Y wobble.
         */
        @JvmStatic
        fun applyDeadzoneFloor(
            rx: Int,
            ry: Int,
            minFloor: Int = DEFAULT_GAMEPAD_DEADZONE_FLOOR
        ): Pair<Int, Int> {
            if (rx == 0 && ry == 0) return 0 to 0
            // Suppress sub-0.2px micro-tremor so turning stops cleanly without UP/DOWN snap
            if (abs(rx) < 350 && abs(ry) < 350) return 0 to 0

            // Zero tiny accidental cross-axis wobble when one axis is strongly dominant
            val cleanRy = if (abs(rx) >= abs(ry) * 4 && abs(ry) <= 1200) 0 else ry
            val cleanRx = if (abs(ry) >= abs(rx) * 4 && abs(rx) <= 1200) 0 else rx
            if (cleanRx == 0 && cleanRy == 0) return 0 to 0

            val floor = minFloor.coerceIn(0, 12000)
            if (floor == 0) {
                return cleanRx.coerceIn(-32768, 32767) to cleanRy.coerceIn(-32768, 32767)
            }
            val mag = hypot(cleanRx.toDouble(), cleanRy.toDouble())
            if (mag < 1.0) return 0 to 0
            val clampedMag = mag.coerceAtMost(32767.0)
            val boostedMag = floor + (clampedMag / 32767.0) * (32767.0 - floor)
            val ratio = boostedMag / mag
            val outX = (cleanRx * ratio).roundToInt().coerceIn(-32768, 32767)
            val outY = (cleanRy * ratio).roundToInt().coerceIn(-32768, 32767)
            return outX to outY
        }
    }
}
