package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import com.example.customcontrols.ControlLayoutManager
import com.example.customcontrols.utils.ControlUtils

@SuppressLint("ViewConstructor")
class FovCircleOverlayView(context: Context) : View(context) {

    // Outer dark shadow outline so the white circle is 100% visible against any game background
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAA000000.toInt()
        style = Paint.Style.STROKE
        strokeWidth = ControlUtils.dpToPx(context, 3.5f)
    }

    // High-contrast solid white FOV ring
    private val fovPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = ControlUtils.dpToPx(context, 2f)
    }

    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xEEFFFFFF.toInt()
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h / 2f
        val radiusPx = ControlLayoutManager.getAiFovRadiusPx(context)

        // Draw shadow first, then crisp white FOV circle
        canvas.drawCircle(cx, cy, radiusPx, shadowPaint)
        canvas.drawCircle(cx, cy, radiusPx, fovPaint)
        canvas.drawCircle(cx, cy, 3.5f, centerDotPaint)
    }
}
