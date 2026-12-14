package com.ironlog.app.ui.body

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.ui.theme.Dimens
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * A body seen from the front and from the back, drawn here from scratch. Each view sits on a grid
 * 100 wide and 220 tall. Shapes are listed for the figure's right side (the viewer's left) and
 * mirrored unless they sit on the middle line. Corners are rounded by drawing curves through the
 * midpoints of each polygon edge; taps are tested against the raw polygons.
 */

enum class FigureView(val label: String) { FRONT("Front"), BACK("Back") }

private const val GridW = 100f
private const val GridH = 220f

/** Space between two views in grid units. Negative, because each grid has empty margins. */
private const val ViewGap = -14f

private class Region(val muscle: MuscleGroup, points: List<Offset>, mirrored: Boolean = true) {
    val shapes: List<List<Offset>> = if (mirrored) listOf(points, points.mirrored()) else listOf(points)
}

private fun List<Offset>.mirrored(): List<Offset> = map { Offset(GridW - it.x, it.y) }

private fun pts(vararg xy: Float): List<Offset> = xy.toList().chunked(2).map { (x, y) -> Offset(x, y) }

private fun oval(cx: Float, cy: Float, rx: Float, ry: Float, n: Int = 16): List<Offset> =
    (0 until n).map { i ->
        val a = 2 * Math.PI * i / n
        Offset(cx + rx * cos(a).toFloat(), cy + ry * sin(a).toFloat())
    }

/** Outline of the whole body without head and hands, the viewer's left half from neck to crotch. */
private val halfOutline = pts(
    45.5f, 21f, 45f, 28f, 40f, 30.5f, 32f, 32.5f, 26.5f, 34.5f, 22.5f, 39f, 21f, 46f, 21.5f, 54f,
    20.5f, 64f, 21f, 74f, 18.5f, 84f, 17.5f, 95f, 18.5f, 104f, 24.5f, 105f, 27.5f, 96f, 30f, 86f,
    29.5f, 78f, 31f, 69f, 33.5f, 57f, 35.5f, 62f, 35.8f, 74f, 37.5f, 86f, 35.5f, 96f, 33f, 106f,
    32f, 120f, 33f, 138f, 35f, 150f, 34f, 160f, 33.8f, 172f, 36.5f, 192f, 34.5f, 204f, 36.5f, 210f,
    45.5f, 210f, 45f, 200f, 44.5f, 192f, 46.5f, 172f, 46.5f, 158f, 46f, 150f, 48.6f, 135f, 49.2f, 120f,
    50f, 114f,
)
private val silhouette: List<Offset> = halfOutline + halfOutline.mirrored().asReversed().drop(1)
private val head = oval(50f, 12.5f, 8.8f, 10.8f)
private val hands = listOf(oval(21.5f, 110.5f, 4f, 6.5f), oval(78.5f, 110.5f, 4f, 6.5f))

// Shapes both views share.
private val sideDelt = pts(27.5f, 35.3f, 23.6f, 39.2f, 22.2f, 46f, 22.7f, 53f, 25.8f, 52.4f, 26.8f, 45f, 27.6f, 39.5f)
private val delt = pts(28.6f, 35.2f, 33.5f, 34.4f, 35.8f, 37.5f, 35.2f, 43f, 33.2f, 48.5f, 30f, 52.2f, 26.9f, 52.3f, 27.8f, 45f, 28.3f, 39.8f)
private val upperArm = pts(31.5f, 52.5f, 27f, 53.5f, 23.6f, 58.5f, 22.6f, 66f, 23.4f, 72.5f, 26.5f, 74.5f, 29.8f, 70f, 31.8f, 62f)
private val forearm = pts(22.2f, 77f, 28.4f, 77.5f, 29.4f, 84f, 27.2f, 94f, 24.2f, 102.5f, 20.2f, 102.5f, 19.2f, 94f, 19.8f, 85f)

