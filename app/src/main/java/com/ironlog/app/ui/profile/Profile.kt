package com.ironlog.app.ui.profile

import androidx.compose.material.icons.outlined.History
import com.ironlog.app.data.backup.previewText
import com.ironlog.app.data.backup.parseHistory
import com.ironlog.app.data.backup.ImportedHistory
import com.ironlog.app.data.backup.ImportPreview
import com.ironlog.app.data.backup.ImportException
import com.ironlog.app.data.backup.HistoryImporter
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.backup.BackupException
import com.ironlog.app.data.backup.BackupSummary
import com.ironlog.app.data.backup.workoutsCsv
import com.ironlog.app.data.model.Accent
import com.ironlog.app.data.model.ThemeMode
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.settings.standardPlates
import com.ironlog.app.domain.WeekCount
import com.ironlog.app.domain.WorkoutPoint
import com.ironlog.app.domain.formatDecimal
import com.ironlog.app.domain.formatDuration
import com.ironlog.app.domain.formatSeconds
import com.ironlog.app.domain.formatVolume
import com.ironlog.app.domain.kgToUnit
import com.ironlog.app.domain.weekStreak
import com.ironlog.app.domain.weeklyCounts
import com.ironlog.app.domain.workoutVolumeKg
import com.ironlog.app.timer.RestTimer
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.coach.CoachSettingsSection
import com.ironlog.app.ui.health.HealthSettingsSection
import com.ironlog.app.ui.widgets.WidgetSettings
import com.ironlog.app.ui.components.BarChart
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.NumberInputDialog
import com.ironlog.app.ui.components.RestTimePickerDialog
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.components.StatItem
import com.ironlog.app.ui.components.SurfaceCard
import com.ironlog.app.ui.goals.GoalsCard
import com.ironlog.app.ui.goals.RanksCard
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.theme.Dimens
import com.ironlog.app.ui.theme.color
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ProfileStats(
    val workouts: Int,
    val totalVolumeKg: Double,
    val totalMillis: Long,
    val streakWeeks: Int,
    val weeks: List<WeekCount>,
)

class ProfileViewModel(c: AppContainer) : ViewModel() {
    val stats: StateFlow<ProfileStats?> = c.workouts.observeFinished().map { list ->
        val points = list.map {
            val millis = ((it.workout.endedAt ?: it.workout.startedAt) - it.workout.startedAt).coerceAtLeast(0)
            WorkoutPoint(it.workout.startedAt, workoutVolumeKg(it), millis)
        }
        ProfileStats(
            workouts = list.size,
            totalVolumeKg = points.sumOf { it.volumeKg },
            totalMillis = points.sumOf { it.millis },
            streakWeeks = weekStreak(points),
            weeks = weeklyCounts(points, WEEKS),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private companion object {
        const val WEEKS = 12
    }
}

private val weekLabel = DateTimeFormatter.ofPattern("d.M")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onOpenSettings: () -> Unit,
    onOpenStatistics: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenCoach: () -> Unit,
    onOpenGoals: () -> Unit,
    onAddGoal: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    onOpenRanks: () -> Unit,
) {
    val vm = appViewModel { ProfileViewModel(it) }
    val stats by vm.stats.collectAsStateWithLifecycle()
    val unit = LocalSettings.current.unit
    var metric by rememberSaveable { mutableStateOf(WeekMetric.WORKOUTS) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Profile") },
                actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") } },
            )
        },
    ) { padding ->
        val s = stats ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            item {
                SurfaceCard {
                    Row(Modifier.fillMaxWidth()) {
                        StatItem("Workouts", s.workouts.toString(), Modifier.weight(1f))
                        StatItem("Week streak", s.streakWeeks.toString(), Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = Dimens.m)) {
                        StatItem("Total volume", formatVolume(s.totalVolumeKg, unit), Modifier.weight(1f))
                        StatItem("Time trained", formatDuration(s.totalMillis), Modifier.weight(1f))
                    }
                }
            }
            item {
                ProfileLink(Icons.Outlined.BarChart, "Statistics", "Muscles trained, totals and records", onOpenStatistics)
            }
            item {
                ProfileLink(Icons.Outlined.CalendarMonth, "Calendar", "Every day you trained", onOpenCalendar)
            }
            item {
                ProfileLink(Icons.Outlined.Forum, "Coach", "Ask about your training", onOpenCoach)
            }
            item { GoalsCard(onOpenAll = onOpenGoals, onAdd = onAddGoal, onOpen = onOpenGoal) }
            item { RanksCard(onOpen = onOpenRanks) }
            item {
                SectionHeader("Last 12 weeks")
                SurfaceCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        WeekMetric.entries.forEach { m ->
                            FilterChip(selected = metric == m, onClick = { metric = m }, label = { Text(m.label) })
                        }
                    }
                    val values = s.weeks.map {
                        when (metric) {
                            WeekMetric.WORKOUTS -> it.workouts.toDouble()
                            WeekMetric.VOLUME -> kgToUnit(it.volumeKg, unit)
                            WeekMetric.DURATION -> it.millis / MillisPerHour
                        }
                    }
                    val labels = s.weeks.mapIndexed { i, w -> if (i % 3 == 2 || i == s.weeks.lastIndex) w.weekStart.format(weekLabel) else "" }
                    BarChart(
                        values = values,
                        labels = labels,
                        formatTop = { v ->
                            when (metric) {
                                WeekMetric.WORKOUTS -> v.toInt().toString()
                                WeekMetric.VOLUME -> if (v >= 1000) "${formatDecimal(v / 1000, 1)}k" else formatDecimal(v, 0)
                                WeekMetric.DURATION -> "${formatDecimal(v, 1)}h"
                            }
                        },
                        modifier = Modifier.padding(top = Dimens.m),
                    )
                }
            }
        }
    }
}

