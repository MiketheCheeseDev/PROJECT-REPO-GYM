package com.ironlog.app.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.domain.formatDuration
import com.ironlog.app.domain.workoutsByDay
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.components.SurfaceCard
import com.ironlog.app.ui.exercises.formatDate
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class CalendarViewModel(c: AppContainer) : ViewModel() {
    val days: StateFlow<Map<LocalDate, List<WorkoutWithExercises>>?> =
        c.workouts.observeFinished().map { workoutsByDay(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

private val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy")
private val dayTitle = DateTimeFormatter.ofPattern("EEE, d MMM")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(onBack: () -> Unit, onOpenWorkout: (Long) -> Unit) {
    val vm = appViewModel { CalendarViewModel(it) }
    val days by vm.days.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text("Calendar") },
            )
        },
    ) { padding ->
        val byDay = days ?: return@Scaffold
        val inMonth = byDay.filterKeys { YearMonth.from(it) == month }
        val workouts = inMonth.entries.sortedByDescending { it.key }.flatMap { (_, list) -> list.sortedByDescending { it.workout.startedAt } }
        val first = byDay.keys.minOrNull()?.let(YearMonth::from) ?: month

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            item {
                SurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(enabled = month > first, onClick = { month = month.minusMonths(1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                        }
                        Text(
                            month.format(monthTitle),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(enabled = month < YearMonth.from(today), onClick = { month = month.plusMonths(1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                        }
                    }
                    MonthGrid(
                        month = month,
                        today = today,
                        trained = inMonth.keys,
                        onDay = { day -> inMonth[day]?.minByOrNull { it.workout.startedAt }?.let { onOpenWorkout(it.workout.id) } },
                        modifier = Modifier.padding(top = Dimens.s),
                    )
                    Text(
                        when (val n = workouts.size) {
                            0 -> "No workouts this month"
                            1 -> "1 workout on 1 day"
                            else -> "$n workouts on ${inMonth.size} ${if (inMonth.size == 1) "day" else "days"}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Dimens.m),
                    )
                }
            }
            if (workouts.isNotEmpty()) item { SectionHeader("Workouts") }
            items(workouts, key = { it.workout.id }) { w ->
                val end = w.workout.endedAt ?: w.workout.startedAt
                ListItem(
                    headlineContent = { Text(w.workout.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("${formatDate(w.workout.startedAt, dayTitle)} · ${formatDuration(end - w.workout.startedAt)}") },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable { onOpenWorkout(w.workout.id) },
                )
            }
        }
    }
}

/** Weeks from Monday to Sunday. Days with a workout are filled, today is ringed. */
@Composable
private fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    trained: Set<LocalDate>,
    onDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = Locale.getDefault()
    val week = (0..6).map { DayOfWeek.MONDAY.plus(it.toLong()) }
    val lead = month.atDay(1).dayOfWeek.value - 1
    val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    Column(modifier) {
        Row {
            week.forEach { d ->
                Text(
                    d.getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = Dimens.xs),
                )
            }
        }
        cells.chunked(7).forEach { row ->
            Row {
                (0 until 7).forEach { i ->
                    val day = row.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(Dimens.xs), contentAlignment = Alignment.Center) {
                        if (day != null) DayCell(day, isTrained = day in trained, isToday = day == today, onClick = { onDay(day) })
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, isTrained: Boolean, isToday: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var m = Modifier.fillMaxSize().clip(CircleShape)
    if (isTrained) m = m.background(colors.primary).clickable(onClickLabel = "Open workout", onClick = onClick)
    if (isToday) m = m.border(TodayRing, if (isTrained) colors.onSurface else colors.primary, CircleShape)
    Box(
        m.semantics { if (isTrained) contentDescription = "${day.dayOfMonth}, workout" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                isTrained -> colors.onPrimary
                day.isAfter(LocalDate.now()) -> colors.onSurfaceVariant
                else -> colors.onSurface
            },
        )
    }
}

private val TodayRing = 2.dp
