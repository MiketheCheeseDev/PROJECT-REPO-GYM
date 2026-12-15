package com.ironlog.app.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.RoutineWithExercises
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.model.GoalKind
import com.ironlog.app.domain.GoalProgress
import com.ironlog.app.domain.ThisWeek
import com.ironlog.app.domain.WeekDay
import com.ironlog.app.domain.thisWeek
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import java.time.format.TextStyle as DayNameStyle

class WorkoutHomeViewModel(private val c: AppContainer) : ViewModel() {
    val routines: StateFlow<List<RoutineWithExercises>?> =
        c.routines.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val active: StateFlow<WorkoutEntity?> =
        c.workouts.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** This week's days and workout count, for the header. */
    val week: StateFlow<ThisWeek?> = c.workouts.observeFinishedStarts()
        .map { thisWeek(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The weekly workout goal, when one is set. */
    val weekly: StateFlow<GoalProgress?> = c.goals.observeProgress()
        .map { list -> list.firstOrNull { it.goal.kind == GoalKind.WEEKLY_WORKOUTS } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun startEmpty(): Long = c.workouts.startEmpty()
    suspend fun startRoutine(id: Long): Long = c.workouts.startFromRoutine(id)
    suspend fun discardActive() {
        c.workouts.getActive()?.let { c.workouts.delete(it.id) }
        c.restTimer.skip()
    }

    fun duplicate(id: Long) = viewModelScope.launch { c.routines.duplicate(id) }
    fun delete(id: Long) = viewModelScope.launch { c.routines.delete(id) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutHomeScreen(onOpenWorkout: (Long) -> Unit, onEditRoutine: (Long?) -> Unit) {
    val vm = appViewModel { WorkoutHomeViewModel(it) }
    val routines by vm.routines.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val weekly by vm.weekly.collectAsStateWithLifecycle()
    val week by vm.week.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // What to start once the user has decided about the workout already running.
    var pendingStart by remember { mutableStateOf<(suspend () -> Long)?>(null) }
    var routineToDelete by remember { mutableStateOf<RoutineWithExercises?>(null) }

    fun start(action: suspend () -> Long) {
        if (active != null) pendingStart = action
        else scope.launchUi { onOpenWorkout(action()) }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Workout") }) }) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            week?.let { w -> item(key = "week") { WeekHeader(w, weekly) } }
            item { SectionHeader("Quick start") }
            item {
                Button(onClick = { start(vm::startEmpty) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.size(Dimens.s))
                    Text("Start empty workout")
                }
            }
            item {
                SectionHeader("Routines") {
                    TextButton(onClick = { onEditRoutine(null) }) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(Dimens.iconSmall))
                        Spacer(Modifier.size(Dimens.xs))
                        Text("New routine")
                    }
                }
            }
            val list = routines
            if (list != null && list.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.AutoMirrored.Outlined.ListAlt,
                        title = "No routines yet",
                        text = "Save the workouts you repeat as routines and start them in one tap.",
                    )
                }
            }
            items(list.orEmpty(), key = { it.routine.id }) { routine ->
                RoutineCard(
                    routine = routine,
                    onStart = { start { vm.startRoutine(routine.routine.id) } },
                    onEdit = { onEditRoutine(routine.routine.id) },
                    onDuplicate = { vm.duplicate(routine.routine.id) },
                    onDelete = { routineToDelete = routine },
                )
            }
        }
    }

    pendingStart?.let { action ->
        ConfirmDialog(
            title = "Workout in progress",
            text = "You already have a workout running. Discard it and start a new one?",
            confirmLabel = "Discard and start",
            dismissLabel = "Cancel",
            onConfirm = {
                scope.launchUi {
                    vm.discardActive()
                    onOpenWorkout(action())
                }
            },
            onDismiss = { pendingStart = null },
        )
    }
    routineToDelete?.let { routine ->
        ConfirmDialog(
            title = "Delete routine?",
            text = "\"${routine.routine.name}\" will be deleted. Your workout history stays.",
            confirmLabel = "Delete",
            onConfirm = { vm.delete(routine.routine.id) },
            onDismiss = { routineToDelete = null },
        )
    }
}

@Composable
private fun RoutineCard(
    routine: RoutineWithExercises,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = Dimens.l, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.l)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    routine.routine.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                            onClick = { menu = false; onEdit() },
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate") },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                            onClick = { menu = false; onDuplicate() },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onDelete() },
                        )
                    }
                }
            }
            val names = routine.orderedExercises.joinToString(", ") { it.exercise.name }
            Text(
                names.ifEmpty { "No exercises yet" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = Dimens.m),
            )
            Spacer(Modifier.size(Dimens.m))
            FilledTonalButton(onClick = onStart, modifier = Modifier.fillMaxWidth().padding(end = Dimens.m)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.size(Dimens.s))
                Text("Start routine")
            }
        }
    }
}

/**
 * The first thing on the home screen: workouts this week as a big number, and the seven days with
 * the trained ones filled. Sits on the page, not in a card, so it reads as the screen's headline.
 */
@Composable
private fun WeekHeader(week: ThisWeek, goal: GoalProgress?, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(bottom = Dimens.s)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(week.workouts.toString(), style = MaterialTheme.typography.displayMedium)
            Spacer(Modifier.size(Dimens.m))
            Column {
                Text(
                    if (week.workouts == 1) "workout this week" else "workouts this week",
                    style = MaterialTheme.typography.titleMedium,
                )
                goal?.let {
                    Text(
                        weekGoalLine(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (it.reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.size(Dimens.m))
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
            week.days.forEach { DayCell(it, Modifier.weight(1f)) }
        }
    }
}

/** "Goal 4 a week, 3 week streak" or "Weekly goal reached". */
private fun weekGoalLine(p: GoalProgress): String {
    if (p.reached) return "Weekly goal of ${p.goal.target.toInt()} reached"
    val base = "Goal ${p.goal.target.toInt()} a week"
    return if (p.streak > 0) "$base, ${p.streak} week streak" else base
}

/** Outline that marks today in the week strip. */
private val TodayRing = 2.dp

@Composable
private fun DayCell(day: WeekDay, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val name = day.date.dayOfWeek.getDisplayName(DayNameStyle.FULL, Locale.getDefault())
    val state = when {
        day.trained -> "trained"
        day.isToday -> "today"
        day.isFuture -> "coming up"
        else -> "rest day"
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(Dimens.weekDay)
            .clip(shape)
            .background(
                when {
                    day.trained -> colors.primary
                    day.isFuture -> colors.surfaceContainerLow
                    else -> colors.surfaceContainer
                },
            )
            .then(if (day.isToday && !day.trained) Modifier.border(TodayRing, colors.primary, shape) else Modifier)
            .semantics { contentDescription = "$name, $state" },
    ) {
        Text(
            day.date.dayOfWeek.getDisplayName(DayNameStyle.NARROW, Locale.getDefault()),
            style = MaterialTheme.typography.labelLarge,
            color = when {
                day.trained -> colors.onPrimary
                day.isToday -> colors.onSurface
                day.isFuture -> colors.onSurfaceVariant.copy(alpha = 0.6f)
                else -> colors.onSurfaceVariant
            },
        )
    }
}

