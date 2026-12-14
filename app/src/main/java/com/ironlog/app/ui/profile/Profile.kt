package com.ironlog.app.ui.profile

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.backup.BackupException
import com.ironlog.app.data.model.Accent
import com.ironlog.app.data.model.ThemeMode
import com.ironlog.app.data.model.WeightUnit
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
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.components.BarChart
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.RestTimePickerDialog
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.components.StatItem
import com.ironlog.app.ui.theme.Dimens
import com.ironlog.app.ui.theme.color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class ProfileStats(
    val workouts: Int,
    val totalVolumeKg: Double,
    val totalMillis: Long,
    val streakWeeks: Int,
    val weeks: List<WeekCount>,
)

class ProfileViewModel(c: AppContainer) : ViewModel() {
    val stats: StateFlow<ProfileStats?> = c.workouts.observeFinished().map { list ->
        val points = list.map { WorkoutPoint(it.workout.startedAt, workoutVolumeKg(it)) }
        ProfileStats(
            workouts = list.size,
            totalVolumeKg = points.sumOf { it.volumeKg },
            totalMillis = list.sumOf { (it.workout.endedAt ?: it.workout.startedAt) - it.workout.startedAt },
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
fun ProfileScreen(onOpenSettings: () -> Unit) {
    val vm = appViewModel { ProfileViewModel(it) }
    val stats by vm.stats.collectAsStateWithLifecycle()
    val unit = LocalSettings.current.unit
    var showVolume by remember { mutableStateOf(false) }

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
                StatsCard {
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
                SectionHeader("Last 12 weeks")
                StatsCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        FilterChip(selected = !showVolume, onClick = { showVolume = false }, label = { Text("Workouts") })
                        FilterChip(selected = showVolume, onClick = { showVolume = true }, label = { Text("Volume") })
                    }
                    val values = s.weeks.map { if (showVolume) kgToUnit(it.volumeKg, unit) else it.workouts.toDouble() }
                    val labels = s.weeks.mapIndexed { i, w -> if (i % 3 == 2 || i == s.weeks.lastIndex) w.weekStart.format(weekLabel) else "" }
                    BarChart(
                        values = values,
                        labels = labels,
                        formatTop = { v ->
                            if (showVolume) {
                                if (v >= 1000) "${formatDecimal(v / 1000, 1)}k" else formatDecimal(v, 0)
                            } else {
                                v.toInt().toString()
                            }
                        },
                        modifier = Modifier.padding(top = Dimens.m),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Dimens.l)) { content() }
    }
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

    suspend fun export(context: android.content.Context, uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext "Could not write the file"
            val summary = c.backup.export(out)
            "Backup saved: ${summary.workouts} workouts, ${summary.routines} routines"
        } catch (e: Exception) {
            "Backup failed: ${e.message ?: "unknown error"}"
        }
    }

    suspend fun import(context: android.content.Context, uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext "Could not read the file"
            val summary = c.backup.import(input)
            c.restTimer.skip()
            "Restored ${summary.workouts} workouts, ${summary.routines} routines"
        } catch (e: BackupException) {
            e.message ?: "Not a backup file"
        } catch (e: Exception) {
            "Restore failed: ${e.message ?: "unknown error"}"
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val vm = appViewModel { SettingsViewModel(it) }
    val settings = LocalSettings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var pickRest by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    var exactAllowed by remember { mutableStateOf(RestTimer.canScheduleExact(context)) }
    LifecycleResumeEffect(Unit) {
        exactAllowed = RestTimer.canScheduleExact(context)
        onPauseOrDispose { }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launchUi { snackbar.showSnackbar(vm.export(context, uri)) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingImport = uri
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

            SectionHeader("Your data", inset)
            ListItem(
                headlineContent = { Text("Export backup") },
                supportingContent = { Text("Save all workouts, routines and exercises to a file") },
                leadingContent = { Icon(Icons.Outlined.FileUpload, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable { exportLauncher.launch("ironlog-backup-${LocalDate.now()}.json") },
            )
            ListItem(
                headlineContent = { Text("Restore backup") },
                supportingContent = { Text("Replace everything in the app with a backup file") },
                leadingContent = { Icon(Icons.Outlined.FileDownload, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable { importLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
            )

            SectionHeader("About", inset)
            Text(
                "Ironlog ${appVersion(context)}. Your data stays on this phone.",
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

/** Eight swatches fit on one line of a 360 dp wide phone. */
private val SwatchSize = 36.dp

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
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
