package com.workbuddy.luxsoundmeter

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.max

/** 轻量实时曲线图，不依赖第三方图表库 */
class TrendChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var values: List<Float> = emptyList()
    private var lineColor = Color.BLUE

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun setData(values: List<Float>, color: Int) {
        this.values = values
        this.lineColor = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val density = resources.displayMetrics.density
        val pl = 54f * density
        val pr = 14f * density
        val pt = 12f * density
        val pb = 26f * density
        val w = width - pl - pr
        val h = height - pt - pb
        if (w <= 0f || h <= 0f) return

        gridPaint.color = ContextCompat.getColor(context, R.color.chart_grid)
        textPaint.color = ContextCompat.getColor(context, R.color.on_surface_variant)
        textPaint.textSize = 11f * density

        for (i in 0..2) {
            val y = pt + h * i / 2f
            canvas.drawLine(pl, y, pl + w, y, gridPaint)
        }

        if (values.isEmpty()) {
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("等待数据…", width / 2f, height / 2f, textPaint)
            return
        }

        val minValue = values.minOrNull() ?: 0f
        val maxValue = max(values.maxOrNull() ?: 1f, minValue + 0.001f)
        val range = maxValue - minValue

        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(format(maxValue), pl - 8f * density, pt + 4f * density, textPaint)
        canvas.drawText(format(minValue), pl - 8f * density, pt + h + 4f * density, textPaint)

        val linePath = Path()
        val fillPath = Path()
        var lastX = pl
        var lastY = pt + h

        values.forEachIndexed { index, v ->
            val x = if (values.size == 1) pl + w / 2f
                    else pl + w * index / (values.size - 1).toFloat()
            val y = pt + h * (1f - (v - minValue) / range)
            if (index == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, pt + h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            lastX = x
            lastY = y
        }

        fillPath.lineTo(lastX, pt + h)
        fillPath.close()

        val r = Color.red(lineColor)
        val g = Color.green(lineColor)
        val b = Color.blue(lineColor)
        fillPaint.shader = LinearGradient(
            0f, pt, 0f, pt + h,
            Color.argb(70, r, g, b), Color.argb(0, r, g, b),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(fillPath, fillPaint)

        linePaint.color = lineColor
        canvas.drawPath(linePath, linePaint)

        dotPaint.color = lineColor
        canvas.drawCircle(lastX, lastY, 5f * density, dotPaint)
    }

    private fun format(value: Float): String =
        if (value >= 100f) String.format(Locale.getDefault(), "%.0f", value)
        else String.format(Locale.getDefault(), "%.1f", value)
}
