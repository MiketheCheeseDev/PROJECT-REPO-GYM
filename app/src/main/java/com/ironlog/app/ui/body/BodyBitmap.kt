package com.ironlog.app.ui.body

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.ironlog.app.data.model.MuscleGroup

/** Colours of a figure drawn outside Compose, as ARGB ints. [gap] fills the lines between parts. */
data class FigureColors(val body: Int, val untrained: Int, val accent: Int, val gap: Int)

/**
 * The body figure drawn into a bitmap of [widthPx] × [heightPx], for home screen widgets: [views]
 * side by side, centred, each muscle shaded by its [intensity] (0..1). The background stays
 * transparent. With [detailed] false, muscles are drawn whole, as the app does for small figures.
 */
fun renderBodyBitmap(
    intensity: Map<MuscleGroup, Float>,
    views: List<FigureView>,
    widthPx: Int,
    heightPx: Int,
    colors: FigureColors,
    detailed: Boolean = true,
): Bitmap {
    val bitmap = Bitmap.createBitmap(widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    if (views.isEmpty()) return bitmap
    val canvas = Canvas(bitmap)
    val layout = FigureLayout(bitmap.width.toFloat(), bitmap.height.toFloat(), views.size, 0f)
    val untrained = Color(colors.untrained)
    val accent = Color(colors.accent)
    val neutral = lerp(Color(colors.body), untrained, NeutralTone).toArgb()
    fun shade(muscle: MuscleGroup) = figureShade(untrained, accent, intensity[muscle] ?: 0f).toArgb()

    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        color = colors.gap
    }
    views.forEachIndexed { i, view ->
        val origin = layout.origins[i]
        val toPath = { cmds: List<PathCmd> -> cmds.toAndroidPath(layout.scale, origin.x, origin.y) }
        val silhouette = toPath(silhouetteOf(view))
        fill.color = colors.body
        canvas.drawPath(silhouette, fill)
        canvas.save()
        canvas.clipPath(silhouette)
        val shapes: List<Pair<MuscleGroup?, Path>> = if (detailed) {
            partsOf(view).map { it.part.muscle to toPath(it.cmds) }
        } else {
            musclesOf(view, toPath) { a, b -> a.apply { op(b, Path.Op.UNION) } }.toList()
        }
        shapes.forEach { (muscle, path) ->
            fill.color = muscle?.let(::shade) ?: neutral
            canvas.drawPath(path, fill)
        }
        line.strokeWidth = GapWidth * layout.scale
        shapes.forEach { (_, path) -> canvas.drawPath(path, line) }
        line.strokeWidth = 2 * GapWidth * layout.scale
        canvas.drawPath(silhouette, line)
        canvas.restore()
    }
    return bitmap
}
