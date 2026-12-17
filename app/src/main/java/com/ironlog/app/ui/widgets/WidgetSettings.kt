package com.ironlog.app.ui.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ironlog.app.IronlogApp
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.domain.bodyWeightUnit
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.profile.SwitchRow
import com.ironlog.app.ui.theme.Dimens
import com.ironlog.app.widget.CommonOptions
import com.ironlog.app.widget.FigureViews
import com.ironlog.app.widget.LastWorkoutOptions
import com.ironlog.app.widget.MeasurementOptions
import com.ironlog.app.widget.MuscleOptions
import com.ironlog.app.widget.NextRoutine
import com.ironlog.app.widget.RoutineChoice
import com.ironlog.app.widget.StartOptions
import com.ironlog.app.widget.WeekBottom
import com.ironlog.app.widget.WeekOptions
import com.ironlog.app.widget.WidgetAccent
import com.ironlog.app.widget.WidgetBackground
import com.ironlog.app.widget.WidgetConfigActivity
import com.ironlog.app.widget.WidgetKind
import com.ironlog.app.widget.WidgetOptions
import com.ironlog.app.widget.WidgetTheme
import com.ironlog.app.widget.defaults
import com.ironlog.app.widget.readOptions
import com.ironlog.app.widget.receiver
import kotlinx.coroutines.flow.map

private val ThemeLabels = mapOf(
    WidgetTheme.APP to "Like the app",
    WidgetTheme.LIGHT to "Light",
    WidgetTheme.DARK to "Dark",
    WidgetTheme.WALLPAPER to "Wallpaper colours",
)
private val BackgroundLabels = mapOf(WidgetBackground.SOLID to "Solid", WidgetBackground.STRONG to "80 %", WidgetBackground.SOFT to "60 %")
private val AccentLabels = mapOf(WidgetAccent.APP to "App accent", WidgetAccent.WALLPAPER to "Wallpaper")
private val BottomLabels = mapOf(WeekBottom.NEXT_ROUTINE to "Next routine", WeekBottom.QUICK_START to "Quick start", WeekBottom.NOTHING to "Nothing")
private val ViewLabels = mapOf(FigureViews.BOTH to "Front and back", FigureViews.FRONT to "Front", FigureViews.BACK to "Back")

/** Says when the routine or measurement a widget was set to no longer exists; null when nothing is missing. */
fun missingChoiceText(options: WidgetOptions, routines: List<NextRoutine>, measurements: List<MeasurementTypeEntity>): String? =
    when {
        options is StartOptions && options.routine is RoutineChoice.Fixed &&
            routines.none { it.id == (options.routine as RoutineChoice.Fixed).id } ->
            "The chosen routine was deleted. The widget starts the next routine."
        options is MeasurementOptions && options.typeId != null && measurements.none { it.id == options.typeId } ->
            "The chosen measurement was deleted. The widget shows body weight."
        else -> null
    }

/** The options as the widget falls back to them when a chosen routine or measurement is gone. */
private fun effective(options: WidgetOptions, routines: List<NextRoutine>, measurements: List<MeasurementTypeEntity>): WidgetOptions =
    when {
        missingChoiceText(options, routines, measurements) == null -> options
        options is StartOptions -> options.copy(routine = RoutineChoice.Next)
        options is MeasurementOptions -> options.copy(typeId = null)
        else -> options
    }

private fun WidgetOptions.withCommon(common: CommonOptions): WidgetOptions = when (this) {
    is WeekOptions -> copy(common = common)
    is StartOptions -> copy(common = common)
    is MuscleOptions -> copy(common = common)
    is LastWorkoutOptions -> copy(common = common)
    is MeasurementOptions -> copy(common = common)
}

/** The measurements a widget can show other than body weight, which is always offered first. */
private fun otherMeasurements(measurements: List<MeasurementTypeEntity>) = measurements.filter { bodyWeightUnit(it) == null }

