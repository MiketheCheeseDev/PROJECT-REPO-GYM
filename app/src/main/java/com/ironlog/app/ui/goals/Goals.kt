package com.ironlog.app.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.model.GoalKind
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.GoalProgress
import com.ironlog.app.domain.RecordKind
import com.ironlog.app.domain.formatDecimal
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.components.SurfaceCard
import com.ironlog.app.ui.exercises.formatDate
import com.ironlog.app.ui.exercises.formatRecordValue
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.format.DateTimeFormatter

class GoalsViewModel(c: AppContainer) : ViewModel() {
    val progress: StateFlow<List<GoalProgress>?> = c.goals.observeProgress()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** A goal's target or current value with its unit: "100 kg", "12 reps", "1:30", "80 cm", "3". */
fun formatGoalValue(p: GoalProgress, value: Double, unit: WeightUnit): String = when (p.goal.kind) {
    GoalKind.WEEKLY_WORKOUTS -> value.toInt().toString()
    GoalKind.LIFT -> formatRecordValue(p.goal.recordKind ?: RecordKind.HEAVIEST, value, unit)
    GoalKind.MEASUREMENT -> "${formatDecimal(value, 1)} ${p.unit}".trim()
}

fun goalTitle(p: GoalProgress): String = when (p.goal.kind) {
    GoalKind.WEEKLY_WORKOUTS -> "Workouts per week"
    GoalKind.LIFT -> p.subject
    GoalKind.MEASUREMENT -> p.subject
}

/** "2 of 3 this week · 4 week streak", "Heaviest weight 92.5 kg of 100 kg", "84 cm, target 80 cm". */
fun goalDetail(p: GoalProgress, unit: WeightUnit): String = when (p.goal.kind) {
    GoalKind.WEEKLY_WORKOUTS -> {
        val count = "${(p.current ?: 0.0).toInt()} of ${p.goal.target.toInt()} this week"
        if (p.streak > 0) "$count · ${p.streak} week streak" else count
    }
    GoalKind.LIFT -> {
        val kind = p.goal.recordKind ?: RecordKind.HEAVIEST
        val now = p.current?.let { formatGoalValue(p, it, unit) } ?: "no sets yet"
        "${kind.label}: $now, target ${formatGoalValue(p, p.goal.target, unit)}"
    }
    GoalKind.MEASUREMENT -> {
        val now = p.current?.let { formatGoalValue(p, it, unit) } ?: "–"
        "Now $now, target ${formatGoalValue(p, p.goal.target, unit)}"
    }
}

private val shortDay = DateTimeFormatter.ofPattern("d MMM")

/** Deadline or result line, or null when there is nothing to say. */
@Composable
private fun GoalStatus(p: GoalProgress) {
    val (text, error) = when {
        p.goal.kind == GoalKind.WEEKLY_WORKOUTS -> (if (p.reached) "Done this week" else null) to false
        p.goal.achievedAt != null -> "Reached ${formatDate(p.goal.achievedAt, shortDay)}" to false
        p.reached -> "Reached" to false
        p.missed -> "Missed" to true
        p.daysLeft == 0L -> "Due today" to false
        p.daysLeft == 1L -> "1 day left" to false
        p.daysLeft != null -> "${p.daysLeft} days left" to false
        else -> null to false
    }
    text ?: return
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = when {
            error -> MaterialTheme.colorScheme.error
            p.reached -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

/** One goal: title, status, progress bar and the numbers. */
@Composable
fun GoalRow(p: GoalProgress, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val unit = LocalSettings.current.unit
    SurfaceCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                goalTitle(p),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = Dimens.s),
            )
            GoalStatus(p)
        }
        LinearProgressIndicator(
            progress = { p.fraction },
            strokeCap = StrokeCap.Round,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.s),
        )
        Text(goalDetail(p, unit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Profile card: the weekly goal and up to three other active goals, or an invitation to set one. */
@Composable
fun GoalsCard(onOpenAll: () -> Unit, onAdd: () -> Unit, onOpen: (Long) -> Unit) {
    val vm = appViewModel { GoalsViewModel(it) }
    val progress by vm.progress.collectAsStateWithLifecycle()
    val list = progress ?: return
    val active = list.filter { !it.reached || it.goal.kind == GoalKind.WEEKLY_WORKOUTS }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
        SectionHeader("Goals") { TextButton(onClick = onOpenAll) { Text("All goals") } }
        if (active.isEmpty()) {
            SurfaceCard(onClick = onAdd) {
                Text("Set a goal", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (list.isEmpty()) "Workouts per week, a lift or a body measurement." else "All your goals are reached. Time for a new one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        active.take(CardGoals).forEach { GoalRow(it, onClick = { onOpen(it.goal.id) }) }
    }
}

private const val CardGoals = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(onBack: () -> Unit, onAdd: () -> Unit, onOpen: (Long) -> Unit) {
    val vm = appViewModel { GoalsViewModel(it) }
    val progress by vm.progress.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text("Goals") },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "New goal") }
        },
    ) { padding ->
        val list = progress ?: return@Scaffold
        if (list.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.Flag,
                title = "No goals yet",
                text = "Set a target: workouts per week, a lift or a body measurement. Progress shows here and on your profile.",
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }
        val active = list.filter { !it.reached || it.goal.kind == GoalKind.WEEKLY_WORKOUTS }
        val reached = list - active.toSet()
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.fabClearance),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            if (active.isNotEmpty()) {
                item(key = "active") { SectionHeader("Active") }
                items(active, key = { it.goal.id }) { GoalRow(it, onClick = { onOpen(it.goal.id) }, modifier = Modifier.animateItem()) }
            }
            if (reached.isNotEmpty()) {
                item(key = "reached") { SectionHeader("Reached") }
                items(reached, key = { it.goal.id }) { GoalRow(it, onClick = { onOpen(it.goal.id) }, modifier = Modifier.animateItem()) }
            }
        }
    }
}
