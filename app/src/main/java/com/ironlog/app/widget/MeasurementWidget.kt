package com.ironlog.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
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
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ironlog.app.IronlogApp
import com.ironlog.app.MainActivity
import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.bodyWeightUnit
import com.ironlog.app.ui.body.formatChange
import com.ironlog.app.ui.body.formatMeasurement
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** What the Measurement widget shows. */
data class MeasurementState(
    val name: String,
    val unit: String,
    /** The newest value, also when it is older than the period. */
    val latest: Double?,
    /** Newest minus oldest value in the period; null with fewer than two. */
    val change: Double?,
    /** The period's values, oldest first, for the line chart. */
    val values: List<Double>,
    /** The measurement chosen in the options was deleted, so body weight is shown. */
    val missingChoice: Boolean,
    /** The measurement shown; null when there is no body weight measurement yet. */
    val typeId: Long? = null,
)

private const val DayMillis = 86_400_000L

/**
 * The chosen measurement, or body weight (by default and when the chosen one was deleted), over the
 * last [MeasurementOptions.days] days. Without a body weight measurement the name and [weightUnit]
 * still say what the widget is for.
 */
fun measurementState(
    options: MeasurementOptions,
    types: List<MeasurementTypeEntity>,
    values: List<MeasurementEntity>,
    now: Long,
    weightUnit: WeightUnit,
): MeasurementState {
    val chosen = options.typeId?.let { id -> types.firstOrNull { it.id == id } }
    val missing = options.typeId != null && chosen == null
    val type = chosen ?: types.firstOrNull { bodyWeightUnit(it) != null }
        ?: return MeasurementState("Body weight", weightUnit.label, null, null, emptyList(), missing)
    val own = values.filter { it.typeId == type.id }.sortedWith(compareBy({ it.takenAt }, { it.id }))
    val start = now - options.days * DayMillis
    val period = own.filter { it.takenAt >= start }.map { it.value }
    return MeasurementState(
        name = type.name,
        unit = type.unit,
        latest = own.lastOrNull()?.value,
        change = if (period.size >= 2) period.last() - period.first() else null,
        values = period,
        missingChoice = missing,
        typeId = type.id,
    )
}

/** Under this height the widget is one row: the name and the value. */
private val TwoLinesMinHeight = 80.dp

/** Under this height the name sits over the value; from it the change and the line chart follow. */
private val TwoRowsMinHeight = 110.dp

/** From this width the line chart sits beside the value instead of under it. */
private val WideMinWidth = 250.dp

/** A line chart lower than this is left out. */
private val MinChartHeight = 20.dp
private val RowPad = 12.dp
private val LowPad = 8.dp

private val MeasurementSizes = setOf(DpSize(110.dp, 40.dp), DpSize(110.dp, 80.dp), DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp))

/** Home screen widget: the latest value of one measurement, its change and a small line chart. */
class MeasurementWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(MeasurementSizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = (context.applicationContext as IronlogApp).container
        val data = combine(c.body.observeTypes(), c.body.observeMeasurements()) { types, values -> types to values }
        val firstData = data.first()
        val firstSettings = c.settings.settings.first()
        val wallpaper = wallpaperLook(context)
        provideContent {
            val typesAndValues by remember { data }.collectAsState(initial = firstData)
            val st by c.settings.settings.collectAsState(initial = firstSettings)
            val options = optionsIn(currentState(), WidgetKind.MEASUREMENT) as MeasurementOptions
            val state = measurementState(options, typesAndValues.first, typesAndValues.second, System.currentTimeMillis(), st.unit)
            WidgetTheme(widgetLook(st, options.common, wallpaper)) {
                MeasurementContent(state, options, open = ::launchAction, openApp = actionStartActivity<MainActivity>())
            }
        }
    }
}

class MeasurementWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MeasurementWidget()
}

