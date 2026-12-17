package com.ironlog.app.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ironlog.app.AppContainer
import com.ironlog.app.IronlogApp
import com.ironlog.app.R
import java.util.Date
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** What one tap on the Start widget does, and what it says. */
data class StartState(
    /** Start time of the running workout; the tap then opens it. */
    val runningSince: Long?,
    /** The routine the tap starts; null with [empty]. */
    val routine: NextRoutine?,
    /** The tap starts an empty workout. */
    val empty: Boolean,
    /** The routine chosen in the options was deleted, so the next one is used. */
    val missingChoice: Boolean,
)

/**
 * The Start widget's state: a running workout wins; else the chosen routine, the next one in order
 * (also when the chosen one was deleted), or an empty workout when asked for or without routines.
 */
fun startState(choice: RoutineChoice, routines: List<NextRoutine>, lastUsed: Long?, runningSince: Long?): StartState {
    val next = routines.firstOrNull { it.id == nextRoutineId(routines.map(NextRoutine::id), lastUsed) }
    val (routine, missing) = when (choice) {
        RoutineChoice.Empty -> null to false
        RoutineChoice.Next -> next to false
        is RoutineChoice.Fixed -> routines.firstOrNull { it.id == choice.id }?.let { it to false } ?: (next to true)
    }
    return StartState(runningSince, routine, empty = routine == null, missingChoice = missing)
}

/** The data behind every Start widget; each applies its own routine choice. */
data class StartInputs(val runningSince: Long?, val routines: List<NextRoutine>, val lastUsed: Long?)

fun startInputs(c: AppContainer): Flow<StartInputs> = combine(
    c.workouts.observeActive(),
    c.routines.observeAll(),
    c.workouts.observeLastRoutineId(),
) { running, routines, lastUsed ->
    StartInputs(running?.startedAt, routines.map { NextRoutine(it.routine.id, it.routine.name) }, lastUsed)
}

/** Below this width the widget is only the round button. */
private val RowMinWidth = 110.dp

/** From this height the widget stacks the button over the name. */
private val SquareMinHeight = 110.dp

/** From this height a one row widget gets the larger button and more room around it. */
private val RoomyRowHeight = 56.dp

private val StartSizes = setOf(DpSize(60.dp, 60.dp), DpSize(110.dp, 40.dp), DpSize(110.dp, 56.dp), DpSize(110.dp, 110.dp))

/** Home screen widget: one tap starts the chosen routine, the next one, or an empty workout. */
class StartWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(StartSizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = (context.applicationContext as IronlogApp).container
        val firstInputs = startInputs(c).first()
        val firstSettings = c.settings.settings.first()
        val wallpaper = wallpaperLook(context)
        provideContent {
            val inputs by remember { startInputs(c) }.collectAsState(initial = firstInputs)
            val st by c.settings.settings.collectAsState(initial = firstSettings)
            val options = optionsIn(currentState(), WidgetKind.START) as StartOptions
            val state = startState(options.routine, inputs.routines, inputs.lastUsed, inputs.runningSince)
            WidgetTheme(widgetLook(st, options.common, wallpaper)) {
                StartContent(
                    state = state,
                    runningTime = state.runningSince?.let { DateFormat.getTimeFormat(context).format(Date(it)) },
                    launch = ::launchAction,
                    options = options,
                )
            }
        }
    }
}

class StartWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StartWidget()
}

@Composable
fun StartContent(
    state: StartState,
    runningTime: String?,
    launch: (LaunchRequest) -> Action,
    options: StartOptions = StartOptions(),
) {
    val colors = GlanceTheme.colors
    val size = LocalSize.current
    val running = state.runningSince != null
    val request = when {
        running -> LaunchRequest.OpenRunning
        state.routine != null -> LaunchRequest.StartRoutine(state.routine.id)
        else -> LaunchRequest.QuickStart
    }
    val name = when {
        running -> runningTime.orEmpty()
        state.routine != null -> state.routine.name
        else -> "Empty workout"
    }
    // "Running since" over the time: one line of both does not fit 2 cells.
    val label = if (running) "Running since" else "Start"
    val description = when {
        running -> "Open the running workout"
        state.routine != null -> "Start ${state.routine.name}"
        else -> "Start an empty workout"
    }
    val labelStyle = TextStyle(color = colors.onSurfaceVariant, fontSize = LabelSize)
    val nameStyle = TextStyle(color = colors.onSurface, fontSize = BodySize, fontWeight = FontWeight.Medium)
    when {
        size.width < RowMinWidth -> WidgetFrame(options.common, launch(request), horizontalPad = Gap, verticalPad = Gap) {
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) { PlayButton(BigButton, description) }
        }
        size.height < SquareMinHeight -> {
            val roomy = size.height >= RoomyRowHeight
            WidgetFrame(options.common, launch(request), horizontalPad = if (roomy) RowPad else Gap, verticalPad = if (roomy) RowPad else Gap) {
                Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    PlayButton(if (roomy) RowButton else SmallButton, description = null)
                    Spacer(GlanceModifier.width(RowPad))
                    Column(GlanceModifier.defaultWeight()) {
                        if (roomy) Text(label, style = labelStyle, maxLines = 1)
                        // Too low for two lines: one line that starts with what is going on.
                        Text(if (roomy || !running) name else "$label $name", style = nameStyle, maxLines = 1)
                    }
                }
            }
        }
        else -> WidgetFrame(options.common, launch(request)) {
            PlayButton(BigButton, description = null)
            Spacer(GlanceModifier.defaultWeight())
            Text(label, style = labelStyle, maxLines = 1)
            Text(name, style = nameStyle, maxLines = 2)
        }
    }
}

private val Gap = 8.dp
private val RowPad = 12.dp
private val SmallButton = 24.dp
private val RowButton = 32.dp
private val BigButton = 40.dp

/** The accent circle with a play mark; the whole widget takes the tap. */
@Composable
private fun PlayButton(size: Dp, description: String?) {
    val colors = GlanceTheme.colors
    Box(
        GlanceModifier.size(size).background(ImageProvider(R.drawable.widget_pill), colorFilter = ColorFilter.tint(colors.primary)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            ImageProvider(R.drawable.widget_play),
            contentDescription = description,
            modifier = GlanceModifier.size(size * PlayMark),
            colorFilter = ColorFilter.tint(colors.onPrimary),
        )
    }
}

/** The play mark as a part of its circle. */
private const val PlayMark = 0.6f
