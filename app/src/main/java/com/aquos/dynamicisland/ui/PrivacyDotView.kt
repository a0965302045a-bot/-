package com.aquos.dynamicisland.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator

class PrivacyDotView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var dotColor: Int = 0xFFFFCC00.toInt()
    private var pulseAlpha: Float = 1f
    private var pulsing: Boolean = false
    private var animator: ValueAnimator? = null

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    fun configure(color: Int, shouldPulse: Boolean) {
        dotColor = color
        if (pulsing != shouldPulse) {
            pulsing = shouldPulse
            if (shouldPulse) startPulse() else stopPulse()
        }
        invalidate()
    }

    private fun startPulse() {
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0.45f, 1.0f).apply {
            duration = 850L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                pulseAlpha = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopPulse() {
        animator?.cancel()
        animator = null
        pulseAlpha = 1f
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopPulse()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxR = minOf(width, height) / 2f
        if (maxR <= 0f) return

        haloPaint.color = dotColor
        haloPaint.alpha = (85 * pulseAlpha).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, maxR, haloPaint)

        corePaint.color = dotColor
        corePaint.alpha = (255 * (0.75f + 0.25f * pulseAlpha)).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, maxR * 0.64f, corePaint)
    }
}
