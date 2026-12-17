package com.ironlog.app.widget

import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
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
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProviders
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ironlog.app.IronlogApp
import com.ironlog.app.MainActivity
import com.ironlog.app.R
import com.ironlog.app.data.model.ThemeMode
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.domain.WeekDay
import com.ironlog.app.ui.theme.ironlogColorScheme
import java.time.format.TextStyle as DayNameStyle
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.first
import androidx.glance.material3.ColorProviders as MaterialColorProviders

private val Pad = 12.dp
private val Gap = 8.dp
private val DotSize = 14.dp
private val SmallDotSize = 6.dp
private val RingSize = 22.dp

/** Under this height the day letters go, so the strip and the action still fit. */
private val LettersMinHeight = 120.dp
private val BodySize = 14.sp
private val LetterSize = 11.sp

private val LaunchKey = ActionParameters.Key<String>(LAUNCH_EXTRA)

/** Home screen widget: this week's workouts, the days trained, and one action. */
class IronlogWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = (context.applicationContext as IronlogApp).container
        // Read once before drawing, so the first frame already has the data.
        val firstSnapshot = widgetSnapshots(c).first()
        val firstSettings = c.settings.settings.first()
        provideContent {
            val s by remember { widgetSnapshots(c) }.collectAsState(initial = firstSnapshot)
            val st by c.settings.settings.collectAsState(initial = firstSettings)
            GlanceTheme(colors = widgetColors(st) ?: GlanceTheme.colors) {
                WidgetContent(
                    snapshot = s,
                    runningTime = s.runningSince?.let { DateFormat.getTimeFormat(context).format(Date(it)) },
                    launch = { request -> actionStartActivity<MainActivity>(actionParametersOf(LaunchKey to request.encode())) },
                    open = actionStartActivity<MainActivity>(),
                )
            }
        }
    }
}

class IronlogWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = IronlogWidget()
}

/** The app's palette and accent; light or dark as the app is set. Null: the wallpaper colours. */
private fun widgetColors(settings: Settings): ColorProviders? {
    if (settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return null
    val light = ironlogColorScheme(settings.accent, dark = false)
    val dark = ironlogColorScheme(settings.accent, dark = true)
    return when (settings.themeMode) {
        ThemeMode.SYSTEM -> MaterialColorProviders(light = light, dark = dark)
        ThemeMode.LIGHT -> MaterialColorProviders(light)
        ThemeMode.DARK -> MaterialColorProviders(dark)
    }
}

@Composable
fun WidgetContent(snapshot: WidgetSnapshot, runningTime: String?, launch: (LaunchRequest) -> Action, open: Action) {
    val colors = GlanceTheme.colors
    val body = TextStyle(color = colors.onSurface, fontSize = BodySize)
    val rounded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceModifier.cornerRadius(android.R.dimen.system_app_widget_background_radius)
    } else {
        GlanceModifier
    }
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().then(rounded).background(colors.surface).clickable(open).padding(Pad),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("This week", GlanceModifier.defaultWeight(), style = body.copy(fontWeight = FontWeight.Medium), maxLines = 1)
            Text(
                weekCountText(snapshot.week.workouts, snapshot.goal),
                style = body.copy(color = colors.primary, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        DayStrip(snapshot.week.days, letters = LocalSize.current.height >= LettersMinHeight)
        Spacer(GlanceModifier.defaultWeight())
        val running = snapshot.runningSince
        val next = snapshot.next
        when {
            running != null -> ActionRow("Workout running since ${runningTime.orEmpty()}", "Open", launch(LaunchRequest.OpenRunning))
            next != null -> ActionRow("Next: ${next.name}", "Start", launch(LaunchRequest.StartRoutine(next.id)))
            else -> Button(
                "Quick start",
                launch(LaunchRequest.QuickStart),
                GlanceModifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(backgroundColor = colors.primary, contentColor = colors.onPrimary),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DayStrip(days: List<WeekDay>, letters: Boolean) {
    val colors = GlanceTheme.colors
    val locale = Locale.getDefault()
    Row(GlanceModifier.fillMaxWidth()) {
        days.forEach { day ->
            val name = day.date.dayOfWeek.getDisplayName(DayNameStyle.FULL, locale)
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (letters) {
                    Text(
                        day.date.dayOfWeek.getDisplayName(DayNameStyle.NARROW, locale),
                        style = TextStyle(color = colors.onSurfaceVariant, fontSize = LetterSize),
                    )
                }
                Box(GlanceModifier.size(RingSize), contentAlignment = Alignment.Center) {
                    if (day.isToday) {
                        Image(
                            ImageProvider(R.drawable.widget_ring),
                            contentDescription = null,
                            modifier = GlanceModifier.size(RingSize),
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
                        modifier = GlanceModifier.size(if (day.trained) DotSize else SmallDotSize),
                        colorFilter = ColorFilter.tint(if (day.trained) colors.primary else colors.outline),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionRow(text: String, label: String, onClick: Action) {
    val colors = GlanceTheme.colors
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, GlanceModifier.defaultWeight(), style = TextStyle(color = colors.onSurface, fontSize = BodySize), maxLines = 1)
        Spacer(GlanceModifier.width(Gap))
        Button(
            label,
            onClick,
            colors = ButtonDefaults.buttonColors(backgroundColor = colors.primary, contentColor = colors.onPrimary),
            maxLines = 1,
        )
    }
}