private val frontRegions = listOf(
    Region(MuscleGroup.TRAPS, pts(44.6f, 28.8f, 44.3f, 31.5f, 38.5f, 33.2f, 33.5f, 34f, 39.5f, 31.6f)),
    Region(MuscleGroup.SIDE_DELTS, sideDelt),
    Region(MuscleGroup.FRONT_DELTS, delt),
    Region(MuscleGroup.CHEST, pts(49.2f, 36f, 41f, 35f, 37.2f, 37.5f, 36.4f, 42f, 35.8f, 49f, 38.5f, 55f, 44.5f, 57.2f, 49.2f, 55.5f)),
    Region(MuscleGroup.BICEPS, upperArm),
    Region(MuscleGroup.FOREARMS, forearm),
    Region(MuscleGroup.ABS, pts(43f, 59f, 57f, 59f, 57.6f, 75f, 56.2f, 90f, 50f, 95f, 43.8f, 90f, 42.4f, 75f), mirrored = false),
    Region(MuscleGroup.OBLIQUES, pts(41.2f, 58.5f, 37.2f, 57.6f, 36.6f, 66f, 37f, 78f, 39.8f, 90f, 42.6f, 91.5f, 41.3f, 75f)),
    Region(MuscleGroup.QUADS, pts(35.6f, 100f, 41.5f, 104.5f, 44.2f, 111f, 44.6f, 121f, 47f, 131.5f, 46f, 142.5f, 42f, 147.5f, 37f, 145.5f, 34f, 132f, 33.5f, 116f)),
    Region(MuscleGroup.ADDUCTORS, pts(49.3f, 112.5f, 46.2f, 110.5f, 44.6f, 112f, 45f, 121f, 47.4f, 130.5f, 48.4f, 124f)),
    Region(MuscleGroup.CALVES, pts(35.2f, 157f, 45.6f, 157f, 45.8f, 170f, 43.6f, 190f, 39.2f, 190f, 35f, 173f)),
)

private val backRegions = listOf(
    Region(
        MuscleGroup.TRAPS,
        pts(50f, 22.5f, 45.5f, 27.5f, 38f, 32.2f, 33.8f, 34.2f, 39.5f, 36f, 45f, 43f, 50f, 53f, 55f, 43f, 60.5f, 36f, 66.2f, 34.2f, 62f, 32.2f, 54.5f, 27.5f),
        mirrored = false,
    ),
    Region(MuscleGroup.SIDE_DELTS, sideDelt),
    Region(MuscleGroup.REAR_DELTS, delt),
    Region(MuscleGroup.UPPER_BACK, pts(39.3f, 36.8f, 36.6f, 37.2f, 35.8f, 43f, 37f, 49f, 43.5f, 50.5f, 46.8f, 47.5f, 44.2f, 42f)),
    Region(MuscleGroup.LATS, pts(36.2f, 51f, 43.5f, 52f, 48.6f, 56.5f, 48.8f, 68f, 44f, 74f, 40.2f, 79f, 37.6f, 71f, 35.8f, 60f)),
    Region(MuscleGroup.LOWER_BACK, pts(44.5f, 74.5f, 55.5f, 74.5f, 57.6f, 90f, 50f, 94f, 42.4f, 90f), mirrored = false),
    Region(MuscleGroup.TRICEPS, upperArm),
    Region(MuscleGroup.FOREARMS, forearm),
    Region(MuscleGroup.GLUTES, pts(36.6f, 93.5f, 43f, 95.5f, 49.2f, 97f, 49.2f, 111.5f, 43.5f, 115.5f, 36f, 111f, 34.6f, 102f)),
    Region(MuscleGroup.HAMSTRINGS, pts(34.6f, 115f, 42.2f, 118f, 45.2f, 120.5f, 46.8f, 131f, 45.6f, 144f, 40.5f, 148.5f, 35.2f, 138f, 33.6f, 125f)),
    Region(MuscleGroup.ADDUCTORS, pts(49.3f, 115f, 46.6f, 118.5f, 46.9f, 126f, 48.2f, 131f, 49.2f, 124f)),
    Region(MuscleGroup.CALVES, pts(35f, 156f, 45.8f, 156f, 46.6f, 167f, 44.4f, 181f, 40.2f, 192f, 35.6f, 180f, 34.2f, 167f)),
)

/** Lines drawn over the regions for detail: the six-pack on the front, the spine on the back. */
private val frontLines = listOf(
    pts(50f, 60f, 50f, 93f),
    pts(43.2f, 67f, 56.8f, 67f),
    pts(42.8f, 75f, 57.2f, 75f),
    pts(43.4f, 83f, 56.6f, 83f),
)
private val backLines = listOf(pts(50f, 76f, 50f, 92f))

private fun regionsOf(view: FigureView) = if (view == FigureView.FRONT) frontRegions else backRegions
private fun linesOf(view: FigureView) = if (view == FigureView.FRONT) frontLines else backLines

/** Muscles the figure can show; full body, cardio and other have no place on it. */
val FigureMuscles: Set<MuscleGroup> = (frontRegions + backRegions).map { it.muscle }.toSet()