private enum class WeekMetric(val label: String) { WORKOUTS("Workouts"), VOLUME("Volume"), DURATION("Hours") }

private const val MillisPerHour = 3_600_000.0

@Composable
private fun ProfileLink(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick),
    )
}

// ---- Settings ----

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    fun setUnit(v: WeightUnit) = viewModelScope.launch { c.settings.setUnit(v) }
    fun setTheme(v: ThemeMode) = viewModelScope.launch { c.settings.setThemeMode(v) }
    fun setAccent(v: Accent) = viewModelScope.launch { c.settings.setAccent(v) }
    fun setDynamic(v: Boolean) = viewModelScope.launch { c.settings.setDynamicColor(v) }
    fun setDefaultRest(v: Int) = viewModelScope.launch { c.settings.setDefaultRest(v) }
    fun setRestEnabled(v: Boolean) = viewModelScope.launch { c.settings.setRestTimerEnabled(v) }
    fun setKeepScreenOn(v: Boolean) = viewModelScope.launch { c.settings.setKeepScreenOn(v) }
    fun setShowTargets(v: Boolean) = viewModelScope.launch { c.settings.setShowTargets(v) }
    fun setBar(unit: WeightUnit, v: Double) = viewModelScope.launch { c.settings.setBar(unit, v) }
    fun setPlates(unit: WeightUnit, v: List<Double>) = viewModelScope.launch { c.settings.setPlates(unit, v) }

    suspend fun exportCsv(context: android.content.Context, uri: Uri, unit: WeightUnit): String = withContext(Dispatchers.IO) {
        try {
            val workouts = c.workouts.observeFinished().first()
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext "Could not write the file"
            out.bufferedWriter(Charsets.UTF_8).use { it.write(workoutsCsv(workouts, unit)) }
            "Exported ${workouts.size} workouts"
        } catch (e: Exception) {
            "Export failed: ${e.message ?: "unknown error"}"
        }
    }

    suspend fun export(context: android.content.Context, uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext "Could not write the file"
            val summary = c.backup.export(out)
            "Backup saved: ${summary.describe()}"
        } catch (e: Exception) {
            "Backup failed: ${e.message ?: "unknown error"}"
        }
    }

    /** Reads a Hevy or Strong export; weights without a unit in the file are read in [unit]. */
    suspend fun readHistory(context: android.content.Context, uri: Uri, unit: WeightUnit): HistoryRead = withContext(Dispatchers.IO) {
        try {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                ?: return@withContext HistoryRead.Failed("Could not read the file")
            val history = parseHistory(text, unit)
            val preview = HistoryImporter(c.database).preview(history)
            if (preview.workouts == 0) {
                val n = preview.alreadyHere
                HistoryRead.Failed(
                    if (n == 0) "The file has no workouts"
                    else "Nothing new to import: the ${if (n == 1) "1 workout" else "$n workouts"} in the file ${if (n == 1) "is" else "are"} already here",
                )
            } else {
                HistoryRead.Ready(history, preview)
            }
        } catch (e: ImportException) {
            HistoryRead.Failed(e.message ?: "Not a Hevy or Strong export")
        } catch (e: Exception) {
            HistoryRead.Failed("Import failed: ${e.message ?: "unknown error"}")
        }
    }

    suspend fun importHistory(history: ImportedHistory): String = withContext(Dispatchers.IO) {
        try {
            val n = HistoryImporter(c.database).import(history)
            "Imported ${if (n == 1) "1 workout" else "$n workouts"} from ${history.source.label}"
        } catch (e: Exception) {
            "Import failed: ${e.message ?: "unknown error"}"
        }
    }

    suspend fun import(context: android.content.Context, uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext "Could not read the file"
            val summary = c.backup.import(input)
            c.restTimer.skip()
            "Restored ${summary.describe()}"
        } catch (e: BackupException) {
            e.message ?: "Not a backup file"
        } catch (e: Exception) {
            "Restore failed: ${e.message ?: "unknown error"}"
        }
    }
}

