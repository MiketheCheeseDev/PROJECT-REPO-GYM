package com.ironlog.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/**
 * A small line chart of [values] in [color] on a transparent bitmap, oldest on the left, with a dot
 * on the newest value. Equal values draw a flat line through the middle; one value draws the dot.
 * The line is [strokePx] wide; by default a part of the height.
 */
fun renderSparkline(values: List<Double>, widthPx: Int, heightPx: Int, color: Int, strokePx: Float? = null): Bitmap {
    val bitmap = Bitmap.createBitmap(widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    if (values.isEmpty()) return bitmap
    val w = bitmap.width.toFloat()
    val h = bitmap.height.toFloat()
    val stroke = strokePx ?: maxOf(MinStrokePx, h / StrokeParts)
    val dot = stroke * DotScale
    val pad = dot
    val canvas = Canvas(bitmap)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    if (values.size == 1) {
        canvas.drawCircle(w / 2, h / 2, dot, fill)
        return bitmap
    }
    val low = values.min()
    val span = values.max() - low
    fun x(i: Int) = pad + i * (w - 2 * pad) / (values.size - 1)
    fun y(v: Double) = if (span < 1e-9) h / 2 else (h - pad) - ((v - low) / span).toFloat() * (h - 2 * pad)
    val path = Path().apply {
        moveTo(x(0), y(values[0]))
        for (i in 1 until values.size) lineTo(x(i), y(values[i]))
    }
    canvas.drawPath(path, line)
    canvas.drawCircle(x(values.lastIndex), y(values.last()), dot, fill)
    return bitmap
}

private const val MinStrokePx = 2f

/** The line is this part of the height thick. */
private const val StrokeParts = 16f

/** The newest value's dot, as a radius in line widths. */
private const val DotScale = 1.6f
