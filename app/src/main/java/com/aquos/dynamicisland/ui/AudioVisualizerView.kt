package com.aquos.dynamicisland.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AudioVisualizerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val barCount = 6
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF30D158.toInt()
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private var phase = 0f
    private var isPlaying = false

    private val barOffsets = floatArrayOf(0.0f, 1.3f, 2.5f, 0.7f, 1.9f, 3.1f)
    private val barSpeeds = floatArrayOf(1.0f, 1.35f, 0.9f, 1.45f, 1.15f, 1.25f)

    private var animator: ValueAnimator? = null

    fun setAccentColor(color: Int) {
        paint.color = color
        invalidate()
    }

    fun setPlaying(playing: Boolean) {
        if (this.isPlaying == playing) return
        this.isPlaying = playing
        if (playing) {
            startAnim()
        } else {
            stopAnim()
            invalidate()
        }
    }

    private fun startAnim() {
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
            duration = 1100L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopAnim() {
        animator?.cancel()
        animator = null
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopAnim()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val gap = w * 0.085f
        val barWidth = (w - gap * (barCount - 1)) / barCount
        val radius = barWidth / 2f
        val minBarH = barWidth.coerceAtLeast(h * 0.18f)

        for (i in 0 until barCount) {
            val fraction = if (isPlaying) {
                val raw = abs(sin((phase * barSpeeds[i] + barOffsets[i]).toDouble())).toFloat()
                val envelope = when (i) {
                    0, 5 -> 0.72f
                    1, 4 -> 0.92f
                    else -> 1.0f
                }
                (0.22f + 0.78f * raw * envelope).coerceIn(0.18f, 1.0f)
            } else {
                0.20f
            }

            val barH = (h * fraction).coerceAtLeast(minBarH)
            val left = i * (barWidth + gap)
            val top = (h - barH) / 2f
            rect.set(left, top, left + barWidth, top + barH)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }
}