/** "Like the app, solid, next routine": how a placed widget is set, for the Settings list. */
fun optionsSummary(options: WidgetOptions, routines: List<NextRoutine>, measurements: List<MeasurementTypeEntity>): String {
    val o = effective(options, routines, measurements)
    val own = when (o) {
        is WeekOptions -> BottomLabels.getValue(o.bottom).let { if (o.bottom == WeekBottom.NOTHING) "no bottom row" else it.lowercase() }
        is StartOptions -> when (val r = o.routine) {
            RoutineChoice.Next -> "next in order"
            RoutineChoice.Empty -> "empty workout"
            is RoutineChoice.Fixed -> routines.first { it.id == r.id }.name
        }
        is MuscleOptions -> "${o.days} days"
        is LastWorkoutOptions -> null
        is MeasurementOptions -> (measurements.firstOrNull { it.id == o.typeId }?.name ?: "Body weight") + ", ${o.days} days"
    }
    return listOfNotNull(ThemeLabels.getValue(o.common.theme), BackgroundLabels.getValue(o.common.background).lowercase(), own)
        .joinToString(", ")
}

/**
 * A widget's options: what it shows, then its colours. Opens when the widget is placed, from the
 * launcher's reconfigure, and from Settings. [wallpaperAvailable]: wallpaper colours exist (Android 12+).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetOptionsScreen(
    title: String,
    options: WidgetOptions,
    routines: List<NextRoutine>,
    measurements: List<MeasurementTypeEntity>,
    onSave: (WidgetOptions) -> Unit,
    onCancel: () -> Unit,
    wallpaperAvailable: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
) {
    val missing = remember(options) { missingChoiceText(options, routines, measurements) }
    var current by remember(options) { mutableStateOf(effective(options, routines, measurements)) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = "Close") } },
                title = { Text(title) },
                actions = { TextButton(onClick = { onSave(current) }) { Text("Save") } },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Dimens.xl),
        ) {
            // List rows bring their own 16 dp inset; everything else gets the screen padding.
            val inset = Modifier.padding(horizontal = Dimens.screen)
            missing?.let { Note(it, inset.padding(top = Dimens.s)) }
            when (val o = current) {
                is WeekOptions -> {
                    Choices("Bottom row", inset, WeekBottom.entries.map { it to BottomLabels.getValue(it) }, o.bottom) {
                        current = o.copy(bottom = it)
                    }
                    SwitchRow(
                        title = "Goal streak",
                        subtitle = "Weeks in a row that met your weekly goal",
                        checked = o.streak,
                        onChecked = { current = o.copy(streak = it) },
                    )
                }
                is StartOptions -> {
                    val choices = listOf(RoutineChoice.Next to "Next in order", RoutineChoice.Empty to "Empty workout") +
                        routines.map { RoutineChoice.Fixed(it.id) to it.name }
                    Choices("Routine", inset, choices, o.routine) { current = o.copy(routine = it) }
                }
                is MuscleOptions -> {
                    Choices("Period", inset, listOf(7 to "7 days", 30 to "30 days"), o.days) { current = o.copy(days = it) }
                    Choices("Figure", inset, FigureViews.entries.map { it to ViewLabels.getValue(it) }, o.views) {
                        current = o.copy(views = it)
                    }
                }
                is LastWorkoutOptions -> Unit
                is MeasurementOptions -> {
                    val choices = listOf<Pair<Long?, String>>(null to "Body weight") + otherMeasurements(measurements).map { it.id to it.name }
                    Choices("Measurement", inset, choices, o.typeId) { current = o.copy(typeId = it) }
                    Choices("Period", inset, listOf(30 to "30 days", 90 to "90 days"), o.days) { current = o.copy(days = it) }
                }
            }
            val common = current.common
            val themes = WidgetTheme.entries.filter { wallpaperAvailable || it != WidgetTheme.WALLPAPER }
            Choices("Theme", inset, themes.map { it to ThemeLabels.getValue(it) }, common.theme) {
                current = current.withCommon(common.copy(theme = it))
            }
            Choices("Background", inset, WidgetBackground.entries.map { it to BackgroundLabels.getValue(it) }, common.background) {
                current = current.withCommon(common.copy(background = it))
            }
            if (wallpaperAvailable) {
                Choices("Accent", inset, WidgetAccent.entries.map { it to AccentLabels.getValue(it) }, common.accent) {
                    current = current.withCommon(common.copy(accent = it))
                }
            }
            Note("At 80 % and 60 % the home screen shows through. It never gets clearer than 60 %, so text stays readable.", inset.padding(top = Dimens.l))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(title: String, inset: Modifier, choices: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    SectionHeader(title, inset)
    FlowRow(inset, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
        choices.forEach { (value, label) ->
            FilterChip(selected = value == selected, onClick = { onPick(value) }, label = { Text(label) })
        }
    }
}

@Composable
private fun Note(text: String, modifier: Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/** A widget on the home screen, as Settings lists it. */
data class PlacedWidget(val appWidgetId: Int, val kind: WidgetKind, val summary: String)

