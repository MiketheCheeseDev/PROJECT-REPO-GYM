package com.ironlog.app.ui.stats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.domain.ExerciseUsage
import com.ironlog.app.domain.PeriodTotals
import com.ironlog.app.domain.RecordEvent
import com.ironlog.app.domain.StatsPeriod
import com.ironlog.app.domain.formatDecimal
import com.ironlog.app.domain.formatDuration
import com.ironlog.app.domain.formatVolume
import com.ironlog.app.domain.inPeriod
import com.ironlog.app.domain.muscleExercises
import com.ironlog.app.domain.muscleSets
import com.ironlog.app.domain.periodTotals
import com.ironlog.app.domain.recordEvents
import com.ironlog.app.domain.topExercises
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.body.BodyFigure
import com.ironlog.app.ui.body.FigureMuscles
import com.ironlog.app.ui.body.IntensityLegend
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.components.StatItem
import com.ironlog.app.ui.components.SurfaceCard
import com.ironlog.app.ui.exercises.formatDate
import com.ironlog.app.ui.exercises.formatRecordValue
import com.ironlog.app.ui.theme.Dimens
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class StatsView(
    val period: StatsPeriod,
    val anyWorkouts: Boolean,
    val totals: PeriodTotals,
    val muscles: Map<MuscleGroup, Double>,
    /** Per muscle, the exercises that trained it and their sets, most first. */
    val muscleExercises: Map<MuscleGroup, List<Pair<ExerciseEntity, Double>>>,
    val top: List<ExerciseUsage>,
    /** Records beaten in the period, newest first. */
    val records: List<RecordEvent>,
)

class StatisticsViewModel(c: AppContainer) : ViewModel() {
    val period = MutableStateFlow(StatsPeriod.MONTH)

    // Records need the whole history (a record is only new against everything before it), so
    // they are worked out once per change of data, not per period.
    private val history = c.workouts.observeFinished()
        .map { list -> list to recordEvents(list) }
        .flowOn(Dispatchers.Default)

    val view: StateFlow<StatsView?> = combine(history, period) { (list, events), p ->
        val inPeriod = list.inPeriod(p)
        val start = p.startMillis() ?: Long.MIN_VALUE
        StatsView(
            period = p,
            anyWorkouts = list.isNotEmpty(),
            totals = periodTotals(inPeriod),
            muscles = muscleSets(inPeriod),
            muscleExercises = muscleExercises(inPeriod),
            top = topExercises(inPeriod, TopCount),
            records = events.filter { it.at >= start }.asReversed().take(RecordCount),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private companion object {
        const val TopCount = 5
        const val RecordCount = 10
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(onBack: () -> Unit, onOpenExercise: (Long) -> Unit, onOpenWorkout: (Long) -> Unit) {
    val vm = appViewModel { StatisticsViewModel(it) }
    val view by vm.view.collectAsStateWithLifecycle()
    val period by vm.period.collectAsStateWithLifecycle()
    val unit = LocalSettings.current.unit
    var selected by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    val select = { muscle: MuscleGroup? -> selected = if (muscle == selected) null else muscle }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text("Statistics") },
            )
        },
    ) { padding ->
        val v = view ?: return@Scaffold
        if (!v.anyWorkouts) {
            EmptyState(
                icon = Icons.Outlined.BarChart,
                title = "No workouts yet",
                text = "Finish a workout and your numbers show up here.",
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    items(StatsPeriod.entries) { p ->
                        FilterChip(selected = period == p, onClick = { vm.period.value = p }, label = { Text(p.label) })
                    }
                }
            }
            item {
                val t = v.totals
                SurfaceCard {
                    Row(Modifier.fillMaxWidth()) {
                        StatItem("Workouts", t.workouts.toString(), Modifier.weight(1f))
                        StatItem("Time", formatDuration(t.millis), Modifier.weight(1f))
                        StatItem("Avg. workout", if (t.workouts > 0) formatDuration(t.averageMillis) else "-", Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = Dimens.m)) {
                        StatItem("Volume", formatVolume(t.volumeKg, unit), Modifier.weight(1f))
                        StatItem("Sets", t.sets.toString(), Modifier.weight(1f))
                        StatItem("Reps", t.reps.toString(), Modifier.weight(1f))
                    }
                }
            }
            item {
                SectionHeader("Muscles trained")
                SurfaceCard {
                    val max = v.muscles.filterKeys { it in FigureMuscles }.values.maxOrNull() ?: 0.0
                    BodyFigure(
                        intensity = if (max > 0) v.muscles.mapValues { (it.value / max).toFloat() } else emptyMap(),
                        selected = selected,
                        onSelect = select,
                        modifier = Modifier.fillMaxWidth().height(FigureHeight),
                    )
                    IntensityLegend(Modifier.align(Alignment.CenterHorizontally).padding(top = Dimens.s))
                    AnimatedVisibility(visible = selected != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        // Keeps showing the last muscle while the panel closes.
                        var shown by remember { mutableStateOf(selected) }
                        if (selected != null) shown = selected
                        shown?.let { muscle ->
                            MusclePanel(
                                muscle = muscle,
                                sets = v.muscles[muscle] ?: 0.0,
                                exercises = v.muscleExercises[muscle].orEmpty(),
                                onOpenExercise = onOpenExercise,
                            )
                        }
                    }
                    if (selected == null) {
                        Text(
                            "Tap a muscle to see what trained it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = Dimens.s),
                        )
                    }
                }
            }
            if (v.muscles.isNotEmpty()) {
                item {
                    SectionHeader("Sets per muscle")
                    SurfaceCard { MuscleBars(v.muscles, selected, select) }
                }
            }
            if (v.top.isNotEmpty()) {
                item { SectionHeader("Most trained exercises") }
                items(v.top, key = { "top-" + it.exercise.id }) { usage ->
                    StatsRow(
                        headline = usage.exercise.name,
                        supporting = "${usage.sets} sets in ${usage.sessions} ${if (usage.sessions == 1) "workout" else "workouts"}",
                        onClick = { onOpenExercise(usage.exercise.id) },
                    )
                }
            }
            item { SectionHeader("Records in this period") }
            if (v.records.isEmpty()) {
                item {
                    Text(
                        "No new records in this period.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Dimens.s),
                    )
                }
            }
            items(v.records, key = { "rec-${it.workoutId}-${it.exercise.id}-${it.kind}" }) { record ->
                StatsRow(
                    headline = record.exercise.name,
                    supporting = "${record.kind.label}: ${formatRecordValue(record.kind, record.value, unit)}",
                    trailing = formatDate(record.at, shortDay),
                    leading = { Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { onOpenWorkout(record.workoutId) },
                )
            }
        }
    }
}

