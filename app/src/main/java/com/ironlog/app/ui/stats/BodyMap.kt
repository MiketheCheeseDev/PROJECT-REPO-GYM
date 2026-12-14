package com.ironlog.app.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.domain.formatDecimal
import com.ironlog.app.ui.theme.Dimens

/*
 * A plain, stylised figure seen from the front and the back. Each figure is drawn on a grid
 * 100 wide and 210 tall; shapes are listed for the figure's right side (the viewer's left) and
 * mirrored. Corners are rounded by drawing curves through the midpoints of each polygon edge.
 */

private const val FigureW = 100f
private const val FigureH = 210f
private const val FigureGap = 16f

private sealed interface Part {
    val muscle: MuscleGroup?
    val points: List<Offset>
    val mirrored: Boolean
}

private data class Region(
    override val muscle: MuscleGroup?,
    override val points: List<Offset>,
    override val mirrored: Boolean = true,
) : Part

private fun pts(vararg xy: Float): List<Offset> = xy.toList().chunked(2).map { (x, y) -> Offset(x, y) }

private fun oval(cx: Float, cy: Float, rx: Float, ry: Float, n: Int = 12): List<Offset> =
    (0 until n).map { i ->
        val a = 2 * Math.PI * i / n
        Offset(cx + rx * kotlin.math.cos(a).toFloat(), cy + ry * kotlin.math.sin(a).toFloat())
    }

// Parts both views share: head, hands, knees and feet carry no muscle.
private val head = Region(null, oval(50f, 13f, 9f, 11f), mirrored = false)
private val hand = Region(null, oval(20.5f, 107f, 3.6f, 6.5f))
private val knee = Region(null, oval(40.5f, 148f, 5.2f, 4.4f))
private val foot = Region(null, oval(40f, 197f, 5.5f, 4f))
private val shoulder = Region(MuscleGroup.FRONT_DELTS, pts(37f, 33f, 30f, 33.5f, 25.5f, 38f, 24f, 46f, 26.5f, 52f, 32f, 49f, 36.5f, 41f))
private val upperArm = pts(32.5f, 52f, 26.5f, 54f, 23.5f, 62f, 23f, 71f, 26.5f, 74f, 31f, 69f, 33f, 60f)
private val forearm = Region(MuscleGroup.FOREARMS, pts(22.5f, 76.5f, 27.5f, 76.5f, 29f, 82f, 27f, 92f, 24.5f, 99.5f, 19.5f, 99.5f, 18.5f, 90f, 19.5f, 82f))

private val front: List<Part> = listOf(
    head,
    Region(null, pts(45f, 23f, 55f, 23f, 56f, 32f, 44f, 32f), mirrored = false), // neck
    shoulder,
    Region(MuscleGroup.CHEST, pts(49.2f, 35.5f, 39f, 34.5f, 36.5f, 41f, 35f, 49f, 38.5f, 55f, 45f, 56.5f, 49.2f, 54f)),
    Region(MuscleGroup.BICEPS, upperArm),
    forearm,
    hand,
    Region(MuscleGroup.ABS, pts(41.5f, 58.5f, 58.5f, 58.5f, 59f, 75f, 57f, 90f, 50f, 93f, 43f, 90f, 41f, 75f), mirrored = false), // abs
    Region(MuscleGroup.OBLIQUES, pts(39.5f, 58f, 36f, 58f, 35f, 70f, 36.5f, 83f, 40.5f, 90f, 39.8f, 75f)), // obliques
    Region(null, pts(36.5f, 92f, 42f, 93f, 50f, 96f, 58f, 93f, 63.5f, 92f, 64.5f, 99f, 50f, 106f, 35.5f, 99f), mirrored = false), // hips
    Region(MuscleGroup.QUADS, pts(35.5f, 102f, 48.5f, 108f, 47.5f, 124f, 46f, 138f, 42f, 143.5f, 36f, 140f, 33.5f, 122f)),
    knee,
    Region(MuscleGroup.CALVES, pts(35.5f, 154f, 45f, 154f, 45f, 168f, 42.5f, 189f, 38.5f, 189f, 35f, 172f)),
    foot,
)

private val back: List<Part> = listOf(
    head,
    Region(MuscleGroup.TRAPS, pts(50f, 22f, 44.5f, 26f, 37.5f, 32.5f, 42f, 38f, 50f, 51f, 58f, 38f, 62.5f, 32.5f, 55.5f, 26f), mirrored = false), // traps
    shoulder,
    Region(MuscleGroup.LATS, pts(38f, 40f, 42.5f, 40.5f, 48.8f, 53f, 48.8f, 72f, 42.5f, 79f, 37.5f, 70f, 35.5f, 54f)), // lats
    Region(MuscleGroup.LOWER_BACK, pts(43.5f, 75f, 56.5f, 75f, 57.5f, 90f, 50f, 92f, 42.5f, 90f), mirrored = false), // lower back
    Region(MuscleGroup.TRICEPS, upperArm),
    forearm,
    hand,
    Region(MuscleGroup.GLUTES, pts(36.5f, 92f, 49.2f, 94f, 49.2f, 110f, 43f, 114f, 35.5f, 108f, 34.5f, 100f)),
    Region(MuscleGroup.HAMSTRINGS, pts(35f, 112f, 48.8f, 115f, 47.5f, 130f, 45.5f, 142f, 39.5f, 144.5f, 34f, 130f)),
    knee,
    Region(MuscleGroup.CALVES, pts(35f, 152f, 45.5f, 152f, 46.5f, 165f, 43.5f, 178f, 39.5f, 187f, 35f, 173f, 34f, 161f)),
    foot,
)