/** Xiaomi, Redmi and POCO phones run HyperOS or MIUI, which stop apps in the background unless allowed. */
fun isXiaomiFamily(manufacturer: String, brand: String): Boolean =
    listOf(manufacturer, brand).any { it.lowercase() in setOf("xiaomi", "redmi", "poco") }

/** Settings > Home screen widgets: the placed widgets with Edit, a way to add each kind, and the Xiaomi note. */
@Composable
fun WidgetSettingsSection(
    placed: List<PlacedWidget>,
    canPin: Boolean,
    xiaomi: Boolean,
    onEdit: (PlacedWidget) -> Unit,
    onAdd: (WidgetKind) -> Unit,
    onOpenAppSettings: () -> Unit,
    inset: Modifier = Modifier.padding(horizontal = Dimens.screen),
) {
    SectionHeader("Home screen widgets", inset)
    placed.forEach { widget ->
        ListItem(
            headlineContent = { Text(widget.kind.title) },
            supportingContent = { Text(widget.summary) },
            leadingContent = { Icon(Icons.Outlined.Widgets, contentDescription = null) },
            trailingContent = { TextButton(onClick = { onEdit(widget) }) { Text("Edit") } },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.clickable { onEdit(widget) },
        )
    }
    if (canPin) {
        WidgetKind.entries.forEach { kind ->
            LinkRow(Icons.Outlined.AddToHomeScreen, kind.title, "Add to home screen") { onAdd(kind) }
        }
    }
    if (xiaomi) {
        LinkRow(
            Icons.Outlined.BatteryAlert,
            "Open app settings",
            "Xiaomi phones stop apps in the background. Allow Autostart and set battery saver to No restrictions, so widgets stay up to date.",
            onOpenAppSettings,
        )
    }
    if (!canPin) Note("Long press the home screen, then Widgets, then Ironlog.", inset)
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** Every placed widget of the app with a summary of its options. */
suspend fun placedWidgets(context: Context, routines: List<NextRoutine>, measurements: List<MeasurementTypeEntity>): List<PlacedWidget> {
    val manager = AppWidgetManager.getInstance(context)
    val glance = GlanceAppWidgetManager(context)
    return WidgetKind.entries.flatMap { kind ->
        manager.getAppWidgetIds(ComponentName(context, kind.receiver())).map { id ->
            val options = runCatching { readOptions(context, glance.getGlanceIdBy(id), kind) }.getOrElse { kind.defaults() }
            PlacedWidget(id, kind, optionsSummary(options, routines, measurements))
        }
    }
}

/** The Settings section with its data: placed widgets (read again whenever Settings comes back). */
@Composable
fun WidgetSettings(inset: Modifier) {
    val context = LocalContext.current
    val c = (context.applicationContext as IronlogApp).container
    val routines by remember { c.routines.observeAll().map { list -> list.map { NextRoutine(it.routine.id, it.routine.name) } } }
        .collectAsStateWithLifecycle(emptyList())
    val types by remember { c.body.observeTypes() }.collectAsStateWithLifecycle(emptyList())
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumed++
        onPauseOrDispose { }
    }
    val placed by produceState(emptyList(), resumed, routines, types) { value = placedWidgets(context, routines, types) }
    val manager = remember { AppWidgetManager.getInstance(context) }
    WidgetSettingsSection(
        placed = placed,
        canPin = remember { manager.isRequestPinAppWidgetSupported },
        xiaomi = remember { isXiaomiFamily(Build.MANUFACTURER, Build.BRAND) },
        onEdit = { context.startActivity(Intent(context, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, it.appWidgetId)) },
        onAdd = { manager.requestPinAppWidget(ComponentName(context, it.receiver()), null, null) },
        onOpenAppSettings = {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        },
        inset = inset,
    )
}
