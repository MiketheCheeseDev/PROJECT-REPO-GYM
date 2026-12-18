package com.ironlog.app.ui.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.repo.NewRecord
import com.ironlog.app.domain.GoalProgress
import com.ironlog.app.domain.completedSetCount
import com.ironlog.app.domain.formatDuration
import com.ironlog.app.domain.formatGoalValue
import com.ironlog.app.domain.formatVolume
import com.ironlog.app.domain.goalTitle
import com.ironlog.app.domain.supersetLabels
import com.ironlog.app.domain.workoutVolumeKg
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.components.StatItem
import com.ironlog.app.ui.components.SupersetLabel
import com.ironlog.app.ui.components.TextInputDialog
import com.ironlog.app.ui.components.setTypeColor
import com.ironlog.app.ui.components.supersetBar
import com.ironlog.app.ui.exercises.formatDate
import com.ironlog.app.ui.exercises.setLine
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.theme.Dimens
import com.ironlog.app.ui.theme.Motion
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.ironlog.app.ui.components.dayAndClock
import com.ironlog.app.ui.components.rememberIs24Hour
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HistoryViewModel(c: AppContainer) : ViewModel() {
    val workouts: StateFlow<List<WorkoutWithExercises>?> =
        c.workouts.observeFinished().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy")

private fun monthOf(millis: Long): YearMonth = YearMonth.from(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(onOpenWorkout: (Long) -> Unit) {
    val vm = appViewModel { HistoryViewModel(it) }
    val workouts by vm.workouts.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("History") }) }) { padding ->
        val list = workouts ?: return@Scaffold
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                EmptyState(Icons.Outlined.History, "No workouts yet", "Finished workouts show up here.")
            }
            return@Scaffold
        }
        val byMonth = list.groupBy { monthOf(it.workout.startedAt) }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            byMonth.forEach { (month, inMonth) ->
                item(key = month.toString()) {
                    SectionHeader("${month.format(monthFormat)} · ${inMonth.size} ${if (inMonth.size == 1) "workout" else "workouts"}")
                }
                items(inMonth, key = { it.workout.id }) { w -> WorkoutCard(w) { onOpenWorkout(w.workout.id) } }
            }
        }
    }
}

