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
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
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
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ironlog.app.IronlogApp
import com.ironlog.app.MainActivity
import com.ironlog.app.R
import com.ironlog.app.domain.WeekDay
import java.time.format.TextStyle as DayNameStyle
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.first

private val Gap = 8.dp
private val RingSize = 22.dp
private val LowRingSize = 16.dp

/** Under this height the widget is one row: the count and the days. */
private val TwoRowsMinHeight = 110.dp

/** Under this height the day letters go, so the strip and the action still fit. */
private val LettersMinHeight = 120.dp

/** From this height the goal streak has a line under the title. */
private val StreakMinHeight = 140.dp
private val LetterSize = 11.sp

/** The sizes the widget is drawn for; the launcher shows the largest that fits. */
private val WeekSizes = setOf(DpSize(180.dp, 60.dp), DpSize(250.dp, 110.dp), DpSize(320.dp, 110.dp), DpSize(320.dp, 180.dp))

private val LaunchKey = ActionParameters.Key<String>(LAUNCH_EXTRA)

internal fun launchAction(request: LaunchRequest): Action =
    actionStartActivity<MainActivity>(actionParametersOf(LaunchKey to request.encode()))

/** Home screen widget: this week's workouts, the days trained, and one action. */
class IronlogWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(WeekSizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = (context.applicationContext as IronlogApp).container
        // Read once before drawing, so the first frame already has the data.
        val firstSnapshot = widgetSnapshots(c).first()
        val firstSettings = c.settings.settings.first()
        val wallpaper = wallpaperLook(context)
        provideContent {
            val s by remember { widgetSnapshots(c) }.collectAsState(initial = firstSnapshot)
            val st by c.settings.settings.collectAsState(initial = firstSettings)
            val options = optionsIn(currentState(), WidgetKind.WEEK) as WeekOptions
            WidgetTheme(widgetLook(st, options.common, wallpaper)) {
                WidgetContent(
                    snapshot = s,
                    runningTime = s.runningSince?.let { DateFormat.getTimeFormat(context).format(Date(it)) },
                    launch = ::launchAction,
                    open = actionStartActivity<MainActivity>(),
                    options = options,
                )
            }
        }
    }
}

class IronlogWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = IronlogWidget()
}

@Composable
fun WidgetContent(
    snapshot: WidgetSnapshot,
    runningTime: String?,
    launch: (LaunchRequest) -> Action,
    open: Action,
    options: WeekOptions = WeekOptions(),
) {
    val colors = GlanceTheme.colors
    val size = LocalSize.current
    val count = weekCountText(snapshot.week.workouts, snapshot.goal)
    val countStyle = TextStyle(color = colors.primary, fontSize = BodySize, fontWeight = FontWeight.Bold)
    WidgetFrame(options.common, open) {
        if (size.height < TwoRowsMinHeight) {
            Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Text(count, style = countStyle, maxLines = 1)
                Spacer(GlanceModifier.width(Gap))
                DayStrip(snapshot.week.days, letters = false, ring = LowRingSize, modifier = GlanceModifier.defaultWeight())
            }
        } else {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "This week",
                    GlanceModifier.defaultWeight(),
                    style = TextStyle(color = colors.onSurface, fontSize = TitleSize, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
                Text(count, style = countStyle, maxLines = 1)
            }
            if (options.streak && snapshot.streak > 0 && size.height >= StreakMinHeight) {
                Text(streakText(snapshot.streak), style = TextStyle(color = colors.onSurfaceVariant, fontSize = LabelSize), maxLines = 1)
            }
            Spacer(GlanceModifier.defaultWeight())
            DayStrip(snapshot.week.days, letters = size.height >= LettersMinHeight, ring = RingSize, modifier = GlanceModifier.fillMaxWidth())
            Spacer(GlanceModifier.defaultWeight())
            BottomRow(snapshot, runningTime, launch, options.bottom)
        }
    }
}

@Composable
private fun BottomRow(snapshot: WidgetSnapshot, runningTime: String?, launch: (LaunchRequest) -> Action, bottom: WeekBottom) {
    if (bottom == WeekBottom.NOTHING) return
    val running = snapshot.runningSince
    val next = snapshot.next
    when {
        running != null -> ActionRow("Workout running since ${runningTime.orEmpty()}", "Open", launch(LaunchRequest.OpenRunning))
        bottom == WeekBottom.NEXT_ROUTINE && next != null ->
            ActionRow("Next: ${next.name}", "Start", launch(LaunchRequest.StartRoutine(next.id)))
        else -> PillButton("Quick start", launch(LaunchRequest.QuickStart), GlanceModifier.fillMaxWidth())
    }
}

@Composable
private fun DayStrip(days: List<WeekDay>, letters: Boolean, ring: Dp, modifier: GlanceModifier) {
    val colors = GlanceTheme.colors
    val locale = Locale.getDefault()
    Row(modifier) {
        days.forEach { day ->
            val name = day.date.dayOfWeek.getDisplayName(DayNameStyle.FULL, locale)
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (letters) {
                    Text(
                        day.date.dayOfWeek.getDisplayName(DayNameStyle.NARROW, locale),
                        style = TextStyle(color = colors.onSurfaceVariant, fontSize = LetterSize),
                    )
                }
                Box(GlanceModifier.size(ring), contentAlignment = Alignment.Center) {
                    if (day.isToday) {
                        Image(
                            ImageProvider(R.drawable.widget_ring),
                            contentDescription = null,
                            modifier = GlanceModifier.size(ring),
                            colorFilter = ColorFilter.tint(colors.primary),
                        )
                    }
                    Image(
                        ImageProvider(R.drawable.widget_dot),
                        contentDescription = when {
                            day.trained -> "$name, trained"
                            day.isToday -> "$name, today"
                            else -> name
                        },
                        modifier = GlanceModifier.size(if (day.trained) ring * TrainedDot else ring * EmptyDot),
                        colorFilter = ColorFilter.tint(if (day.trained) colors.primary else colors.outline),
                    )
                }
            }
        }
    }
}

/** Dot sizes as parts of the ring around today. */
private const val TrainedDot = 0.64f
private const val EmptyDot = 0.28f

@Composable
private fun ActionRow(text: String, label: String, onClick: Action) {
    val colors = GlanceTheme.colors
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, GlanceModifier.defaultWeight(), style = TextStyle(color = colors.onSurface, fontSize = BodySize), maxLines = 1)
        Spacer(GlanceModifier.width(Gap))
        PillButton(label, onClick)
    }
}