/** A picked Hevy or Strong file: ready to import with its preview, or why it cannot be. */
sealed interface HistoryRead {
    data class Ready(val history: ImportedHistory, val preview: ImportPreview) : HistoryRead
    data class Failed(val message: String) : HistoryRead
}

private fun BackupSummary.describe(): String = buildList {
    add("$workouts workouts")
    add("$routines routines")
    if (measurements > 0) add("$measurements measurements")
    if (photos > 0) add("$photos photos")
}.joinToString()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val vm = appViewModel { SettingsViewModel(it) }
    val settings = LocalSettings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var pickRest by remember { mutableStateOf(false) }
    var editBar by remember { mutableStateOf(false) }
    var editPlates by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    var exactAllowed by remember { mutableStateOf(RestTimer.canScheduleExact(context)) }
    LifecycleResumeEffect(Unit) {
        exactAllowed = RestTimer.canScheduleExact(context)
        onPauseOrDispose { }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launchUi { snackbar.showSnackbar(vm.export(context, uri)) }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launchUi { snackbar.showSnackbar(vm.exportCsv(context, uri, settings.unit)) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingImport = uri
    }
    var pendingHistory by remember { mutableStateOf<HistoryRead.Ready?>(null) }
    val historyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launchUi {
            when (val read = vm.readHistory(context, uri, settings.unit)) {
                is HistoryRead.Ready -> pendingHistory = read
                is HistoryRead.Failed -> snackbar.showSnackbar(read.message)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text("Settings") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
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
            SectionHeader("Units", inset)
            SingleChoiceSegmentedButtonRow(inset.fillMaxWidth()) {
                WeightUnit.entries.forEachIndexed { i, u ->
                    SegmentedButton(
                        selected = settings.unit == u,
                        onClick = { vm.setUnit(u) },
                        shape = SegmentedButtonDefaults.itemShape(i, WeightUnit.entries.size),
                    ) { Text(u.label) }
                }
            }

            SectionHeader("Appearance", inset)
            SingleChoiceSegmentedButtonRow(inset.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = settings.themeMode == m,
                        onClick = { vm.setTheme(m) },
                        shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                    ) { Text(m.label) }
                }
            }
            Text(
                "Accent colour",
                style = MaterialTheme.typography.bodyLarge,
                modifier = inset.padding(top = Dimens.l, bottom = Dimens.s),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
                modifier = inset,
            ) {
                Accent.entries.forEach { a ->
                    val selected = settings.accent == a && !settings.dynamicColor
                    Box(
                        modifier = Modifier
                            .size(SwatchSize)
                            .clip(CircleShape)
                            .background(a.color())
                            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .clickable {
                                vm.setAccent(a)
                                if (settings.dynamicColor) vm.setDynamic(false)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Icon(Icons.Filled.Check, contentDescription = a.label, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SwitchRow(
                    title = "Colours from wallpaper",
                    subtitle = "Use Android's dynamic colours instead of the accent",
                    checked = settings.dynamicColor,
                    onChecked = vm::setDynamic,
                )
            }

            SectionHeader("Workout", inset)
            SwitchRow(
                title = "Rest timer",
                subtitle = "Start a countdown when you tick a set",
                checked = settings.restTimerEnabled,
                onChecked = vm::setRestEnabled,
            )
            ListItem(
                headlineContent = { Text("Default rest time") },
                supportingContent = { Text(formatSeconds(settings.defaultRestSeconds)) },
                leadingContent = { Icon(Icons.Outlined.Timer, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable { pickRest = true },
            )
            SwitchRow(
                title = "Keep screen on",
                subtitle = "While a workout is running",
                checked = settings.keepScreenOn,
                onChecked = vm::setKeepScreenOn,
            )
            SwitchRow(
                title = "Show targets",
                subtitle = "A suggested weight and reps for each lift, from your last sessions",
                checked = settings.showTargets,
                onChecked = vm::setShowTargets,
            )
            if (!exactAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ListItem(
                    headlineContent = { Text("Allow exact alarms") },
                    supportingContent = { Text("So the \"rest over\" alert is on time while the phone sleeps") },
                    leadingContent = { Icon(Icons.Outlined.Alarm, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.clickable {
                        context.startActivity(
                            Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                        )
                    },
                )
            }

            SectionHeader("Plate calculator", inset)
            ListItem(
                headlineContent = { Text("Bar weight") },
                supportingContent = { Text("${formatDecimal(settings.barFor(settings.unit))} ${settings.unit.label}") },
                leadingContent = { Icon(Icons.Outlined.FitnessCenter, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable { editBar = true },
            )
            ListItem(
                headlineContent = { Text("Plates you have") },
                supportingContent = { Text(settings.platesFor(settings.unit).joinToString { formatDecimal(it) } + " ${settings.unit.label}") },
                leadingContent = { Icon(Icons.Outlined.Calculate, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable { editPlates = true },
            )

            SectionHeader("Your data", inset)
            ListItem(
                headlineContent = { Text("Export backup") },
                supportingContent = { Text("Workouts, routines, exercises, measurements and progress photos in one zip file") },
                leadingContent = { Icon(Icons.Outlined.FileUpload, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable { exportLauncher.launch("ironlog-backup-${LocalDate.now()}.zip") },
            )
            ListItem(
                headlineContent = { Text("Restore backup") },
                supportingContent = { Text("Replace everything in the app with a backup file") },
                leadingContent = { Icon(Icons.Outlined.FileDownload, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable {
                    importLauncher.launch(arrayOf("application/zip", "application/json", "application/octet-stream", "text/plain"))
                },
            )
            ListItem(
                headlineContent = { Text("Export workouts as CSV") },
                supportingContent = { Text("One row per set, for spreadsheets. Cannot be restored.") },
                leadingContent = { Icon(Icons.Outlined.TableChart, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable { csvLauncher.launch("ironlog-workouts-${LocalDate.now()}.csv") },
            )
            ListItem(
                headlineContent = { Text("Import from Hevy or Strong") },
                supportingContent = { Text("Adds the workouts from their CSV export. Nothing here is replaced.") },
                leadingContent = { Icon(Icons.Outlined.History, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable {
                    historyLauncher.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
                },
            )

            HealthSettingsSection(inset, snackbar)

            WidgetSettings(inset)

            CoachSettingsSection(inset)

            SectionHeader("About", inset)
            Text(
                "Ironlog ${appVersion(context)}. Your data stays on this phone, except what you send to the coach " +
                    "when you ask it a question. Progress photos are never part of Android's automatic Google backup; " +
                    "only a backup file you export yourself contains them.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = inset,
            )
        }
    }

    if (pickRest) {
        RestTimePickerDialog(
            current = settings.defaultRestSeconds,
            defaultSeconds = settings.defaultRestSeconds,
            allowDefault = false,
            allowOff = false,
            onPick = { it?.let(vm::setDefaultRest) },
            onDismiss = { pickRest = false },
        )
    }
    if (editBar) {
        NumberInputDialog(
            title = "Bar weight",
            initial = settings.barFor(settings.unit),
            suffix = settings.unit.label,
            text = "Used by the plate calculator. You can still change it for a single lift there.",
            onConfirm = { vm.setBar(settings.unit, it) },
            onDismiss = { editBar = false },
        )
    }
    if (editPlates) {
        PlatesDialog(
            unit = settings.unit,
            current = settings.platesFor(settings.unit),
            onSave = { vm.setPlates(settings.unit, it) },
            onDismiss = { editPlates = false },
        )
    }
    pendingHistory?.let { read ->
        ConfirmDialog(
            title = "Import from ${read.preview.source.label}?",
            text = previewText(read.preview, read.history.assumedUnit),
            confirmLabel = "Import",
            onConfirm = { scope.launchUi { snackbar.showSnackbar(vm.importHistory(read.history)) } },
            onDismiss = { pendingHistory = null },
        )
    }
    pendingImport?.let { uri ->
        ConfirmDialog(
            title = "Restore backup?",
            text = "Everything currently in the app is replaced by the backup. Export a backup first if you want to keep it.",
            confirmLabel = "Restore",
            onConfirm = { scope.launchUi { snackbar.showSnackbar(vm.import(context, uri)) } },
            onDismiss = { pendingImport = null },
        )
    }
}

/** Tick the plate sizes your gym has. Sizes not in the standard list can be added. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlatesDialog(unit: WeightUnit, current: List<Double>, onSave: (List<Double>) -> Unit, onDismiss: () -> Unit) {
    val chosen = remember { current.toMutableStateList() }
    val offered = remember { (standardPlates(unit) + current).distinct().sortedDescending().toMutableStateList() }
    var addOther by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Plates you have") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                offered.forEach { plate ->
                    FilterChip(
                        selected = plate in chosen,
                        onClick = { if (plate in chosen) chosen.remove(plate) else chosen.add(plate) },
                        label = { Text("${formatDecimal(plate)} ${unit.label}") },
                    )
                }
                AssistChip(onClick = { addOther = true }, label = { Text("Other") }, leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) })
            }
        },
        confirmButton = {
            TextButton(enabled = chosen.isNotEmpty(), onClick = { onSave(chosen.sortedDescending()); onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (addOther) {
        NumberInputDialog(
            title = "Other plate",
            initial = null,
            suffix = unit.label,
            confirmLabel = "Add",
            onConfirm = { w ->
                if (w > 0) {
                    if (w !in offered) {
                        offered.add(w)
                        offered.sortDescending()
                    }
                    if (w !in chosen) chosen.add(w)
                }
            },
            onDismiss = { addOther = false },
        )
    }
}

/** Eight swatches fit on one line of a 360 dp wide phone. */
private val SwatchSize = 36.dp

/** A settings row with a switch; the whole row toggles it. Also used by sections in their own files. */
@Composable
internal fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChecked) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickable { onChecked(!checked) },
    )
}

private fun appVersion(context: android.content.Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
} catch (_: Exception) {
    ""
}