@Composable
private fun WorkoutCard(w: WorkoutWithExercises, onClick: () -> Unit) {
    val unit = LocalSettings.current.unit
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(Dimens.l)) {
            Text(w.workout.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                dayAndClock(w.workout.startedAt, rememberIs24Hour()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth().padding(vertical = Dimens.m)) {
                StatItem("Time", formatDuration((w.workout.endedAt ?: w.workout.startedAt) - w.workout.startedAt), Modifier.weight(1f))
                StatItem("Volume", formatVolume(workoutVolumeKg(w), unit), Modifier.weight(1f))
                StatItem("Sets", completedSetCount(w).toString(), Modifier.weight(1f))
            }
            val exercises = w.orderedExercises
            exercises.take(MAX_LINES).forEach { e ->
                Text(
                    "${e.sets.count { it.done }} × ${e.exercise.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (exercises.size > MAX_LINES) {
                Text(
                    "and ${exercises.size - MAX_LINES} more",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val MAX_LINES = 4

class WorkoutDetailViewModel(private val c: AppContainer, private val workoutId: Long) : ViewModel() {
    val workout: StateFlow<WorkoutWithExercises?> =
        c.workouts.observeFull(workoutId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun records(w: WorkoutWithExercises): List<NewRecord> = c.workouts.newRecordsIn(w)

    /** Lift and body goals reached when this workout was finished. */
    suspend fun goalsReached(w: WorkoutWithExercises): List<GoalProgress> {
        val end = w.workout.endedAt ?: return emptyList()
        return c.goals.reachedBetween(w.workout.startedAt, end + ReachedWindow)
    }

    /** Position of this workout among all finished ones, for "Workout #12". */
    suspend fun number(w: WorkoutWithExercises): Int =
        c.workouts.countFinishedBefore(w.workout.startedAt) + 1

    fun saveAsRoutine(name: String, onDone: () -> Unit) = viewModelScope.launch {
        c.routines.createFromWorkout(workoutId, name)
        onDone()
    }

    suspend fun delete() = c.workouts.delete(workoutId)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDetailScreen(
    workoutId: Long,
    justFinished: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenExercise: (Long) -> Unit,
) {
    val vm = appViewModel { WorkoutDetailViewModel(it, workoutId) }
    val workout by vm.workout.collectAsStateWithLifecycle()
    val unit = LocalSettings.current.unit
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var saveAsRoutine by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text(if (justFinished) "Workout complete" else "Workout") },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Edit workout") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; onEdit() })
                            DropdownMenuItem(text = { Text("Save as routine") }, leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, null) }, onClick = { menu = false; saveAsRoutine = true })
                            DropdownMenuItem(
                                text = { Text("Delete workout", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; confirmDelete = true },
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val w = workout ?: return@Scaffold
        val records by produceState<List<NewRecord>?>(null, w) { value = vm.records(w) }
        val number by produceState<Int?>(null, w.workout.startedAt) { value = vm.number(w) }
        val goals by produceState(emptyList<GoalProgress>(), w, justFinished) { if (justFinished) value = vm.goalsReached(w) }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.xxl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            item {
                Column {
                    if (justFinished) {
                        Text(
                            number?.let { "Workout #$it done" } ?: "Workout done",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.size(Dimens.xs))
                    }
                    Text(w.workout.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        dayAndClock(w.workout.startedAt, rememberIs24Hour()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(Modifier.fillMaxWidth().padding(top = Dimens.m)) {
                        StatItem("Time", formatDuration((w.workout.endedAt ?: w.workout.startedAt) - w.workout.startedAt), Modifier.weight(1f))
                        StatItem("Volume", formatVolume(workoutVolumeKg(w), unit), Modifier.weight(1f))
                        StatItem("Sets", completedSetCount(w).toString(), Modifier.weight(1f))
                        StatItem("Records", records?.size?.toString() ?: "–", Modifier.weight(1f))
                    }
                    if (w.workout.notes.isNotBlank()) {
                        Text(w.workout.notes, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Dimens.m))
                    }
                }
            }
            records?.takeIf { it.isNotEmpty() }?.let { list ->
                item {
                    EnterStaggered(index = 0, animate = justFinished) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                            Column(Modifier.fillMaxWidth().padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                Text("New personal records", style = MaterialTheme.typography.titleSmall)
                                list.forEach { r ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.EmojiEvents,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(Dimens.iconSmall),
                                        )
                                        Spacer(Modifier.width(Dimens.s))
                                        Text("${r.exercise.name}: ${r.kind.label}", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (goals.isNotEmpty()) {
                item { EnterStaggered(index = 1, animate = justFinished) { GoalsReachedCard(goals) } }
            }
            val supersetLabels = supersetLabels(w.orderedExercises.map { it.workoutExercise.supersetId })
            itemsIndexed(w.orderedExercises, key = { _, e -> e.workoutExercise.id }) { index, e ->
                val superset = supersetLabels[index]
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.supersetBar(superset != null).padding(Dimens.l)) {
                        superset?.let { SupersetLabel(it) }
                        Text(
                            e.exercise.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onOpenExercise(e.exercise.id) },
                        )
                        if (e.workoutExercise.notes.isNotBlank()) {
                            Text(
                                e.workoutExercise.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.size(Dimens.s))
                        var n = 0
                        e.orderedSets.filter { it.done }.forEach { s ->
                            if (s.type != SetType.WARMUP) n++
                            val label = if (s.type == SetType.NORMAL) n.toString() else s.type.short
                            Row(Modifier.padding(vertical = Dimens.xs / 2)) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = setTypeColor(s.type).let {
                                        if (s.type == SetType.NORMAL) MaterialTheme.colorScheme.onSurfaceVariant else it
                                    },
                                    modifier = Modifier.width(Dimens.xl),
                                )
                                Text(setLine(e.exercise.type, s.weightKg, s.reps, s.durationSec, unit), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete workout?",
            text = "This workout and its sets will be deleted for good.",
            confirmLabel = "Delete",
            onConfirm = { scope.launchUi { vm.delete(); onBack() } },
            onDismiss = { confirmDelete = false },
        )
    }
    if (saveAsRoutine) {
        TextInputDialog(
            title = "Save as routine",
            initial = workout?.workout?.name.orEmpty(),
            label = "Routine name",
            confirmLabel = "Save",
            onConfirm = { name -> vm.saveAsRoutine(name) { scope.launchUi { snackbar.showSnackbar("Routine saved") } } },
            onDismiss = { saveAsRoutine = false },
        )
    }
}

/** Goals are marked reached a moment after the workout ends; this covers the gap. */
private const val ReachedWindow = 10 * 60 * 1000L

@Composable
private fun GoalsReachedCard(goals: List<GoalProgress>) {
    val unit = LocalSettings.current.unit
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            Text(if (goals.size == 1) "Goal reached" else "Goals reached", style = MaterialTheme.typography.titleSmall)
            goals.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Flag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(Dimens.iconSmall),
                    )
                    Spacer(Modifier.width(Dimens.s))
                    Text("${goalTitle(p)}: ${formatGoalValue(p, p.goal.target, unit)}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Cards on the summary of a just-finished workout fade and scale in, one after another. */
@Composable
private fun EnterStaggered(index: Int, animate: Boolean, content: @Composable () -> Unit) {
    val visible = remember { MutableTransitionState(!animate) }.apply { targetState = true }
    val spec = tween<Float>(Motion.SHORT, delayMillis = index * Motion.STAGGER)
    AnimatedVisibility(visibleState = visible, enter = fadeIn(spec) + scaleIn(spec, initialScale = 0.9f)) { content() }
}
