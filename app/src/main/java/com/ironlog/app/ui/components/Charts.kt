package com.ironlog.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ironlog.app.ui.theme.Motion

data class ChartPoint(val x: Long, val y: Double, val label: String = "")

/**
 * Line chart of values over time. Points are spaced evenly (one per session), which reads better
 * than true time spacing when training is irregular.
 */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    formatY: (Double) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
) {
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val drawn = rememberDrawIn(points)
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        if (points.isEmpty()) return@Canvas
        val minY = points.minOf { it.y }
        val maxY = points.maxOf { it.y }
        val span = (maxY - minY).takeIf { it > 1e-9 } ?: (maxY.coerceAtLeast(1.0) * 0.1)
        val top = maxY + span * 0.1
        val bottom = (minY - span * 0.1).coerceAtLeast(0.0)

        val maxLabel = measurer.measure(formatY(maxY), labelStyle)
        val minLabel = measurer.measure(formatY(minY), labelStyle)
        val leftPad = maxOf(maxLabel.size.width, minLabel.size.width) + 8.dp.toPx()
        val bottomPad = 20.dp.toPx()
        val chartW = size.width - leftPad - 8.dp.toPx()
        val chartH = size.height - bottomPad - 8.dp.toPx()
        val y0 = 8.dp.toPx()

        fun px(i: Int) = leftPad + if (points.size == 1) chartW / 2 else chartW * i / (points.size - 1)
        fun py(v: Double) = y0 + (chartH * (1 - (v - bottom) / (top - bottom))).toFloat()

        // Guide lines at max and min.
        listOf(maxY to maxLabel, minY to minLabel).forEach { (v, label) ->
            val y = py(v)
            drawLine(grid, Offset(leftPad, y), Offset(leftPad + chartW, y), strokeWidth = 1.dp.toPx())
            drawText(label, topLeft = Offset(0f, y - label.size.height / 2f))
        }

        val path = Path()
        points.forEachIndexed { i, p -> if (i == 0) path.moveTo(px(i), py(p.y)) else path.lineTo(px(i), py(p.y)) }
        // The line draws in from the left.
        val dot = 3.5.dp.toPx()
        clipRect(right = leftPad - dot + (chartW + 2 * dot) * drawn) {
            if (points.size > 1) {
                val fill = Path().apply {
                    addPath(path)
                    lineTo(px(points.lastIndex), y0 + chartH)
                    lineTo(px(0), y0 + chartH)
                    close()
                }
                drawPath(fill, Brush.verticalGradient(listOf(line.copy(alpha = 0.25f), line.copy(alpha = 0f)), startY = y0, endY = y0 + chartH))
                drawPath(path, line, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            points.forEachIndexed { i, p -> drawCircle(line, radius = dot, center = Offset(px(i), py(p.y))) }
        }

        // First and last date under the chart.
        val first = measurer.measure(points.first().label, labelStyle)
        drawText(first, topLeft = Offset(px(0) - if (points.size == 1) first.size.width / 2f else 0f, y0 + chartH + 6.dp.toPx()))
        if (points.size > 1) {
            val last = measurer.measure(points.last().label, labelStyle)
            drawText(last, topLeft = Offset(px(points.lastIndex) - last.size.width, y0 + chartH + 6.dp.toPx()))
        }
    }
}

/** 0 to 1 over a short time whenever [data] changes, so a chart draws in once per data set. */
@Composable
private fun rememberDrawIn(data: Any): Float {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(data) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(Motion.CHART))
    }
    return progress.value
}

/** Vertical bars with a label under each; the last bar (current period) is full colour. */
@Composable
fun BarChart(
    values: List<Double>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    height: Dp = 140.dp,
    formatTop: (Double) -> String = { it.toInt().toString() },
) {
    val bar = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val drawn = rememberDrawIn(values)
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        if (values.isEmpty()) return@Canvas
        val max = values.max().takeIf { it > 0 } ?: 1.0
        val bottomPad = 18.dp.toPx()
        val topPad = 16.dp.toPx()
        val slot = size.width / values.size
        val barW = slot * 0.6f
        val chartH = size.height - bottomPad - topPad
        values.forEachIndexed { i, v ->
            // Bars grow from the baseline.
            val h = (chartH * (v / max)).toFloat().coerceAtLeast(if (v > 0) 3.dp.toPx() else 0f) * drawn
            val x = slot * i + (slot - barW) / 2
            drawRoundRect(
                color = if (i == values.lastIndex) bar else dim,
                topLeft = Offset(x, topPad + chartH - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
            if (v > 0) {
                val t = measurer.measure(formatTop(v), labelStyle)
                drawText(t, topLeft = Offset(x + barW / 2 - t.size.width / 2, topPad + chartH - h - t.size.height))
            }
            labels.getOrNull(i)?.takeIf { it.isNotEmpty() }?.let {
                val t = measurer.measure(it, labelStyle)
                drawText(t, topLeft = Offset(x + barW / 2 - t.size.width / 2, size.height - t.size.height))
            }
        }
    }
}

/** A tiny line of the last values, for list rows. Needs at least two values to draw. */
@Composable
fun Sparkline(values: List<Double>, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val min = values.min()
        val max = values.max()
        val span = (max - min).takeIf { it > 1e-9 } ?: 1.0
        val stroke = 2.dp.toPx()
        val h = size.height - stroke
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = stroke / 2 + (h * (1 - (v - min) / span)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, line, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
