package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.example.customcontrols.ControlLayoutManager
import com.example.customcontrols.utils.ControlUtils
import com.example.vision.AiVisionTerminalBus
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 3-Step Interactive Screen Calibration Overlay Wizard:
 * Guides users through:
 *  Step 1: Center crosshair reticle tap & fine nudge offset.
 *  Step 2: Display scale & aspect-ratio mapping (1:1 native vs 20:9 -> 16:9 letterbox stream).
 *  Step 3: Live interactive verification pad & save calibration.
 */
class ScreenCalibrationWizardView(
    private val context: Context,
    private val windowManager: WindowManager,
    private val onDismissCallback: ((saved: Boolean) -> Unit)? = null
) {
    private var rootWrapper: FrameLayout? = null
    private var currentStep = 1 // 1, 2, or 3

    private var scaleX: Float = ControlLayoutManager.getCalibrationScaleX(context)
    private var scaleY: Float = ControlLayoutManager.getCalibrationScaleY(context)
    private var offsetX: Float = ControlLayoutManager.getCalibrationOffsetX(context)
    private var offsetY: Float = ControlLayoutManager.getCalibrationOffsetY(context)

    val isShowing: Boolean
        get() = rootWrapper?.isAttachedToWindow == true

    fun show() {
        if (isShowing) return
        currentStep = 1
        scaleX = ControlLayoutManager.getCalibrationScaleX(context)
        scaleY = ControlLayoutManager.getCalibrationScaleY(context)
        offsetX = ControlLayoutManager.getCalibrationOffsetX(context)
        offsetY = ControlLayoutManager.getCalibrationOffsetY(context)

        val screenW = ControlUtils.getScreenWidth(context)
        val screenH = ControlUtils.getScreenHeight(context)

        val wrapper = FrameLayout(context).apply {
            setBackgroundColor(0x99000000.toInt()) // Semi-transparent scrim
        }

        val params = WindowManager.LayoutParams(
            screenW,
            screenH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        rootWrapper = wrapper
        rebuildStepContent(wrapper)

        try {
            windowManager.addView(wrapper, params)
            AiVisionTerminalBus.appendLog("CALIBRATION: 3-Step Calibration Wizard opened.")
        } catch (t: Throwable) {
            rootWrapper = null
            Toast.makeText(context, "Cannot open calibration: ${t.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun dismiss(saved: Boolean = false) {
        val wrapper = rootWrapper
        rootWrapper = null
        if (wrapper != null && wrapper.isAttachedToWindow) {
            try {
                windowManager.removeViewImmediate(wrapper)
            } catch (_: Throwable) {
            }
        }
        onDismissCallback?.invoke(saved)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun rebuildStepContent(wrapper: FrameLayout) {
        wrapper.removeAllViews()

        val screenW = ControlUtils.getScreenWidth(context).toFloat()
        val screenH = ControlUtils.getScreenHeight(context).toFloat()
        val centerX = screenW * 0.5f
        val centerY = screenH * 0.5f

        // Interactive visual canvas overlay
        val visualOverlay = object : View(context) {
            private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xAAFFFFFF.toInt()
                strokeWidth = 2f
                style = Paint.Style.STROKE
            }
            private val reticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF69F0AE.toInt()
                strokeWidth = 3f
                style = Paint.Style.STROKE
            }
            private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF69F0AE.toInt()
                style = Paint.Style.FILL
            }
            private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = ControlUtils.dpToPx(context, 12f)
                typeface = Typeface.MONOSPACE
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val calCx = centerX + offsetX
                val calCy = centerY + offsetY

                // Center crosshair guides
                canvas.drawLine(calCx - 40f, calCy, calCx + 40f, calCy, reticlePaint)
                canvas.drawLine(calCx, calCy - 40f, calCx, calCy + 40f, reticlePaint)
                canvas.drawCircle(calCx, calCy, 18f, reticlePaint)
                canvas.drawCircle(calCx, calCy, 3.5f, centerDotPaint)

                if (currentStep == 1) {
                    canvas.drawText("Target Crosshair: (${offsetX.roundToInt()}px, ${offsetY.roundToInt()}px)", calCx - 90f, calCy - 50f, textPaint)
                } else if (currentStep == 2) {
                    // Draw simulated FOV bounding ellipse scaled by scaleX, scaleY
                    val fovR = ControlLayoutManager.getAiFovRadiusPx(context)
                    val rx = fovR * scaleX
                    val ry = fovR * scaleY
                    canvas.drawCircle(calCx, calCy, rx, linePaint)
                    canvas.drawText("Scaled FOV: ${rx.roundToInt()}x${ry.roundToInt()}px (Scale: ${String.format(Locale.US, "%.2fx, %.2fx", scaleX, scaleY)})", calCx - 110f, calCy - 50f, textPaint)
                }
            }
        }
        wrapper.addView(
            visualOverlay,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        // Card container at top or bottom depending on step
        val cardWidth = ControlUtils.dpToPx(context, 340f).toInt().coerceAtMost((screenW * 0.92f).toInt())
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(0xEE1A1A1A.toInt())
                cornerRadius = ControlUtils.dpToPx(context, 14f)
                setStroke(2, 0xFF444444.toInt())
            }
            val p = ControlUtils.dpToPx(context, 16f).toInt()
            setPadding(p, p, p, p)
        }

        val cardParams = FrameLayout.LayoutParams(
            cardWidth,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = if (currentStep == 1) (Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) else (Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            bottomMargin = ControlUtils.dpToPx(context, 24f).toInt()
            topMargin = ControlUtils.dpToPx(context, 24f).toInt()
        }
        wrapper.addView(card, cardParams)

        when (currentStep) {
            1 -> buildStep1(card, visualOverlay, wrapper)
            2 -> buildStep2(card, visualOverlay, wrapper)
            3 -> buildStep3(card, visualOverlay, wrapper)
        }
    }

    // Step 1: Reticle & Offset Alignment
    private fun buildStep1(card: LinearLayout, visualOverlay: View, wrapper: FrameLayout) {
        val titleTv = TextView(context).apply {
            text = "STEP 1 of 3: Center Crosshair Alignment"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
        }
        val descTv = TextView(context).apply {
            text = "Tap on the screen where your game crosshair is located, or use the nudge buttons below."
            setTextColor(0xFFB0B0B0.toInt())
            textSize = 11.5f
            setPadding(0, 4, 0, 10)
        }
        val offsetTv = TextView(context).apply {
            text = "Offset: X = ${offsetX.roundToInt()} px, Y = ${offsetY.roundToInt()} px"
            setTextColor(0xFF69F0AE.toInt())
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(0, 0, 0, 10)
        }

        // Tap listener on wrapper backdrop to reposition reticle
        wrapper.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                val screenW = ControlUtils.getScreenWidth(context).toFloat()
                val screenH = ControlUtils.getScreenHeight(context).toFloat()
                offsetX = (event.x - screenW * 0.5f).coerceIn(-180f, 180f)
                offsetY = (event.y - screenH * 0.5f).coerceIn(-180f, 180f)
                offsetTv.text = "Offset: X = ${offsetX.roundToInt()} px, Y = ${offsetY.roundToInt()} px"
                visualOverlay.invalidate()
            }
            true
        }

        // Nudge Buttons Row
        val nudgeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 10)
        }
        val btnLeft = createPillBtn("◀ Left") {
            offsetX = (offsetX - 2f).coerceIn(-180f, 180f)
            offsetTv.text = "Offset: X = ${offsetX.roundToInt()} px, Y = ${offsetY.roundToInt()} px"
            visualOverlay.invalidate()
        }
        val btnRight = createPillBtn("Right ▶") {
            offsetX = (offsetX + 2f).coerceIn(-180f, 180f)
            offsetTv.text = "Offset: X = ${offsetX.roundToInt()} px, Y = ${offsetY.roundToInt()} px"
            visualOverlay.invalidate()
        }
        val btnUp = createPillBtn("▲ Up") {
            offsetY = (offsetY - 2f).coerceIn(-180f, 180f)
            offsetTv.text = "Offset: X = ${offsetX.roundToInt()} px, Y = ${offsetY.roundToInt()} px"
            visualOverlay.invalidate()
        }
        val btnDown = createPillBtn("▼ Down") {
            offsetY = (offsetY + 2f).coerceIn(-180f, 180f)
            offsetTv.text = "Offset: X = ${offsetX.roundToInt()} px, Y = ${offsetY.roundToInt()} px"
            visualOverlay.invalidate()
        }
        val btnReset = createPillBtn("Center") {
            offsetX = 0f
            offsetY = 0f
            offsetTv.text = "Offset: X = 0 px, Y = 0 px"
            visualOverlay.invalidate()
        }
        nudgeRow.addView(btnLeft)
        nudgeRow.addView(btnRight)
        nudgeRow.addView(btnUp)
        nudgeRow.addView(btnDown)
        nudgeRow.addView(btnReset)

        // Navigation Row
        val navRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, 8, 0, 0)
        }
        val cancelBtn = createPillBtn("Cancel") { dismiss(false) }
        val nextBtn = createAccentBtn("Next: Scale >") {
            currentStep = 2
            rebuildStepContent(wrapper)
        }
        navRow.addView(cancelBtn)
        navRow.addView(nextBtn)

        card.addView(titleTv)
        card.addView(descTv)
        card.addView(offsetTv)
        card.addView(nudgeRow)
        card.addView(navRow)
    }

    // Step 2: Scale & Aspect Ratio
    private fun buildStep2(card: LinearLayout, visualOverlay: View, wrapper: FrameLayout) {
        wrapper.setOnTouchListener(null) // clear backdrop tap for step 2

        val titleTv = TextView(context).apply {
            text = "STEP 2 of 3: Screen Scale & Aspect Mapping"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
        }
        val descTv = TextView(context).apply {
            text = "Maps touch input to virtual game space across phone aspect ratios (e.g. 20:9 display with letterboxed 16:9 GeForce NOW stream)."
            setTextColor(0xFFB0B0B0.toInt())
            textSize = 11.5f
            setPadding(0, 4, 0, 10)
        }

        // Quick Preset Chips
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 2, 0, 8)
        }
        val btn1x = createPillBtn("1:1 Native") {
            scaleX = 1.00f
            scaleY = 1.00f
            rebuildStepContent(wrapper)
        }
        val btnGfn = createPillBtn("20:9 GFN Stream (1.20x)") {
            scaleX = 1.20f
            scaleY = 1.20f
            rebuildStepContent(wrapper)
        }
        val btnLetterbox = createPillBtn("Letterbox (0.88x)") {
            scaleX = 0.88f
            scaleY = 0.88f
            rebuildStepContent(wrapper)
        }
        presetRow.addView(btn1x)
        presetRow.addView(btnGfn)
        presetRow.addView(btnLetterbox)

        // Scale X Slider
        val scaleXTv = TextView(context).apply {
            text = "Scale X: ${String.format(Locale.US, "%.2f x", scaleX)}"
            setTextColor(0xFFE0E0E0.toInt())
            textSize = 12f
        }
        val seekX = SeekBar(context).apply {
            max = 150 // 0.50f to 2.00f
            progress = ((scaleX - 0.50f) * 100f).roundToInt().coerceIn(0, 150)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    scaleX = 0.50f + progress / 100f
                    scaleXTv.text = "Scale X: ${String.format(Locale.US, "%.2f x", scaleX)}"
                    visualOverlay.invalidate()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }

        // Scale Y Slider
        val scaleYTv = TextView(context).apply {
            text = "Scale Y: ${String.format(Locale.US, "%.2f x", scaleY)}"
            setTextColor(0xFFE0E0E0.toInt())
            textSize = 12f
            setPadding(0, 4, 0, 0)
        }
        val seekY = SeekBar(context).apply {
            max = 150
            progress = ((scaleY - 0.50f) * 100f).roundToInt().coerceIn(0, 150)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    scaleY = 0.50f + progress / 100f
                    scaleYTv.text = "Scale Y: ${String.format(Locale.US, "%.2f x", scaleY)}"
                    visualOverlay.invalidate()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }

        // Navigation Row
        val navRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, 10, 0, 0)
        }
        val backBtn = createPillBtn("< Back") {
            currentStep = 1
            rebuildStepContent(wrapper)
        }
        val nextBtn = createAccentBtn("Next: Test & Save >") {
            currentStep = 3
            rebuildStepContent(wrapper)
        }
        navRow.addView(backBtn)
        navRow.addView(nextBtn)

        card.addView(titleTv)
        card.addView(descTv)
        card.addView(presetRow)
        card.addView(scaleXTv)
        card.addView(seekX)
        card.addView(scaleYTv)
        card.addView(seekY)
        card.addView(navRow)
    }

    // Step 3: Verification & Save
    @SuppressLint("ClickableViewAccessibility")
    private fun buildStep3(card: LinearLayout, visualOverlay: View, wrapper: FrameLayout) {
        val titleTv = TextView(context).apply {
            text = "STEP 3 of 3: Verification & Save"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
        }
        val summaryTv = TextView(context).apply {
            text = "Calibration Parameters:\n • Scale: ${String.format(Locale.US, "%.2fx, %.2fx", scaleX, scaleY)}\n • Center Offset: (${offsetX.roundToInt()}px, ${offsetY.roundToInt()}px)"
            setTextColor(0xFF69F0AE.toInt())
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(0, 6, 0, 8)
        }

        val testPromptTv = TextView(context).apply {
            text = "Test Touchpad (Drag finger below to verify calibrated steer deltas):"
            setTextColor(0xFFD0D0D0.toInt())
            textSize = 11.5f
            setPadding(0, 0, 0, 4)
        }

        val testPadResultTv = TextView(context).apply {
            text = "Delta: (0, 0) px • Calibrated: (0, 0) px"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 11f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 4)
        }

        // Interactive Test Touchpad
        val testPad = object : FrameLayout(context) {
            private var lastX = 0f
            private var lastY = 0f
            private var isSwiping = false

            init {
                background = GradientDrawable().apply {
                    setColor(0xFF222222.toInt())
                    setStroke(1, 0xFF69F0AE.toInt())
                    cornerRadius = ControlUtils.dpToPx(context, 8f)
                }
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        lastX = event.x
                        lastY = event.y
                        isSwiping = true
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (isSwiping) {
                            val rawDx = event.x - lastX
                            val rawDy = event.y - lastY
                            lastX = event.x
                            lastY = event.y
                            val calDx = rawDx * scaleX + offsetX * 0.05f
                            val calDy = rawDy * scaleY + offsetY * 0.05f
                            testPadResultTv.text = "Raw: (${rawDx.roundToInt()}, ${rawDy.roundToInt()}) -> Calibrated: (${calDx.roundToInt()}, ${calDy.roundToInt()})"
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        isSwiping = false
                        return true
                    }
                }
                return super.onTouchEvent(event)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ControlUtils.dpToPx(context, 75f).toInt()
            ).apply {
                bottomMargin = ControlUtils.dpToPx(context, 8f).toInt()
            }
            val hintTv = TextView(context).apply {
                text = "Swipe here to test"
                setTextColor(0x88FFFFFF.toInt())
                textSize = 11f
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            }
            addView(hintTv)
        }

        // Action Buttons Row
        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, 8, 0, 0)
        }
        val backBtn = createPillBtn("< Back") {
            currentStep = 2
            rebuildStepContent(wrapper)
        }
        val resetBtn = createPillBtn("Reset Default") {
            ControlLayoutManager.resetScreenCalibration(context)
            scaleX = 1.0f
            scaleY = 1.0f
            offsetX = 0f
            offsetY = 0f
            Toast.makeText(context, "Screen Calibration reset to default 1.0x", Toast.LENGTH_SHORT).show()
            dismiss(true)
        }
        val saveBtn = createAccentBtn("✓ Save Calibration") {
            ControlLayoutManager.saveScreenCalibration(context, scaleX, scaleY, offsetX, offsetY)
            AiVisionTerminalBus.appendLog(
                String.format(
                    Locale.US,
                    "CALIBRATION: Saved (Scale=%.2fx,%.2fx, Off=%+d,%+d px)",
                    scaleX,
                    scaleY,
                    offsetX.roundToInt(),
                    offsetY.roundToInt()
                )
            )
            Toast.makeText(context, "Calibration saved successfully!", Toast.LENGTH_SHORT).show()
            dismiss(true)
        }
        actionRow.addView(backBtn)
        actionRow.addView(resetBtn)
        actionRow.addView(saveBtn)

        card.addView(titleTv)
        card.addView(summaryTv)
        card.addView(testPromptTv)
        card.addView(testPad)
        card.addView(testPadResultTv)
        card.addView(actionRow)
    }

    private fun createPillBtn(label: String, onClick: () -> Unit): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 11f
            setTextColor(0xFFE0E0E0.toInt())
            background = GradientDrawable().apply {
                setColor(0xFF333333.toInt())
                cornerRadius = ControlUtils.dpToPx(context, 6f)
                setStroke(1, 0xFF555555.toInt())
            }
            minWidth = 0
            minHeight = 0
            setPadding(
                ControlUtils.dpToPx(context, 10f).toInt(),
                ControlUtils.dpToPx(context, 6f).toInt(),
                ControlUtils.dpToPx(context, 10f).toInt(),
                ControlUtils.dpToPx(context, 6f).toInt()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                ControlUtils.dpToPx(context, 34f).toInt()
            ).apply {
                marginEnd = ControlUtils.dpToPx(context, 4f).toInt()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createAccentBtn(label: String, onClick: () -> Unit): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF000000.toInt())
            background = GradientDrawable().apply {
                setColor(0xFF69F0AE.toInt())
                cornerRadius = ControlUtils.dpToPx(context, 6f)
            }
            minWidth = 0
            minHeight = 0
            setPadding(
                ControlUtils.dpToPx(context, 12f).toInt(),
                ControlUtils.dpToPx(context, 6f).toInt(),
                ControlUtils.dpToPx(context, 12f).toInt(),
                ControlUtils.dpToPx(context, 6f).toInt()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                ControlUtils.dpToPx(context, 34f).toInt()
            ).apply {
                marginEnd = ControlUtils.dpToPx(context, 4f).toInt()
            }
            setOnClickListener { onClick() }
        }
    }
}