/** Closed path through the midpoints of each edge, using the corners as control points. */
private fun smoothPath(points: List<Offset>, scale: Float, origin: Offset): Path {
    fun p(o: Offset) = Offset(origin.x + o.x * scale, origin.y + o.y * scale)
    val path = Path()
    val n = points.size
    val mid = { a: Offset, b: Offset -> Offset((a.x + b.x) / 2, (a.y + b.y) / 2) }
    val start = p(mid(points[n - 1], points[0]))
    path.moveTo(start.x, start.y)
    for (i in 0 until n) {
        val c = p(points[i])
        val m = p(mid(points[i], points[(i + 1) % n]))
        path.quadraticTo(c.x, c.y, m.x, m.y)
    }
    path.close()
    return path
}

private fun Part.mirror(): List<Offset> = points.map { Offset(FigureW - it.x, it.y) }

/** Muscles the map can show; full body, cardio and other have no place on it. */
val MappedMuscles: Set<MuscleGroup> = (front + back).mapNotNull { it.muscle }.toSet()

/**
 * Front and back figures with each muscle shaded by its share of [sets]: the most trained muscle
 * gets the full accent colour, untrained muscles stay grey.
 */
@Composable
fun BodyMap(sets: Map<MuscleGroup, Double>, modifier: Modifier = Modifier) {
    val untrained = MaterialTheme.colorScheme.surfaceContainerHighest
    val neutral = MaterialTheme.colorScheme.surfaceContainerHigh
    val accent = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.surfaceContainer
    val labelStyle = MaterialTheme.typography.labelMedium
    val max = sets.filterKeys { it in MappedMuscles }.values.maxOrNull() ?: 0.0
    val description = remember(sets) {
        val trained = sets.entries.filter { it.value > 0 }.sortedByDescending { it.value }
        if (trained.isEmpty()) "Body map: no muscles trained in this period"
        else "Body map. " + trained.joinToString { "${it.key.label} ${formatDecimal(it.value, 1)} sets" }
    }

    fun fillFor(muscle: MuscleGroup?): Color {
        if (muscle == null) return neutral
        val v = sets[muscle] ?: 0.0
        if (v <= 0 || max <= 0) return untrained
        return lerp(untrained, accent, (MinShade + (1 - MinShade) * (v / max)).toFloat())
    }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(MapHeight)
                .semantics { contentDescription = description },
        ) {
            val totalW = FigureW * 2 + FigureGap
            val scale = minOf(size.width / totalW, size.height / FigureH)
            val left = (size.width - totalW * scale) / 2
            val top = (size.height - FigureH * scale) / 2
            drawFigure(front, Offset(left, top), scale, ::fillFor, outline)
            drawFigure(back, Offset(left + (FigureW + FigureGap) * scale, top), scale, ::fillFor, outline)
        }
        Row(Modifier.fillMaxWidth().padding(top = Dimens.xs)) {
            Text("Front", style = labelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text("Back", style = labelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        }
        ShadeLegend(untrained, accent, Modifier.padding(top = Dimens.m))
    }
}

private fun DrawScope.drawFigure(
    parts: List<Part>,
    origin: Offset,
    scale: Float,
    fill: (MuscleGroup?) -> Color,
    outline: Color,
) {
    val stroke = Stroke(width = OutlineWidth * scale)
    parts.forEach { part ->
        val shapes = if (part.mirrored) listOf(part.points, part.mirror()) else listOf(part.points)
        shapes.forEach { points ->
            val path = smoothPath(points, scale, origin)
            drawPath(path, fill(part.muscle))
            drawPath(path, outline, style = stroke)
        }
    }
}

@Composable
private fun ShadeLegend(from: Color, to: Color, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        modifier = modifier,
    ) {
        val style = MaterialTheme.typography.labelSmall
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text("None", style = style, color = color, modifier = Modifier.padding(end = Dimens.xs))
        Box(Modifier.size(LegendSwatch).background(from, MaterialTheme.shapes.extraSmall))
        listOf(MinShade, 0.5, 0.75, 1.0).forEach { t ->
            Box(Modifier.size(LegendSwatch).background(lerp(from, to, t.toFloat()), MaterialTheme.shapes.extraSmall))
        }
        Text("Most", style = style, color = color, modifier = Modifier.padding(start = Dimens.xs))
    }
}

/** Shade of the least trained muscle that was trained at all, so one set still shows. */
private const val MinShade = 0.3
private const val OutlineWidth = 1.4f
private val MapHeight = 300.dp
private val LegendSwatch = 12.dp
