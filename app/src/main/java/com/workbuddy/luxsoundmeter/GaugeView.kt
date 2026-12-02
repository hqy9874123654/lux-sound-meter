package com.workbuddy.luxsoundmeter

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** 圆形仪表盘：底部留开口的 270 度弧线，中间数值由布局中的 TextView 叠加显示 */
class GaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private var maxValue = 100f
    private var value = 0f
    private var accentColor = Color.BLUE
    private var trackColor = Color.LTGRAY

    private val startAngle = 135f
    private val sweepAngle = 270f

    fun configure(maxValue: Float, accentColor: Int, trackColor: Int) {
        this.maxValue = maxValue.coerceAtLeast(1f)
        this.accentColor = accentColor
        this.trackColor = trackColor
        invalidate()
    }

    fun setValue(value: Float) {
        this.value = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val cx = width / 2f
        val cy = height / 2f
        val stroke = 18f
        val radius = min(cx, cy) - stroke - 12f
        if (radius <= 0f) return

        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        trackPaint.color = trackColor
        trackPaint.strokeWidth = stroke
        canvas.drawArc(oval, startAngle, sweepAngle, false, trackPaint)

        val fraction = (value / maxValue).coerceIn(0f, 1f)
        if (fraction > 0f) {
            progressPaint.color = accentColor
            progressPaint.strokeWidth = stroke
            canvas.drawArc(oval, startAngle, sweepAngle * fraction, false, progressPaint)
        }

        tickPaint.color = trackColor
        tickPaint.strokeWidth = 2f
        for (i in 0..10) {
            val radians = Math.toRadians((startAngle + sweepAngle * i / 10.0))
            val cos = cos(radians).toFloat()
            val sin = sin(radians).toFloat()
            val inner = radius - stroke - 8f
            val outer = radius - stroke - 16f
            canvas.drawLine(
                cx + cos * inner, cy + sin * inner,
                cx + cos * outer, cy + sin * outer, tickPaint
            )
        }
    }
}