@Composable
fun MeasurementContent(
    state: MeasurementState,
    options: MeasurementOptions,
    open: (LaunchRequest) -> Action,
    openApp: Action,
) {
    val colors = GlanceTheme.colors
    val size = LocalSize.current
    val scale = fontScale()
    val tap = state.typeId?.let { open(LaunchRequest.OpenMeasurement(it)) } ?: openApp
    val value = state.latest?.let { formatMeasurement(it, state.unit) }
    val change = state.change?.let { formatChange(it, state.unit) + " in ${options.days} days" }
    val nameStyle = TextStyle(color = colors.onSurfaceVariant, fontSize = LabelSize)
    val valueStyle = TextStyle(color = colors.onSurface, fontSize = ValueSize, fontWeight = FontWeight.Medium)
    val changeStyle = TextStyle(color = colors.onSurfaceVariant, fontSize = LabelSize)

    when {
        size.height < TwoLinesMinHeight -> WidgetFrame(options.common, tap, horizontalPad = RowPad, verticalPad = LowPad) {
            Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Text(state.name, GlanceModifier.defaultWeight(), style = nameStyle, maxLines = 1)
                Spacer(GlanceModifier.width(LowPad))
                Text(
                    value ?: "No entries yet",
                    style = TextStyle(color = colors.onSurface, fontSize = BodySize, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
        }
        size.height < TwoRowsMinHeight -> WidgetFrame(options.common, tap, horizontalPad = RowPad, verticalPad = LowPad) {
            Spacer(GlanceModifier.defaultWeight())
            Text(state.name, style = nameStyle, maxLines = 1)
            Text(value ?: "No entries yet", style = if (value != null) valueStyle else TextStyle(color = colors.onSurface, fontSize = BodySize), maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
        }
        else -> {
            val innerW = size.width - WidgetPad * 2
            val innerH = size.height - WidgetPad * 2
            WidgetFrame(options.common, tap) {
                Text(state.name, GlanceModifier.fillMaxWidth(), style = nameStyle, maxLines = 1)
                if (value == null) {
                    Spacer(GlanceModifier.defaultWeight())
                    Text("No entries yet", style = TextStyle(color = colors.onSurface, fontSize = BodySize), maxLines = 2)
                    return@WidgetFrame
                }
                if (size.width >= WideMinWidth) {
                    Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
                        Column(GlanceModifier.defaultWeight()) {
                            Text(value, style = valueStyle, maxLines = 1)
                            change?.let { Text(it, style = changeStyle, maxLines = 2) }
                        }
                        Spacer(GlanceModifier.width(WidgetPad))
                        Chart(state.values, innerW * ChartShare, innerH - LabelLine * scale)
                    }
                } else {
                    // The change may wrap to a second line at a large font; the chart gets what is left.
                    val changeLines = if (change != null && change.length * CharWidth.value * scale > innerW.value) 2 else 1
                    Text(value, style = valueStyle, maxLines = 1)
                    change?.let { Text(it, style = changeStyle, maxLines = 2) }
                    Spacer(GlanceModifier.defaultWeight())
                    Chart(state.values, innerW, innerH - (LabelLine + ValueLine + LabelLine * changeLines) * scale - ChartGap)
                }
            }
        }
    }
}

/** About the width of a character of a 12 sp label, to guess when a line wraps. */
private val CharWidth = 6.6.dp
private val ChartGap = 4.dp

/** Part of the width the line chart takes in the wide widget. */
private const val ChartShare = 0.5f

/** The line chart's line width. */
private val ChartLine = 2.5.dp


@Composable
private fun Chart(values: List<Double>, width: Dp, height: Dp) {
    if (values.size < 2 || height < MinChartHeight) return
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val color = LocalWidgetLook.current.now(context).primary.toArgb()
    val bitmap = renderSparkline(values, (width.value * density).toInt(), (height.value * density).toInt(), color, ChartLine.value * density)
    Image(ImageProvider(bitmap), contentDescription = null, modifier = GlanceModifier.size(width, height))
}