/** The view that shows [muscle] best, for places with room for one view only. */
fun preferredView(muscle: MuscleGroup): FigureView = when (muscle) {
    MuscleGroup.TRAPS, MuscleGroup.REAR_DELTS, MuscleGroup.TRICEPS, MuscleGroup.LATS, MuscleGroup.UPPER_BACK,
    MuscleGroup.LOWER_BACK, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES -> FigureView.BACK
    else -> FigureView.FRONT
}

/** The muscle under grid point ([x], [y]) of [view], or null for head, hands, joints and empty space. */
fun muscleAt(view: FigureView, x: Float, y: Float): MuscleGroup? =
    regionsOf(view).asReversed().firstOrNull { region -> region.shapes.any { it.contains(x, y) } }?.muscle

/** Like [muscleAt], but a near miss of a finger still finds the closest small muscle. */
private fun muscleNear(view: FigureView, x: Float, y: Float): MuscleGroup? {
    muscleAt(view, x, y)?.let { return it }
    for (r in listOf(2.5f, 5f)) {
        for (i in 0 until 8) {
            val a = Math.PI * i / 4
            muscleAt(view, x + r * cos(a).toFloat(), y + r * sin(a).toFloat())?.let { return it }
        }
    }
    return null
}

/** Ray casting point-in-polygon test. */
private fun List<Offset>.contains(x: Float, y: Float): Boolean {
    var inside = false
    var j = size - 1
    for (i in indices) {
        val a = this[i]
        val b = this[j]
        if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) inside = !inside
        j = i
    }
    return inside
}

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

/** Part of the grid to show: all of it, or the upper or lower body for small thumbnails. */
private enum class Band(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    WHOLE(0f, 0f, GridW, GridH),
    UPPER(15f, 0f, 85f, 120f),
    LOWER(15f, 90f, 85f, 214f),
}

private val LowerBody = setOf(MuscleGroup.GLUTES, MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.ADDUCTORS, MuscleGroup.CALVES)

private fun bandFor(focus: MuscleGroup?): Band = when {
    focus == null || focus !in FigureMuscles -> Band.WHOLE
    focus in LowerBody -> Band.LOWER
    else -> Band.UPPER
}

/** Where each view is drawn inside a canvas of [width] × [height] pixels. */
private class FigureLayout(width: Float, height: Float, count: Int, labelSpace: Float, band: Band = Band.WHOLE) {
    private val bandW = band.right - band.left
    private val bandH = band.bottom - band.top
    private val totalW = bandW * count + ViewGap * (count - 1)
    val scale = min(width / totalW, (height - labelSpace) / bandH).coerceAtLeast(0f)
    private val left = (width - totalW * scale) / 2 - band.left * scale
    private val top = (height - labelSpace - bandH * scale) / 2 - band.top * scale
    val origins: List<Offset> = (0 until count).map { Offset(left + it * (bandW + ViewGap) * scale, top) }
    val bottom = top + band.bottom * scale

    fun toGrid(index: Int, at: Offset) = Offset((at.x - origins[index].x) / scale, (at.y - origins[index].y) / scale)
}

/** Shade of the least trained muscle that was trained at all, so one set still shows. */
private const val MinShade = 0.3f

/** Fill for a muscle at [intensity] 0..1: 0 is the untrained tone, 1 the full accent. */
fun figureShade(untrained: Color, accent: Color, intensity: Float): Color =
    if (intensity <= 0f) untrained else lerp(untrained, accent, MinShade + (1 - MinShade) * intensity.coerceIn(0f, 1f))

/**
 * Front and/or back of a body with each muscle filled by its [intensity] (0..1). Colours fade when
 * the values change. With [onSelect], tapping a muscle reports it and tapping elsewhere reports
 * null; the [selected] muscle is outlined. A [focus] muscle zooms in on the upper or lower body
 * that holds it, for thumbnails. An empty [description] keeps the figure out of TalkBack, for
 * places where the text next to it already says the same.
 */
