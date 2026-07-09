package com.alice.assistant.ui.main

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator

enum class OrbState { IDLE, LISTENING, SPEAKING }

class OrbAnimationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var state = OrbState.IDLE
    private var pulse = 0f

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#7C4DFF") }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#337C4DFF") }

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1200
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = LinearInterpolator()
        addUpdateListener {
            pulse = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        animator.start()
    }

    fun setState(newState: OrbState) {
        state = newState
        corePaint.color = when (state) {
            OrbState.IDLE -> Color.parseColor("#7C4DFF")
            OrbState.LISTENING -> Color.parseColor("#B388FF")
            OrbState.SPEAKING -> Color.parseColor("#4DFFB3")
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val baseRadius = minOf(width, height) / 4f
        val amplitude = if (state == OrbState.IDLE) 0.06f else 0.18f
        val radius = baseRadius * (1f + amplitude * pulse)

        canvas.drawCircle(cx, cy, radius * 1.5f, glowPaint)
        canvas.drawCircle(cx, cy, radius, corePaint)
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
