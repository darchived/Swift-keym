package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import com.example.customcontrols.ControlLayoutManager
import com.example.input.InputBridge
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sign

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
    private var isDragging = false

    private var filteredX = 0f
    private var filteredY = 0f
    private var prevSampleDx = 0f
    private var prevSampleDy = 0f
    private var hasPrevSample = false

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private val bgPaint = Paint().apply {
        color = Color.parseColor("#881E1E1E")
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val borderPaint = Paint().apply {
        color = Color.parseColor("#66FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 3f
        isAntiAlias = true
    }

    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 28f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
    }

    private val crosshairPaint = Paint().apply {
        color = Color.parseColor("#AAFFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 2f
        isAntiAlias = true
    }

    private val touchPaint = Paint().apply {
        color = Color.parseColor("#6600E5FF")
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val rectF = RectF()

    init {
        setBackgroundColor(Color.TRANSPARENT)
        elevation = 4f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Completely invisible in Play Mode so no box or label blocks gameplay or lingers
        if (!isEditMode) return

        val w = width.toFloat()
        val h = height.toFloat()

        rectF.set(4f, 4f, w - 4f, h - 4f)
        canvas.drawRoundRect(rectF, 16f, 16f, bgPaint)
        canvas.drawRoundRect(rectF, 16f, 16f, borderPaint)

        canvas.drawText("VIRTUAL MOUSE PAD", w / 2f, 36f, textPaint)

        val cx = w / 2f
        val cy = h / 2f + 10f
        canvas.drawLine(cx - 20f, cy, cx + 20f, cy, crosshairPaint)
        canvas.drawLine(cx, cy - 20f, cx, cy + 20f, crosshairPaint)

        if (isDragging) {
            canvas.drawCircle(currentX, currentY, 28f, touchPaint)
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

                val currX = event.getX(idx)
                val currY = event.getY(idx)
                currentX = currX
                currentY = currY

                if (!isDragging) {
                    val dist = hypot((currX - downX).toDouble(), (currY - downY).toDouble())
                    if (dist < touchSlop) return true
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
                    val alpha = (1.0f - smoothing * 0.78f).coerceIn(0.15f, 1.0f)
                    filteredX = filteredX + alpha * (rawDx - filteredX)
                    filteredY = filteredY + alpha * (rawDy - filteredY)

                    val curveX = sign(filteredX) * filteredX * filteredX * 0.08f + filteredX
                    val curveY = sign(filteredY) * filteredY * filteredY * 0.08f + filteredY

                    val scaledX = curveX * sensX
                    val scaledY = curveY * sensY

                    val moveX = if (hasPrevSample) prevSampleDx * 0.35f + scaledX * 0.65f else scaledX
                    val moveY = if (hasPrevSample) prevSampleDy * 0.35f + scaledY * 0.65f else scaledY
                    prevSampleDx = scaledX
                    prevSampleDy = scaledY
                    hasPrevSample = true

                    if (abs(moveX) > 0.05f || abs(moveY) > 0.05f) {
                        val sink = onMoveDelta
                        if (sink != null) {
                            sink.invoke(moveX, moveY)
                        } else {
                            InputBridge.sendMouseMove(moveX, moveY)
                        }
                    }
                    if (isEditMode) invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                if (event.getPointerId(idx) == activePointerId || event.actionMasked != MotionEvent.ACTION_POINTER_UP) {
                    activePointerId = MotionEvent.INVALID_POINTER_ID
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
        }
        return true
    }
}
