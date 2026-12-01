package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.example.customcontrols.ControlLayoutManager
import com.example.customcontrols.utils.ControlUtils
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
    private var downRawX = 0f
    private var downRawY = 0f
    private var startWindowX = 0
    private var startWindowY = 0
    private var startWindowW = 0
    private var startWindowH = 0
    private var isDragging = false
    private var isResizingCorner = false
    private var isMovingPad = false

    private val touchSlopPx = 3f
    private val resizeHandleSizePx = ControlUtils.dpToPx(context, 30f)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isStickActive = false

    private val centerResetRunnable = Runnable {
        if (isStickActive) {
            isStickActive = false
            onRightStickDelta?.invoke(0, 0)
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

    fun resetRightStickImmediate() {
        mainHandler.removeCallbacks(centerResetRunnable)
        activePointerId = MotionEvent.INVALID_POINTER_ID
        isDragging = false
        isResizingCorner = false
        isMovingPad = false
        if (isStickActive) {
            isStickActive = false
            onRightStickDelta?.invoke(0, 0)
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
                    isDragging = false
                    mainHandler.removeCallbacks(centerResetRunnable)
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

                val currX = event.getX(idx)
                val currY = event.getY(idx)

                if (!isDragging) {
                    if (hypot((currX - downX).toDouble(), (currY - downY).toDouble()) < touchSlopPx) {
                        return true
                    }
                    isDragging = true
                    lastX = currX
                    lastY = currY
                    return true
                }

                val dx = currX - lastX
                val dy = currY - lastY
                lastX = currX
                lastY = currY

                if (dx != 0f || dy != 0f) {
                    val (rx, ry) = mapDeltaToRightStick16(dx, dy, sens)
                    isStickActive = true
                    onRightStickDelta?.invoke(rx, ry)
                    mainHandler.removeCallbacks(centerResetRunnable)
                    mainHandler.postDelayed(centerResetRunnable, 16L)
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                if (event.getPointerId(idx) == activePointerId) {
                    resetRightStickImmediate()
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
    }
}