private val shortDay = DateTimeFormatter.ofPattern("d MMM")

@Composable
private fun StatsRow(
    headline: String,
    supporting: String,
    onClick: () -> Unit,
    trailing: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(headline, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(supporting) },
        leadingContent = leading,
        trailingContent = trailing?.let { { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick),
    )
}

/** The selected muscle: its sets in the period and the exercises that trained it. */
@Composable
private fun MusclePanel(
    muscle: MuscleGroup,
    sets: Double,
    exercises: List<Pair<ExerciseEntity, Double>>,
    onOpenExercise: (Long) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = Dimens.m)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(muscle.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Dimens.m))
        Text(
            if (sets > 0) "${formatDecimal(sets, 1)} working sets in this period" else "Not trained in this period",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        exercises.take(PanelExercises).forEach { (exercise, value) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.touch)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClickLabel = "Open exercise") { onOpenExercise(exercise.id) },
            ) {
                Text(exercise.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(
                    "${formatDecimal(value, 1)} sets",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** One bar per muscle, longest first. Secondary muscles count as half a set. Tap selects. */
@Composable
private fun MuscleBars(sets: Map<MuscleGroup, Double>, selected: MuscleGroup?, onSelect: (MuscleGroup) -> Unit) {
    val rows = sets.entries.sortedByDescending { it.value }
    val max = rows.first().value
    rows.forEach { (muscle, value) ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraSmall)
                .selectable(selected = muscle == selected, onClick = { onSelect(muscle) })
                .padding(vertical = Dimens.xs),
        ) {
            Text(
                muscle.label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (muscle == selected) MaterialTheme.colorScheme.primary else Color.Unspecified,
                modifier = Modifier.width(LabelWidth),
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(BarHeight)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth((value / max).toFloat())
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Text(
                formatDecimal(value, 1),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.End,
                modifier = Modifier.width(ValueWidth),
            )
        }
    }
    Text(
        "Working sets. An exercise counts a full set for its main muscle and half a set for each muscle it also works.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Dimens.s),
    )
}

private val LabelWidth = 96.dp
private val FigureHeight = 340.dp
private const val PanelExercises = 5
private val ValueWidth = 48.dp
private val BarHeight = 12.dp
