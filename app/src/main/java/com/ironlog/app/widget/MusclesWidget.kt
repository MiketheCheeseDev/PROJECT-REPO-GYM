package com.ironlog.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ironlog.app.IronlogApp
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.domain.muscleSets
import com.ironlog.app.ui.body.FigureColors
import com.ironlog.app.ui.body.FigureMuscles
import com.ironlog.app.ui.body.FigureView
import com.ironlog.app.ui.body.detailed
import com.ironlog.app.ui.body.preferredView
import com.ironlog.app.ui.body.renderBodyBitmap
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/**
 * Working sets per muscle of the figure in the last [days] calendar days (today included), as parts
 * of the most trained muscle. Running workouts do not count yet; untrained muscles are left out.
 */
fun muscleIntensity(workouts: List<WorkoutWithExercises>, now: Long, days: Int, zone: ZoneId): Map<MuscleGroup, Float> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val start = today.minusDays(days - 1L).atStartOfDay(zone).toInstant().toEpochMilli()
    val sets = muscleSets(workouts.filter { it.workout.endedAt != null && it.workout.startedAt >= start })
        .filterKeys { it in FigureMuscles }
    val most = sets.values.maxOrNull()?.takeIf { it > 0 } ?: return emptyMap()
    return sets.mapValues { (it.value / most).toFloat() }
}

/** The [n] most trained muscles, most first; ties keep the muscle list's order. */
fun topMuscles(intensity: Map<MuscleGroup, Float>, n: Int = 3): List<MuscleGroup> =
    intensity.filterValues { it > 0f }.entries
        .sortedWith(compareByDescending<Map.Entry<MuscleGroup, Float>> { it.value }.thenBy { it.key.ordinal })
        .take(n).map { it.key }

/** The views to draw: both side by side when [wide], else the one whose muscles were trained more. */
fun widgetView(views: FigureViews, intensity: Map<MuscleGroup, Float>, wide: Boolean): List<FigureView> = when (views) {
    FigureViews.FRONT -> listOf(FigureView.FRONT)
    FigureViews.BACK -> listOf(FigureView.BACK)
    FigureViews.BOTH -> if (wide) {
        listOf(FigureView.FRONT, FigureView.BACK)
    } else {
        val back = intensity.filterKeys { preferredView(it) == FigureView.BACK }.values.sum()
        val front = intensity.filterKeys { preferredView(it) == FigureView.FRONT }.values.sum()
        listOf(if (back > front) FigureView.BACK else FigureView.FRONT)
    }
}

/** From this width the figure shows both views. */
private val WideMinWidth = 250.dp

/** From this width the top muscles sit beside the figure instead of the period line above it. */
private val RowMinWidth = 180.dp
private val LineGap = 4.dp

/** A 2 by 1 widget gets the row; a 2 by 2 one the figure under the period line (110 x 200). */
private val MusclesSizes = setOf(DpSize(110.dp, 110.dp), DpSize(180.dp, 110.dp), DpSize(110.dp, 200.dp), DpSize(250.dp, 110.dp))

/** Home screen widget: the body figure as a heat map of the last 7 or 30 days. */
class MusclesWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(MusclesSizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = (context.applicationContext as IronlogApp).container
        val firstWorkouts = c.workouts.observeFinished().first()
        val firstSettings = c.settings.settings.first()
        val wallpaper = wallpaperLook(context)
        provideContent {
            val workouts by remember { c.workouts.observeFinished() }.collectAsState(initial = firstWorkouts)
            val st by c.settings.settings.collectAsState(initial = firstSettings)
            val options = optionsIn(currentState(), WidgetKind.MUSCLES) as MuscleOptions
            val intensity = muscleIntensity(workouts, System.currentTimeMillis(), options.days, ZoneId.systemDefault())
            WidgetTheme(widgetLook(st, options.common, wallpaper)) {
                MusclesContent(intensity, open = launchAction(LaunchRequest.OpenStatistics), options = options)
            }
        }
    }
}

class MusclesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusclesWidget()
}

@Composable
fun MusclesContent(intensity: Map<MuscleGroup, Float>, open: Action, options: MuscleOptions = MuscleOptions()) {
    val colors = GlanceTheme.colors
    val context = LocalContext.current
    val size = LocalSize.current
    val wide = size.width >= WideMinWidth
    val top = topMuscles(intensity)
    val period = "Last ${options.days} days"
    val none = "No sets in the last ${options.days} days"
    val description = if (top.isEmpty()) none else "Muscles trained in the last ${options.days} days: " + top.joinToString { it.label }
    val labelStyle = TextStyle(color = colors.onSurfaceVariant, fontSize = LabelSize)
    val scheme = LocalWidgetLook.current.now(context)
    val figureColors = FigureColors(
        body = scheme.surfaceContainerHigh.toArgb(),
        untrained = scheme.surfaceContainerHighest.toArgb(),
        accent = scheme.primary.toArgb(),
        gap = scheme.surfaceContainerHigh.toArgb(),
    )
    val density = context.resources.displayMetrics.density
    val scale = fontScale()
    val innerW = size.width - WidgetPad * 2
    val innerH = size.height - WidgetPad * 2

    @Composable
    fun Figure(widthDp: Float, heightDp: Float) {
        val views = widgetView(options.views, intensity, wide)
        val bitmap = renderBodyBitmap(
            intensity, views, (widthDp * density).toInt(), (heightDp * density).toInt(), figureColors, detailed(heightDp),
        )
        Image(ImageProvider(bitmap), contentDescription = description, modifier = GlanceModifier.size(widthDp.dp, heightDp.dp))
    }

    WidgetFrame(options.common, open) {
        if (size.width >= RowMinWidth) {
            // Names as many as fit under the period line at this font size, at most three.
            val fit = ((innerH.value - LabelLine.value * scale - LineGap.value) / (BodyLine.value * scale)).toInt().coerceIn(1, 3)
            Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Figure(innerW.value * if (wide) FigureShare else NarrowFigureShare, innerH.value)
                Spacer(GlanceModifier.width(WidgetPad))
                Column(GlanceModifier.defaultWeight()) {
                    Text(period, style = labelStyle, maxLines = 1)
                    Spacer(GlanceModifier.height(LineGap))
                    if (top.isEmpty()) {
                        Text(none, style = TextStyle(color = colors.onSurface, fontSize = BodySize), maxLines = 3)
                    }
                    top.take(fit).forEach { muscle ->
                        Text(
                            muscle.label,
                            style = TextStyle(color = colors.onSurface, fontSize = BodySize, fontWeight = FontWeight.Medium),
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            val labelLines = if (top.isEmpty()) 2 else 1
            Text(if (top.isEmpty()) none else period, GlanceModifier.fillMaxWidth(), style = labelStyle, maxLines = labelLines)
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Figure(innerW.value, innerH.value - (LabelLine.value * labelLines + LineGap.value) * scale)
            }
        }
    }
}

/** Part of the width the figure takes in the wide widget. */
private const val FigureShare = 0.55f

/** Part of the width the one view takes beside the names. */
private const val NarrowFigureShare = 0.4f
