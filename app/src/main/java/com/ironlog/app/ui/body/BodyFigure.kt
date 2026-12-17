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
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.ui.theme.Dimens
import kotlin.math.min

/*
 * A body seen from the front and from the back, drawn from the path data in BodyAtlas.kt. Each view
 * sits on a grid 100 wide and 220 tall. The silhouette is drawn first, the parts on top, and then
 * every part is outlined in the silhouette colour inside the outline of the body: that outline is
 * the thin gap between muscles. Taps are tested against the flattened parts.
 */

enum class FigureView(val label: String) { FRONT("Front"), BACK("Back") }

internal const val GridW = 100f
internal const val GridH = 220f

/** Space between two views in grid units. Negative, because each grid has empty margins. */
private const val ViewGap = -14f

/** Muscles the figure can show; full body, cardio and other have no place on it. */
val FigureMuscles: Set<MuscleGroup> = BodyParts.mapNotNull { it.muscle }.toSet()

/** The view that shows [muscle] best, for places with room for one view only. */
fun preferredView(muscle: MuscleGroup): FigureView = when (muscle) {
    MuscleGroup.TRAPS, MuscleGroup.REAR_DELTS, MuscleGroup.TRICEPS, MuscleGroup.LATS, MuscleGroup.UPPER_BACK,
    MuscleGroup.LOWER_BACK, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES -> FigureView.BACK
    else -> FigureView.FRONT
}

/**
 * The muscle under grid point ([x], [y]) of [view]. A near miss of a finger still finds the
 * closest muscle; head, hands, joints and empty space give null.
 */
fun muscleAt(view: FigureView, x: Float, y: Float): MuscleGroup? = atlasMuscleAt(view, x, y)

/** Opacity of a part: everything is full until a muscle is selected, then the others step back. */
fun partAlpha(muscle: MuscleGroup?, selected: MuscleGroup?): Float =
    if (selected == null || muscle == selected) 1f else DimmedAlpha

/** Whether a figure [heightDp] tall shows every part with gaps, or whole muscles only. */
fun detailed(heightDp: Float): Boolean = heightDp >= DetailedFromDp

/** Part of the grid to show: all of it, or the upper or lower body for small thumbnails. */
internal enum class Band(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    WHOLE(0f, 0f, GridW, GridH),
    UPPER(15f, 0f, 85f, 120f),
    LOWER(15f, 90f, 85f, 218f),
}

private val LowerBody = setOf(MuscleGroup.GLUTES, MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.ADDUCTORS, MuscleGroup.CALVES)

private fun bandFor(focus: MuscleGroup?): Band = when {
    focus == null || focus !in FigureMuscles -> Band.WHOLE
    focus in LowerBody -> Band.LOWER
    else -> Band.UPPER
}

/** Where each view is drawn inside a canvas of [width] × [height] pixels. */
internal class FigureLayout(width: Float, height: Float, count: Int, labelSpace: Float, band: Band = Band.WHOLE) {
    private val bandW = band.right - band.left
    private val bandH = band.bottom - band.top
    private val totalW = bandW * count + ViewGap * (count - 1)
    val scale = min(width / totalW, (height - labelSpace) / bandH).coerceAtLeast(0f)
    private val left = (width - totalW * scale) / 2 - band.left * scale
    private val top = (height - labelSpace - bandH * scale) / 2 - band.top * scale
    val origins: List<Offset> = (0 until count).map { Offset(left + it * (bandW + ViewGap) * scale, top) }
    val bottom = top + band.bottom * scale

    fun toGrid(index: Int, at: Offset) = Offset((at.x - origins[index].x) / scale, (at.y - origins[index].y) / scale)

    fun toCanvas(index: Int, grid: Offset) = origins[index] + grid * scale
}

/** Each muscle of [view] as one shape, its parts joined, for small figures and selection outlines. */
internal fun <P> musclesOf(view: FigureView, path: (List<PathCmd>) -> P, union: (P, P) -> P): Map<MuscleGroup, P> =
    partsOf(view).filter { it.part.muscle != null }
        .groupBy { it.part.muscle!! }
        .mapValues { (_, parts) -> parts.map { path(it.cmds) }.reduce(union) }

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
    val neutral = lerp(body, untrained, NeutralTone)
    val accent = scheme.primary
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
                muscleAt(views[i], g.x, g.y)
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
                val whole = !detailed((layout.scale * (band.bottom - band.top)).toDp().value)
                val gap = Stroke(width = GapWidth * layout.scale, join = StrokeJoin.Round)
                val rim = Stroke(width = 2 * GapWidth * layout.scale)
                val selectedStroke = Stroke(width = SelectedWidth.toPx(), join = StrokeJoin.Round)
                val shapes = views.mapIndexed { i, view ->
                    val origin = layout.origins[i]
                    val toPath = { cmds: List<PathCmd> -> cmds.toComposePath(layout.scale, origin) }
                    ViewShapes(
                        silhouette = toPath(silhouetteOf(view)),
                        parts = if (whole) emptyList() else partsOf(view).map { it.part.muscle to toPath(it.cmds) },
                        muscles = musclesOf(view, toPath) { a, b -> Path.combine(PathOperation.Union, a, b) },
                    )
                }
                val labels = if (showLabels) views.map { measurer.measure(it.label, labelStyle) } else emptyList()
                onDrawBehind {
                    shapes.forEachIndexed { i, view ->
                        drawPath(view.silhouette, body)
                        clipPath(view.silhouette) {
                            if (whole) {
                                view.muscles.forEach { (muscle, path) ->
                                    drawPath(path, colors.getValue(muscle).value, alpha = partAlpha(muscle, selected))
                                }
                                view.muscles.values.forEach { drawPath(it, body, style = gap) }
                            } else {
                                view.parts.forEach { (muscle, path) ->
                                    val fill = muscle?.let { colors.getValue(it).value } ?: neutral
                                    drawPath(path, fill, alpha = partAlpha(muscle, selected))
                                }
                                view.parts.forEach { (_, path) -> drawPath(path, body, style = gap) }
                            }
                            drawPath(view.silhouette, body, style = rim)
                            view.muscles[selected]?.let { drawPath(it, accent, style = selectedStroke) }
                        }
                        labels.getOrNull(i)?.let { text ->
                            val centre = layout.origins[i].x + GridW / 2 * layout.scale
                            drawText(text, topLeft = Offset(centre - text.size.width / 2f, layout.bottom + LabelGap.toPx()))
                        }
                    }
                }
            },
    )
}

private class ViewShapes(val silhouette: Path, val parts: List<Pair<MuscleGroup?, Path>>, val muscles: Map<MuscleGroup, Path>)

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

/** Width of the gap between parts, in grid units; the outline of the body gets twice that. */
internal const val GapWidth = 0.8f

/** Neutral parts (neck, hands, knees) sit between the silhouette and an untrained muscle. */
internal const val NeutralTone = 0.5f
private const val DimmedAlpha = 0.6f
private const val DetailedFromDp = 120f
private val SelectedWidth = 2.dp
private val LabelSpace = 22.dp
private val LabelGap = 4.dp
private val LegendSwatch = 12.dp