@Composable
fun BodyFigure(
    intensity: Map<MuscleGroup, Float>,
    modifier: Modifier = Modifier,
    views: List<FigureView> = FigureView.entries,
    selected: MuscleGroup? = null,
    onSelect: ((MuscleGroup?) -> Unit)? = null,
    showLabels: Boolean = true,
    focus: MuscleGroup? = null,
    description: String? = null,
) {
    val band = bandFor(focus)
    val scheme = MaterialTheme.colorScheme
    val untrained = scheme.surfaceContainerHighest
    val colors: Map<MuscleGroup, State<Color>> = FigureMuscles.associateWith { muscle ->
        animateColorAsState(figureShade(untrained, scheme.primary, intensity[muscle] ?: 0f), tween(FadeMillis), label = muscle.name)
    }
    val body = scheme.surfaceContainerHigh
    val outline = scheme.surfaceContainer
    val highlight = scheme.onSurface
    val labelStyle = MaterialTheme.typography.labelMedium.copy(color = scheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val currentSelect = rememberUpdatedState(onSelect)
    val spoken = description ?: describe(intensity)

    val tap = if (onSelect == null) Modifier else Modifier.pointerInput(views, showLabels, band) {
        detectTapGestures { at ->
            val labelSpace = if (showLabels) LabelSpace.toPx() else 0f
            val layout = FigureLayout(size.width.toFloat(), size.height.toFloat(), views.size, labelSpace, band)
            val hit = views.indices.firstNotNullOfOrNull { i ->
                val g = layout.toGrid(i, at)
                muscleNear(views[i], g.x, g.y)
            }
            currentSelect.value?.invoke(hit)
        }
    }

    Box(
        modifier
            .then(if (spoken.isEmpty()) Modifier else Modifier.semantics { contentDescription = spoken })
            .then(tap)
            .clipToBounds()
            .drawWithCache {
                val labelSpace = if (showLabels) LabelSpace.toPx() else 0f
                val layout = FigureLayout(size.width, size.height, views.size, labelSpace, band)
                val stroke = Stroke(width = (OutlineWidth * layout.scale).coerceAtLeast(1f))
                val selectedStroke = Stroke(width = SelectedWidth.toPx())
                val shapes = views.mapIndexed { i, view ->
                    val origin = layout.origins[i]
                    val base = listOf(silhouette, head) + hands
                    val regions = regionsOf(view).flatMap { r -> r.shapes.map { r.muscle to smoothPath(it, layout.scale, origin) } }
                    val lines = linesOf(view).map { line -> line.map { origin + it * layout.scale } }
                    Triple(base.map { smoothPath(it, layout.scale, origin) }, regions, lines)
                }
                val labels = if (showLabels) views.map { measurer.measure(it.label, labelStyle) } else emptyList()
                onDrawBehind {
                    shapes.forEachIndexed { i, (base, regions, lines) ->
                        base.forEach { drawPath(it, body) }
                        regions.forEach { (muscle, path) ->
                            drawPath(path, colors.getValue(muscle).value)
                            drawPath(path, outline, style = stroke)
                        }
                        lines.forEach { line -> line.zipWithNext { a, b -> drawLine(outline, a, b, stroke.width) } }
                        regions.filter { it.first == selected }.forEach { (_, path) -> drawPath(path, highlight, style = selectedStroke) }
                        labels.getOrNull(i)?.let { text ->
                            val centre = layout.origins[i].x + GridW / 2 * layout.scale
                            drawText(text, topLeft = Offset(centre - text.size.width / 2f, layout.bottom + LabelGap.toPx()))
                        }
                    }
                }
            },
    )
}

private fun describe(intensity: Map<MuscleGroup, Float>): String {
    val shown = intensity.filter { it.value > 0f && it.key in FigureMuscles }.entries.sortedByDescending { it.value }
    return if (shown.isEmpty()) "Body figure: no muscles marked" else "Body figure: " + shown.joinToString { it.key.label }
}

/** "None … Most" scale under a figure shaded by how much each muscle was trained. */
@Composable
fun IntensityLegend(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        modifier = modifier,
    ) {
        val style = MaterialTheme.typography.labelSmall
        Text("None", style = style, color = scheme.onSurfaceVariant, modifier = Modifier.padding(end = Dimens.xs))
        listOf(0f, 0f, 0.35f, 0.7f, 1f).forEachIndexed { i, t ->
            val color = if (i == 0) scheme.surfaceContainerHighest else figureShade(scheme.surfaceContainerHighest, scheme.primary, t)
            Box(Modifier.size(LegendSwatch).background(color, MaterialTheme.shapes.extraSmall))
        }
        Text("Most", style = style, color = scheme.onSurfaceVariant, modifier = Modifier.padding(start = Dimens.xs))
    }
}

private const val FadeMillis = 280
private const val OutlineWidth = 0.9f
private val SelectedWidth = 2.dp
private val LabelSpace = 22.dp
private val LabelGap = 4.dp
private val LegendSwatch = 12.dp
